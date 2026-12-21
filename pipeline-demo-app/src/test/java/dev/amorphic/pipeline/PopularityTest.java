package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.pipeline.data.Table;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 5: a site asks for the month's popular books, and they are made from what is there already. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class PopularityTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Expectations expectations;
    @Autowired
    Popularity popularity;
    @Autowired
    DeliveryLog log;
    @Autowired
    OpenExpectations open;
    @Autowired
    Governance governance;
    @Autowired
    Problems problems;
    @Autowired
    FileCatalogue published;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }

    private static Path post() {
        return records.resolve("post/wellthumbed/to");
    }

    @Test
    void aNewRequestIsMetFromWhatIsKeptAndOnlyWhatMayLeaveDoes() throws IOException {
        assertThatThrownBy(() -> expectations.agreeToPopularity("sam")).hasMessageContaining("start the books");
        nights(1, 1);
        books.start();
        expectations.start();
        nights(2, 3);
        assertThat(expectations.popularity().agreed()).isNull();
        assertThat(expectations.popularity().mayLeave()).containsExactly("month", "item", "title", "copies");

        Popularity.View agreed = expectations.agreeToPopularity("sam");
        assertThat(agreed.agreed()).isEqualTo("sam");
        assertThat(agreed.month()).as("February isn't over").isNull();
        assertThat(agreed.way().steps()).as("one step").hasSize(1);
        assertThat(agreed.way().have()).startsWith("pkg:schema/sales-by-book@1.0 is ").contains("complete", "deduplicated");
        assertThat(agreed.way().passes()).isZero();
        assertThat(agreed.way().nightFromFiles()).isPositive();
        expectations.agreeToPopularity("alex");
        assertThat(governance.decisions()).filteredOn(d -> d.kind().equals("share")).singleElement()
                .extracting(Governance.Decision::by).isEqualTo("sam");

        // Had a night's sales not been deduplicated, there would be no plan: what is held is what the log says.
        assertThat(Planner.plan(problems.get("popular-titles").with("sales", Clause.parse(
                "pkg:schema/sales-by-book@1.0 is complete")).over(published.current()))).isInstanceOf(PlanResult.NoPlan.class);

        nights(4, 28);
        Popularity.View sent = expectations.popularity();
        assertThat(sent.sent()).isEqualTo("2027-03-01");
        assertThat(sent.expected()).isEqualTo("2027-03-03");
        assertThat(sent.state()).isEqualTo("met");
        assertThat(sent.leftOut()).containsExactly("york");
        // Worked out apart from the app, from the shops' files.
        assertThat(sent.books()).isEqualTo(360);
        assertThat(sent.copies()).isEqualTo(46511);
        assertThat(sent.top()).extracting(Popularity.Title::item).startsWith("BK-017", "BK-137", "BK-269", "BK-143");
        assertThat(sent.top()).extracting(Popularity.Title::copies).startsWith(279, 224, 224, 221);

        Path message = post().resolve("2027-03-01-popular-titles-2027-02.csv");
        String text = Files.readString(message);
        assertThat(text).startsWith("month,item,title,copies\n2027-02,BK-017,The Long Letter,279\n")
                .doesNotContain("york", "leeds", "CD-");
        Delivery d = log.of(Popularity.LOCATION, Delivery.LIVE, "2027-02").orElseThrow();
        assertThat(d.quality().facts()).extracting(Quality.Fact::condition)
                .contains("every-night", "agreed-only", "names-nobody", "may-leave");
        assertThat(expectations.view(null).asked()).filteredOn(w -> w.what().contains("popular books")).singleElement()
                .satisfies(w -> assertThat(w.found()).isEqualTo("sent to Wellthumbed"));

        int events = open.events().size();
        popularity.send(LocalDate.parse("2027-03-02"));
        popularity.tell(Expectations.lookedAt(LocalDate.parse("2027-03-20")));
        assertThat(open.events()).as("done again, nothing happens twice").hasSize(events);
        assertThat(post()).isDirectoryContaining(p -> p.equals(message));
        try (var all = Files.list(post())) {
            assertThat(all).hasSize(1);
        }
        expectations.mornings("2027-04-05");
        assertThat(expectations.popularity().month()).as("nothing sold in March that we know of").isEqualTo("2027-02");
    }

    @Test
    void aShopOrACustomerIsFoundWhateverItsColumnIsCalled() {
        Table t = Table.of(List.of("month", "title"), List.of(List.of("2027-02", "The York Road"), List.of("2027-02", "york")));
        assertThat(Popularity.naming("t", t, Set.of("york", "C0001")).measured()).containsEntry("names_found", 1L);
        assertThat(Popularity.naming("t", t, Set.of("leeds")).held()).isTrue();
    }

    @Test
    void whatIsHeldIsWhatIsTrueOfEveryNight() {
        assertThat(KeptSales.held(List.of())).isEmpty();
        assertThat(KeptSales.held(List.of(night(true), night(false)))).hasValueSatisfying(c -> assertThat(c.conditions())
                .containsExactly("complete"));
        assertThat(new KeptSales(log).missing(YearMonth.of(2026, 2))).hasSize(28);
    }

    private static Delivery night(boolean deduplicated) {
        return new Delivery(Books.LOCATION, Delivery.LIVE, "2027-02-01", new dev.amorphic.delivery.Dataset(
                dev.amorphic.delivery.Dataset.id("sales-by-book", "2027-02-01", 1), Address.parse("pkg:schema/sales-by-book@1.0"),
                "x", dev.amorphic.delivery.Dataset.hash("x")), null, null, Expectations.lookedAt(LocalDate.parse("2027-02-02")),
                Quality.of(Quality.Fact.of("x", "complete", true, java.util.Map.of()),
                        Quality.Fact.of("x", "deduplicated", deduplicated, java.util.Map.of())));
    }
}

package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.DeliveryLog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Act 3: each shop owes a file every night. One is missing, so the night is held, and run once it comes; and each pipeline
 * that rests on it works out what that means for its own expectation.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ShopsTest {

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
    Shops shops;
    @Autowired
    Network network;
    @Autowired
    Present present;
    @Autowired
    DeliveryLog log;
    @Autowired
    FileCatalogue published;

    private Expectations.Waited files(String day, String night) {
        return expectations.view(day).asked().stream().filter(w -> w.id().endsWith("shops-files?id=" + night)).findFirst()
                .orElse(null);
    }

    private Expectations.Waited popular(String day) {
        return expectations.view(day).asked().stream().filter(w -> w.id().contains("popular-titles")).findFirst().orElseThrow();
    }

    private Expectations.Morning last() {
        List<Expectations.Morning> all = expectations.view(null).mornings();
        return all.get(all.size() - 1);
    }

    private List<String> states() {
        return network.view(null).nodes().stream().map(Network.Node::state).toList();
    }

    private List<Integer> sold(String night) {
        return books.nights().stream().filter(n -> n.night().equals(night)).map(Books.Night::sold).toList();
    }

    @Test
    void aNightShortOfAShopIsHeldAndNothingWrongLeaves() throws Exception {
        assertThatThrownBy(shops::start).hasMessageContaining("start the books first");
        assertThat(runs.run("2027-02-01").failure()).isNull();
        books.start();
        expectations.start();
        expectations.agreeToPopularity("you");
        assertThatThrownBy(() -> shops.withhold("2027-02-02", "leeds")).hasMessageContaining("nobody has asked");
        assertThat(shops.start().changes()).hasSize(8).last().asString().contains("held while one is missing");
        assertThat(shops.start().already()).isTrue();
        assertThatThrownBy(() -> shops.withhold("2027-02-02", "paris")).hasMessageContaining("isn't one of the shops");

        for (int d = 2; d <= 27; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
        assertThat(files(null, "2027-02-27").state()).isEqualTo("met");
        assertThat(files(null, "2027-02-26")).as("nothing to say of a night whose files all came").isNull();

        // Everything is on track, a day before the month's end: each says only what it rests on, and needs it in time.
        List<Network.Node> all = network.view(null).nodes();
        assertThat(all).extracting(Network.Node::name).containsExactly("shops-files", "daily-sales-report", "sales-by-book",
                "vat-worked-out", "popular-titles");
        assertThat(all).extracting(Network.Node::state).containsExactly("met", "met", "met", "waiting", "waiting");
        assertThat(all).extracting(n -> n.by() == null ? null : n.by().toString()).containsExactly(null,
                "2027-02-28T06:00:00Z", "2027-02-28T06:30:00Z", "2027-03-24T18:00:00Z", "2027-03-03T12:00:00Z");
        assertThat(all.get(4).on()).first().satisfies(l -> {
            assertThat(l.cycles()).isEqualTo(28);
            assertThat(l.here()).isEqualTo(27);
        });
        assertThat(all.get(4).on()).last().satisfies(l -> assertThat(l.goesOn()).contains("last lists"));
        assertThat(network.view("2027-02-10").nodes().get(4).on().get(0).here()).as("as it was then").isEqualTo(9);
        PresentTest.each(present.graph().path("edges")).filter(e -> e.path("source").asText().equals("outcome/daily-sales-report"))
                .map(e -> e.path("target").asText()).forEach(x -> assertThat(x).isIn("who/the-shops", "outcome/shops-files"));

        assertThatThrownBy(() -> shops.withhold("2027-02-27", "leeds")).hasMessageContaining("has been run already");

        shops.withhold("2027-02-28", "leeds");
        NightlyRuns.RunRecord held = runs.run("2027-02-28");
        assertThat(expectations.failure()).isNull();
        assertThat(held.failure()).contains("held", "no file has come from Leeds");
        assertThat(held.dataset()).isNull();
        assertThat(sold("2027-02-28")).isEmpty();
        assertThat(files(null, "2027-02-28").state()).isEqualTo("chasing");
        assertThat(files(null, "2027-02-28").parts()).filteredOn(p -> !p.state().equals("met")).singleElement()
                .satisfies(p -> assertThat(p.of()).isEqualTo("Leeds"));
        assertThat(expectations.view(null).ours()).allSatisfy(o -> assertThat(o.state()).isEqualTo("chasing"));
        assertThat(records.resolve("post/the-accountant")).doesNotExist();
        assertThat(records.resolve("post/wellthumbed")).doesNotExist();
        try (var to = Files.list(records.resolve("post/leeds/to"))) {
            assertThat(to.toList()).singleElement().satisfies(m -> assertThat(Files.readString(m)).isEqualTo(
                    "Your file for the night of Sunday 28 February hasn't come. We need it by Thursday 4 March 06:00.\n"));
        }

        // The same night missing: one can't wait for it, and says so before it is late; the other can.
        assertThat(states()).containsExactly("chasing", "chasing", "chasing", "waiting", "in_danger");
        Network.View monday = network.view(null);
        assertThat(monday.causes()).singleElement().asString().isEqualTo("Leeds' file for Sunday 28 February is late. There is "
                + "no word of when it will come, and it is given up on Thursday 4 March 06:00.");
        for (int i : List.of(3, 4)) {
            assertThat(monday.nodes().get(i).on().get(0)).satisfies(l -> {
                assertThat(l.here()).isEqualTo(27);
                assertThat(l.late()).isEqualTo(1);
                assertThat(l.until()).as("the report's hour, and the sales' half").isEqualTo("2027-03-04T07:30:00Z");
            });
        }
        assertThat(popular(null).state()).isEqualTo("in_danger");
        assertThat(popular(null).danger()).isEqualTo("all it rests on must be here by Wednesday 3 March 12:00, and may not be "
                + "until Thursday 4 March 07:30, because Leeds' file for Sunday 28 February is late");
        assertThat(last().noticed()).contains("February's popular books: in danger, since " + popular(null).danger());
        assertThat(expectations.view(null).asked()).filteredOn(w -> w.id().contains("vat")).extracting(Expectations.Waited::state)
                .as("absorbed").containsOnly("waiting");

        // Leeds says Wednesday morning: soon enough, so it is over on their word alone, and nothing has come.
        expectations.mornings("2027-03-02");
        assertThat(expectations.failure()).isNull();
        assertThat(last().came()).containsExactly("word from Leeds, that its file will come by Wednesday 3 March 06:00");
        assertThat(last().noticed()).containsExactly("February's popular books: out of danger, since Leeds says that its file "
                + "will come by Wednesday 3 March 06:00");
        assertThat(states()).containsExactly("chasing", "breached", "breached", "waiting", "waiting");
        assertThat(network.view(null).causes()).singleElement().asString().contains("Leeds says");
        assertThat(network.view("2027-03-01").nodes().get(4).state()).as("as it was then").isEqualTo("in_danger");
        assertThat(records.resolve("post/wellthumbed")).doesNotExist();

        expectations.mornings("2027-03-03");
        assertThat(network.view(null).nodes().get(4).on().get(0).here()).isEqualTo(28);
        assertThat(network.view(null).causes()).isEmpty();
        assertThat(expectations.failure()).isNull();
        assertThat(last().came()).contains("Leeds' file for Sunday 28 February");
        assertThat(last().noticed()).singleElement().asString().contains("has been run now that every shop's file is in");
        assertThat(files(null, "2027-02-28").state()).isEqualTo("met");
        assertThat(sold("2027-02-28")).singleElement().satisfies(n -> assertThat(n).isGreaterThan(1822));
        assertThat(popular(null).state()).as("kept, on its last day").isEqualTo("met");
        assertThat(expectations.popularity().copies()).as("what it is with every file there").isEqualTo(46511);
        assertThat(expectations.vat().sent()).isEqualTo("2027-03-03");
        assertThat(log.of(Books.LOCATION, "live", "2027-02-28").orElseThrow().at()).as("late, as it was")
                .isAfter(Expectations.lookedAt(java.time.LocalDate.parse("2027-03-01")));
        assertThat(expectations.stories("popular books")).singleElement().satisfies(s -> assertThat(s.days())
                .extracting(Expectations.Then::state).containsExactly("in_danger", "waiting", "met"));

        int ran = runs.runs().size();
        expectations.mornings("2027-03-05");
        assertThat(expectations.failure()).isNull();
        assertThat(runs.runs()).as("run once").hasSize(ran);
        assertThat(expectations.stories("leeds")).singleElement().satisfies(s -> assertThat(s.days())
                .extracting(Expectations.Then::state).as("chased, then heard from, then here").containsExactly("chasing", "chasing", "met"));
    }
}

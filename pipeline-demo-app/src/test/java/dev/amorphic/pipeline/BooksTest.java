package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Act 2, slice 0: the shops' files say what was sold, and sales are added up by book from the orders Intake staged for
 * the report. What is left on the shelves is worked out from those. What is expected is worked out here from the shops'
 * files alone.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BooksTest {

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
    Shelves shelves;

    @Autowired
    DeliveryLog log;

    @Autowired
    Deliveries deliveries;

    /** One shop's sales of one item, from the shops' files: sold, brought back, and what was taken. */
    record Sold(int sold, int returned, BigDecimal taken) {

        Sold plus(Sold o) {
            return new Sold(sold + o.sold, returned + o.returned, taken.add(o.taken));
        }
    }

    static Map<String, Sold> sold(String... nights) throws IOException {
        Map<String, Sold> out = new TreeMap<>();
        for (String night : nights) {
            Set<String> seen = new HashSet<>();
            try (Stream<Path> files = Files.list(NightlyRunsTest.env().resolve("data/shops/" + night))) {
                for (Path f : files.toList()) {
                    for (String line : Files.readAllLines(f).stream().skip(1).toList()) {
                        String[] o = line.split(",");
                        if (seen.add(o[0])) {
                            int n = Integer.parseInt(o[7]);
                            BigDecimal amount = new BigDecimal(o[4]);
                            out.merge(o[1] + " " + o[6], o[5].equals("true") ? new Sold(0, n, amount.negate())
                                    : new Sold(n, 0, amount), Sold::plus);
                        }
                    }
                }
            }
        }
        return out;
    }

    @Test
    @Order(1)
    void untilTheBooksAreStartedANightRunsAsItAlwaysDid() throws IOException {
        NightlyRuns.RunRecord report = runs.run("2027-02-01");

        assertThat(report.failure()).isNull();
        // The new columns change nothing in the report: every order is there once, and its amount.
        List<String[]> regions = Files.readAllLines(records.resolve("store").resolve(report.report())).stream().skip(1)
                .map(l -> l.split(",")).toList();
        Map<String, BigDecimal> orders = new TreeMap<>();
        try (Stream<Path> files = Files.list(NightlyRunsTest.env().resolve("data/shops/2027-02-01"))) {
            for (Path f : files.toList()) {
                Files.readAllLines(f).stream().skip(1).map(l -> l.split(",")).forEach(o -> orders.put(o[0], new BigDecimal(o[4])));
            }
        }
        assertThat(regions.stream().mapToInt(r -> Integer.parseInt(r[2])).sum()).isEqualTo(orders.size());
        assertThat(regions.stream().map(r -> new BigDecimal(r[3])).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(orders.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        assertThat(books.nights()).isEmpty();
        assertThat(shelves.view(null).asOf()).isNull();
        assertThat(log.deliveries()).extracting(d -> d.location().toString()).containsOnly("pkg:location/sales-report");
    }

    @Test
    @Order(2)
    void startingThemPublishesTheStepAndThePlannersRecipeAndAddsUpWhatWasStaged() throws IOException {
        runs.run("2027-01-04"); // before February the files don't say what was sold

        Books.Started started = books.start();

        assertThat(started.already()).isFalse();
        assertThat(started.steps()).as("nothing is landed or checked again").containsExactly("cleaning-dedupe",
                "stock-sum-by-book");
        assertThat(started.recipe()).isEqualTo("pkg:outcome/sales-by-book@1.0");
        assertThat(started.changes()).hasSize(5);
        assertThat(started.caughtUp()).extracting(Books.Night::night).containsExactly("2027-02-01");
        Books.Night night = started.caughtUp().get(0);
        assertThat(night.failure()).isNull();
        assertThat(night.passes()).as("both steps share one pass").isEqualTo(1);
        assertThat(night.copies()).isZero();

        Map<String, Sold> made = new TreeMap<>();
        List<String> lines = Files.readAllLines(records.resolve("store").resolve(night.sales()));
        assertThat(lines.get(0)).isEqualTo("day,shop,item,sold,returned,taken");
        lines.stream().skip(1).map(l -> l.split(",")).forEach(r -> made.put(r[1] + " " + r[2],
                new Sold(Integer.parseInt(r[3]), Integer.parseInt(r[4]), new BigDecimal(r[5]))));
        assertThat(made).isEqualTo(sold("2027-02-01"));
        assertThat(night.sold()).isEqualTo(made.values().stream().mapToInt(Sold::sold).sum());
    }

    @Test
    @Order(3)
    void theSalesAreDeliveredWithWhatIsKnownOfThemAndTheReportsOwnRecordIsLeftAlone() {
        Delivery d = log.of(Books.LOCATION, Delivery.LIVE, "2027-02-01").orElseThrow();

        assertThat(d.dataset().id().toString()).isEqualTo("pkg:dataset/sales-by-book?id=2027-02-01.1");
        assertThat(d.quality().facts()).extracting(Quality.Fact::condition).contains("complete", "deduplicated");
        assertThat(d.quality().failed()).isEmpty();
        assertThat(deliveries.view(null).nights()).extracting(Deliveries.Night::night)
                .containsExactly("2027-01-04", "2027-02-01");
        assertThat(deliveries.view(null).nights()).allSatisfy(n -> assertThat(n.live().dataset()).contains("daily-sales"));
    }

    @Test
    @Order(4)
    void startingThemAgainChangesNothing() {
        Books.Started again = books.start();

        assertThat(again.already()).isTrue();
        assertThat(again.changes()).isEmpty();
        assertThat(again.caughtUp()).isEmpty();
        assertThat(books.nights()).hasSize(1);
    }

    @Test
    @Order(5)
    void theShelvesHoldWhatWasCountedLessWhatWasSold() throws IOException {
        runs.run("2027-02-03"); // the 2nd isn't run

        Shelves.View view = shelves.view(null);
        assertThat(view.countedOn()).isEqualTo("2027-01-31");
        assertThat(view.asOf()).isEqualTo("2027-02-03");
        assertThat(view.missing()).containsExactly("2027-02-02");

        runs.run("2027-02-02");
        runs.run("2027-02-02"); // run twice, it still counts once
        view = shelves.view(null);
        assertThat(view.missing()).isEmpty();
        Map<String, Sold> sold = sold("2027-02-01", "2027-02-02", "2027-02-03");
        assertThat(view.shelves()).hasSize(6 * 400).allSatisfy(s -> {
            Sold o = sold.getOrDefault(s.shop() + " " + s.item(), new Sold(0, 0, BigDecimal.ZERO));
            assertThat(s.left()).isEqualTo(s.counted() - o.sold() + o.returned());
        });
        assertThat(shelves.view("2027-02-01").shops()).extracting(Shelves.Shop::sold)
                .isNotEqualTo(view.shops().stream().map(Shelves.Shop::sold).toList());
    }

    @Test
    @Order(6)
    void onePopularBookRunsLowByTheFirstFriday() {
        runs.run("2027-02-04");
        runs.run("2027-02-05");

        assertThat(shelves.view(null).low()).hasSizeGreaterThanOrEqualTo(4)
                .allSatisfy(s -> assertThat(s.item()).isEqualTo("BK-017"));
        assertThat(shelves.view("2027-02-02").low()).isEmpty();
    }

    @Test
    @Order(7)
    void whateverGoesWrongWithTheBooksTheReportIsOut() throws IOException {
        // The folder the sales are written to is taken by a file, so they can't be.
        Path folder = records.resolve("store/sales/by-book/2027-02-06");
        Files.writeString(folder, "in the way");

        NightlyRuns.RunRecord report = runs.run("2027-02-06");

        assertThat(report.failure()).isNull();
        assertThat(report.dataset()).isNotNull();
        assertThat(books.nights().get(books.nights().size() - 1).failure()).isNotNull();
        assertThat(shelves.view("2027-02-06").missing()).containsExactly("2027-02-06");
        Files.delete(folder);
        assertThat(books.start().caughtUp()).extracting(Books.Night::night).containsExactly("2027-02-06");
    }
}

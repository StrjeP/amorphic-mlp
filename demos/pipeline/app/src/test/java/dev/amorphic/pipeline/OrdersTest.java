package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.expectation.Work;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.pipeline.data.DatasetStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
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
 * Act 2, slices 2 and 3: a popular book runs low, and an order for it is followed from Saturday 6 February until the books
 * are counted in by Friday the 12th. The wholesaler can't do all of it in time, so the rest is bought elsewhere. Both
 * wholesalers are played by the real program.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrdersTest {

    static final String ORDER = "order-BK-017-1";

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    Popularity popularity;
    @Autowired
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Shops shops;
    @Autowired
    Expectations expectations;
    @Autowired
    Orders orders;
    @Autowired
    Shelves shelves;
    @Autowired
    Governance governance;
    @Autowired
    FileCatalogue published;
    @Autowired
    Outsiders outsiders;
    @Autowired
    BookList list;
    @Autowired
    Deliveries deliveries;
    @Autowired
    DeliveryLog log;
    @Autowired
    DatasetStore store;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }

    Expectations.Waited expectation(String day) {
        return expectations.view(day).asked().stream().filter(w -> w.what().startsWith("Enough of")).findFirst().orElseThrow();
    }

    Expectations.Waited order(String day) {
        return expectation(day).parts().get(0);
    }

    static List<String> posted(String who) throws IOException {
        Path dir = records.resolve("post/" + who + "/to");
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(f -> f.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    @Order(1)
    void anOrderIsProposedOnceEnoughShopsRunLowAndNothingIsSentUntilItIsApproved() throws IOException {
        runs.run("2027-02-01");
        books.start();
        expectations.start();
        nights(2, 4);
        assertThat(expectations.proposals()).as("one shop is low").isEmpty();
        nights(5, 5);

        assertThat(expectations.proposals()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo(ORDER);
            assertThat(p.why()).contains("The Long Letter", "4 shops", "240 copies", "Friday 12 February");
            // 40 percent off 7.99, for 240.
            assertThat(p.evidence().get(1)).isEqualTo("240 copies, 40 for each of 6 shops, at £4.79: £1149.60");
        });
        assertThat(governance.proposals()).as("the report's own proposals are its own")
                .noneMatch(p -> p.kind().equals(Orders.KIND));
        assertThat(posted("the-wholesaler")).isEmpty();
        assertThat(expectations.approve("order-BK-018-1", "you").refused()).contains("nothing proposed");
    }

    @Test
    @Order(2)
    void approvedItIsWrittenDownWithWhoAndSentWithItsDatesWorkedBackFromTheDayTheShopsExpectIt() throws IOException {
        Governance.Outcome o = expectations.approve(ORDER, "sam");

        assertThat(o.refused()).isNull();
        assertThat(o.decisions()).singleElement().satisfies(d -> assertThat(d.by()).isEqualTo("sam"));
        assertThat(orders.made()).singleElement().satisfies(m -> {
            assertThat(m.ordered()).isEqualTo("2027-02-06");
            assertThat(m.needed()).isEqualTo("2027-02-12");
        });
        assertThat(posted("the-wholesaler")).containsExactly("2027-02-06-order-BK-017-1.csv");
        assertThat(order(null).steps()).extracting(s -> s.name() + " " + s.by())
                .containsExactly("confirmed 2027-02-08T18:00:00Z", "sent 2027-02-10T18:00:00Z");
        assertThat(order(null).giveUp()).isEqualTo("2027-02-12T18:00:00Z");
        assertThat(expectation(null).state()).isEqualTo("waiting");
        assertThat(expectations.proposals()).as("one is on its way").isEmpty();
        assertThat(expectations.approve(ORDER, "sam").refused()).as("and it can't be bought twice").isNotNull();
    }

    @Test
    @Order(3)
    void onMondayTheWholesalersWordPutsFridayInDangerAndTwoWaysOutAreOffered() {
        nights(6, 7);

        assertThat(order("2027-02-07").steps().get(0).told()).as("nobody confirms on a Sunday").isNull();
        assertThat(order(null).steps().get(0).says())
                .isEqualTo("160 copies, here on Friday 12 February, and 80 on Monday 22 February");
        assertThat(expectation(null).state()).as("nothing is late").isEqualTo("in_danger");
        assertThat(order("2027-02-07").work().state()).as("posted").isEqualTo(Work.State.STARTED);
        assertThat(order(null).work().state()).as("and in hand, by their word").isEqualTo(Work.State.RUNNING);
        assertThat(expectations.view("2027-02-07").ours()).allSatisfy(o -> assertThat(o.work().state()).isEqualTo(Work.State.SUCCESS));
        assertThat(expectation(null).danger()).isEqualTo("the wholesaler can send 160 of the 240 by Friday 12 February, and the"
                + " other 80 on Monday 22 February");
        List<Expectations.Morning> mornings = expectations.view(null).mornings();
        assertThat(mornings.get(mornings.size() - 1).noticed()).singleElement().asString().contains("is in danger");
        assertThat(expectations.proposals()).extracting(Governance.Proposal::id)
                .containsExactly("new-date-BK-017-1", "buy-elsewhere-BK-017-1");
        // 25 percent off 7.99, for 80, where the wholesaler takes 40 off.
        assertThat(expectations.proposals().get(1).evidence().get(1))
                .isEqualTo("80 copies at £5.99: £479.20, £96.00 more than the wholesaler would charge");
    }

    @Test
    @Order(4)
    void boughtElsewhereOneExpectationIsTwoOrdersAndTheRecordShowsBothCameFromIt() throws IOException {
        assertThat(expectations.approve("buy-elsewhere-BK-017-1", "sam").refused()).isNull();

        assertThat(expectations.stories("BK-017-1")).singleElement().satisfies(t -> {
            assertThat(t.days()).extracting(d -> d.day() + " " + d.state()).endsWith("2027-02-08 in_danger", "2027-02-08 waiting");
            assertThat(t.days().get(t.days().size() - 1).said()).startsWith("now Order BK-017-1, 160 copies").endsWith("agreed by sam");
        });
        assertThat(expectation(null).danger()).isNull();
        assertThat(expectation(null).on()).as("Friday stands").isEqualTo("2027-02-12");
        assertThat(expectation(null).parts()).extracting(Expectations.Waited::what).containsExactly(
                "Order BK-017-1, 160 copies of The Long Letter", "Order BK-017-2, 80 copies of The Long Letter");
        assertThat(order(null).revised()).singleElement().satisfies(r -> {
            assertThat(r.was()).contains("240 copies");
            assertThat(r.by()).isEqualTo("sam");
        });
        assertThat(orders.made()).extracting(Orders.Order::from).containsExactly(null, "BK-017-1");
        assertThat(orders.made().stream().mapToInt(Orders.Order::copies).sum()).isEqualTo(240);
        assertThat(expectations.proposals()).as("the other way out is closed").isEmpty();
        assertThat(posted("the-wholesaler")).contains("2027-02-08-only-BK-017-1.txt");
        assertThat(posted("the-other-wholesaler")).containsExactly("2027-02-08-order-BK-017-2.csv");

        nights(8, 9);
        assertThat(order(null).steps().get(1).says()).isEqualTo("160 copies, and an invoice for £766.40");
        assertThat(expectation(null).state()).as("their word meets nothing").isEqualTo("waiting");
        assertThat(shelves.view(null).shops()).allSatisfy(x -> assertThat(x.received()).isZero());
    }

    /** Everything again from the records, as after a restart. */
    Expectations restarted() {
        Decisions decisions = new FileDecisions(records.resolve("decisions.jsonl"), Governance::older);
        OpenExpectations open = new OpenExpectations(records.resolve("open-expectations.jsonl"));
        Path env = NightlyRunsTest.env();
        Orders again = new Orders(published, outsiders, shelves, list,
                new dev.amorphic.approval.Approvals(decisions, Clock.systemUTC(), null), decisions, open, log, store, env);
        Vat vat = new Vat(published, outsiders, again, list, open, log, store, env);
        return new Expectations(published, outsiders, list, again, vat, popularity, open, books, shops, runs, deliveries, log, store, env, records);
    }

    @Test
    @Order(5)
    void stoppedAndStartedHalfWayItIsStillFollowedAndAskedForOnce() throws IOException {
        Expectations again = restarted();
        assertThat(again.view(null)).isEqualTo(expectations.view(null));
        assertThat(again.proposals()).isEmpty();

        // Stopped after the approval was written down, and before the order went: the same order goes, once.
        Path sent = records.resolve("post/the-wholesaler/to/2027-02-06-order-BK-017-1.csv");
        String was = Files.readString(sent);
        Files.delete(sent);
        long before = Files.lines(records.resolve("open-expectations.jsonl")).count();
        orders.send(Expectations.lookedAt(java.time.LocalDate.parse("2027-02-10")));
        assertThat(posted("the-wholesaler")).containsExactly("2027-02-06-order-BK-017-1.csv", "2027-02-08-only-BK-017-1.txt");
        assertThat(Files.lines(records.resolve("open-expectations.jsonl")).count()).as("nothing is done twice").isEqualTo(before);
        assertThat(Files.readString(sent)).isEqualTo(was);
    }

    @Test
    @Order(6)
    void onlyCountingTheBooksMeetsTheExpectationAndTheCountIsWhatGoesOnTheShelves() throws IOException {
        List<Shelves.Shelf> before = shelves.view("2027-02-09").shelves();
        nights(10, 10);
        assertThat(expectation(null).state()).as("the quicker one has come, a day early").isEqualTo("waiting");
        nights(11, 11);

        assertThat(expectations.view(null).day()).isEqualTo("2027-02-12");
        assertThat(expectation(null).state()).isEqualTo("met");
        assertThat(order(null).found()).isEqualTo("159 counted, where the wholesaler said 160");
        assertThat(order(null).steps().get(1).says()).as("their word is kept as they gave it").startsWith("160 copies");
        assertThat(expectation("2027-02-11").state()).as("the day before, it was only their word").isEqualTo("waiting");
        assertThat(expectations.proposals()).as("the shelves are last known from before it came").isEmpty();

        nights(12, 12);
        assertThat(shelves.view(null).shelves()).filteredOn(s -> s.item().equals("BK-017")).hasSize(6).allSatisfy(s -> {
            assertThat(s.received()).isEqualTo(s.shop().equals("leeds") ? 39 : 40);
            assertThat(s.left()).isEqualTo(s.counted() - s.sold() + s.returned() + s.received());
        });
        assertThat(shelves.view("2027-02-09").shelves()).as("earlier nights stay as they were").isEqualTo(before);
        assertThat(posted("the-other-wholesaler")).as("asked for once in all").hasSize(1);
    }

    @Test
    @Order(7)
    void whenItRunsLowAgainTheNextOrderIsItsOwn() {
        nights(13, 26);

        assertThat(shelves.view(null).shelves()).as("it lasted").noneMatch(s -> s.left() < 0);
        assertThat(expectations.proposals()).extracting(Governance.Proposal::id).containsExactly("order-BK-017-3");
    }

    @Test
    @Order(8)
    void somethingThatCannotBeReadIsSentBackAndStopsNothing() throws IOException {
        expectations.approve("order-BK-017-3", "you");
        Path odd = records.resolve("post/the-wholesaler/from/BK-017-3-confirmed.csv");
        Files.writeString(odd, "order,item,quantity,arrives\n");
        Files.setLastModifiedTime(odd, java.nio.file.attribute.FileTime.from(java.time.Instant.parse("2027-02-28T05:00:00Z")));
        nights(27, 27);

        assertThat(posted("the-wholesaler")).contains("2027-02-28-refused-BK-017-3-confirmed.txt");
        assertThat(expectations.view(null).mornings()).flatExtracting(Expectations.Morning::came)
                .filteredOn(c -> c.contains("can't be read")).hasSize(1);
        assertThat(expectations.view(null).asked()).filteredOn(w -> w.on().equals("2027-03-05"))
                .singleElement().satisfies(w -> assertThat(w.parts().get(0).steps().get(0).told()).isNull());
    }
}

package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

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
 * Act 2, slice 2: a popular book runs low, and an order for it is followed from Saturday 6 February until the books are
 * counted in on Friday the 12th. The wholesaler is played by the real program.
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
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Promises promises;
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
            assertThat(promises.failure()).isNull();
        }
    }

    Promises.Waited promise(String day) {
        return promises.view(day).asked().stream().filter(w -> w.what().startsWith("Enough of")).findFirst().orElseThrow();
    }

    Promises.Waited order(String day) {
        return promise(day).parts().get(0);
    }

    static List<String> posted() throws IOException {
        Path dir = records.resolve("post/the-wholesaler/to");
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
        promises.start();
        nights(2, 4);
        assertThat(promises.proposals()).as("one shop is low").isEmpty();
        nights(5, 5);

        assertThat(promises.proposals()).singleElement().satisfies(p -> {
            assertThat(p.id()).isEqualTo(ORDER);
            assertThat(p.why()).contains("The Long Letter", "4 shops", "240 copies", "Friday 12 February");
            // 40 percent off 7.99, for 240.
            assertThat(p.evidence().get(1)).isEqualTo("240 copies, 40 for each of 6 shops, at £4.79: £1149.60");
        });
        assertThat(governance.proposals()).as("the report's own proposals are its own")
                .noneMatch(p -> p.kind().equals(Orders.KIND));
        assertThat(posted()).isEmpty();
        assertThat(promises.approve("order-BK-018-1", "you").refused()).contains("nothing proposed");
    }

    @Test
    @Order(2)
    void approvedItIsWrittenDownWithWhoAndSentWithItsDatesWorkedBackFromThePromise() throws IOException {
        Governance.Outcome o = promises.approve(ORDER, "sam");

        assertThat(o.refused()).isNull();
        assertThat(o.decisions()).singleElement().satisfies(d -> assertThat(d.by()).isEqualTo("sam"));
        assertThat(orders.made()).singleElement().satisfies(m -> {
            assertThat(m.ordered()).isEqualTo("2027-02-06");
            assertThat(m.promised()).isEqualTo("2027-02-12");
        });
        assertThat(posted()).containsExactly("2027-02-06-order-BK-017-1.csv");
        assertThat(order(null).steps()).extracting(s -> s.name() + " " + s.by())
                .containsExactly("confirmed 2027-02-08T18:00:00Z", "sent 2027-02-10T18:00:00Z");
        assertThat(order(null).giveUp()).isEqualTo("2027-02-12T18:00:00Z");
        assertThat(promise(null).state()).isEqualTo("waiting");
        assertThat(promises.proposals()).as("one is on its way").isEmpty();
        assertThat(promises.approve(ORDER, "sam").refused()).as("and it can't be bought twice").isNotNull();
    }

    @Test
    @Order(3)
    void whatTheWholesalerSaysMovesItAlongAndMeetsNothing() {
        nights(6, 9);

        assertThat(order("2027-02-07").steps().get(0).told()).as("nobody confirms on a Sunday").isNull();
        assertThat(order(null).steps().get(0).says()).isEqualTo("240 copies, here on Friday 12 February");
        assertThat(order(null).steps().get(1).says()).isEqualTo("240 copies, and an invoice for £1149.60");
        assertThat(order(null).state()).isEqualTo("waiting");
        assertThat(shelves.view(null).shops()).allSatisfy(s -> assertThat(s.received()).isZero());
    }

    /** Everything again from the records, as after a restart. */
    Promises restarted() {
        Decisions decisions = new FileDecisions(records.resolve("decisions.jsonl"), Governance::older);
        OpenExpectations open = new OpenExpectations(records.resolve("open-expectations.jsonl"));
        Path env = NightlyRunsTest.env();
        Orders again = new Orders(published, outsiders, shelves, list,
                new dev.amorphic.approval.Approvals(decisions, Clock.systemUTC(), null), decisions, open, log, store, env);
        return new Promises(published, outsiders, list, again, open, books, deliveries, log, store, env, records);
    }

    @Test
    @Order(4)
    void stoppedAndStartedHalfWayItIsStillFollowedAndAskedForOnce() throws IOException {
        Promises again = restarted();
        assertThat(again.view(null)).isEqualTo(promises.view(null));
        assertThat(again.proposals()).isEmpty();

        // Stopped after the approval was written down, and before the order went: the same order goes, once.
        Path sent = records.resolve("post/the-wholesaler/to/2027-02-06-order-BK-017-1.csv");
        String was = Files.readString(sent);
        Files.delete(sent);
        orders.send(Promises.lookedAt(java.time.LocalDate.parse("2027-02-10")));
        assertThat(posted()).containsExactly("2027-02-06-order-BK-017-1.csv");
        assertThat(Files.readString(sent)).isEqualTo(was);
    }

    @Test
    @Order(5)
    void onlyCountingTheBooksKeepsThePromiseAndTheCountIsWhatGoesOnTheShelves() throws IOException {
        List<Shelves.Shelf> before = shelves.view("2027-02-09").shelves();
        nights(10, 11);

        assertThat(promises.view(null).day()).isEqualTo("2027-02-12");
        assertThat(promise(null).state()).isEqualTo("met");
        assertThat(order(null).found()).isEqualTo("239 counted, where the wholesaler said 240");
        assertThat(order(null).steps().get(1).says()).as("their word is kept as they gave it").startsWith("240 copies");
        assertThat(promise("2027-02-11").state()).as("the day before, it was only their word").isEqualTo("waiting");
        assertThat(promises.proposals()).as("the shelves are last known from before it came").isEmpty();

        nights(12, 12);
        assertThat(shelves.view(null).shelves()).filteredOn(s -> s.item().equals("BK-017")).hasSize(6).allSatisfy(s -> {
            assertThat(s.received()).isEqualTo(s.shop().equals("york") ? 39 : 40);
            assertThat(s.left()).isEqualTo(s.counted() - s.sold() + s.returned() + s.received());
        });
        assertThat(shelves.view("2027-02-09").shelves()).as("earlier nights stay as they were").isEqualTo(before);
        assertThat(posted()).as("asked for once in all").containsExactly("2027-02-06-order-BK-017-1.csv");
        try (Stream<Path> goods = Files.list(records.resolve("post/the-wholesaler/from"))) {
            assertThat(goods.count()).isEqualTo(3);
        }
    }

    @Test
    @Order(6)
    void whenItRunsLowAgainTheNextOrderIsItsOwn() {
        nights(13, 26);

        assertThat(shelves.view(null).shelves()).as("it lasted").noneMatch(s -> s.left() < 0);
        assertThat(promises.proposals()).extracting(Governance.Proposal::id).containsExactly("order-BK-017-2");
    }

    @Test
    @Order(7)
    void somethingThatCannotBeReadIsSentBackAndStopsNothing() throws IOException {
        promises.approve("order-BK-017-2", "you");
        Path odd = records.resolve("post/the-wholesaler/from/BK-017-2-confirmed.csv");
        Files.writeString(odd, "order,item,quantity,arrives\n");
        Files.setLastModifiedTime(odd, java.nio.file.attribute.FileTime.from(java.time.Instant.parse("2027-02-28T05:00:00Z")));
        nights(27, 27);

        assertThat(posted()).contains("2027-02-28-refused-BK-017-2-confirmed.txt");
        assertThat(promises.view(null).mornings()).flatExtracting(Promises.Morning::came)
                .filteredOn(c -> c.contains("can't be read")).hasSize(1);
        assertThat(promises.view(null).asked()).filteredOn(w -> w.on().equals("2027-03-05"))
                .singleElement().satisfies(w -> assertThat(w.parts().get(0).steps().get(0).told()).isNull());
    }
}

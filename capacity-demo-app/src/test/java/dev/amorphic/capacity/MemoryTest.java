package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.amorphic.catalogue.FileCatalogue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** The customers' report: a program of its own, with a limit on its memory that is real, and is seen coming. */
class MemoryTest extends Wired {

    private void ask() {
        proposals.startCustomers("you", nights.next());
    }

    private void limit(long bytes) {
        JsonNode memory = JsonNodeFactory.instance.objectNode().put("limit", bytes);
        assertThat(catalogue.append(Proposals.GOVERNOR, Memory.PROGRAM, Map.of("memory", memory), "a test"))
                .isInstanceOf(FileCatalogue.Added.class);
    }

    @Test
    void nothingOfItRunsUntilItIsStarted() {
        Nights.Night before = nights.run();
        assertThat(before.customers()).isNull();
        assertThat(memory.says()).isEmpty();
        assertThat(disk.list("customer-spend")).isEmpty();

        ask();

        Nights.Night after = nights.run();
        assertThat(after.met()).isTrue();
        assertThat(after.customers().met()).isTrue();
        assertThat(after.customers().nights()).isEqualTo(2);
        assertThat(after.customers().held()).isPositive();
        assertThat(after.customers().dataset()).isEqualTo("pkg:dataset/customer-spend?id=2026-10-02.1");
        assertThatThrownBy(this::ask).hasMessageContaining("already started");
    }

    @Test
    void itTotalsEachCustomersOrdersCountingOneSentTwiceOnce() {
        nights.until(LocalDate.of(2026, 10, 2));
        ask();
        String report = disk.read(nights.run().customers().report());

        Map<String, BigDecimal> spent = new TreeMap<>();
        Set<String> seen = new HashSet<>();
        for (LocalDate d = Nights.FIRST; !d.isAfter(LocalDate.of(2026, 10, 3)); d = d.plusDays(1)) {
            new Shops().sent(d).values().stream().flatMap(f -> f.lines().skip(1)).map(r -> r.split(","))
                    .filter(r -> seen.add(r[0])).forEach(r -> spent.merge(r[2], new BigDecimal(r[4]), BigDecimal::add));
        }
        Map<String, BigDecimal> said = new TreeMap<>();
        report.lines().skip(1).map(r -> r.split(",")).forEach(r -> said.put(r[0], new BigDecimal(r[2])));
        assertThat(said).isEqualTo(spent);
    }

    @Test
    void itReadsNoFurtherBackThanNinetyDays() {
        proposals(); // the working copies go by themselves, so the disk doesn't fill
        nights.until(LocalDate.of(2027, 1, 2));
        ask();
        Set<String> read = new TreeSet<>();
        disk.onRead(r -> {
            if (r.startsWith("orders/")) {
                read.add(r.split("/")[1]);
            }
        });

        assertThat(nights.run().customers().nights()).isEqualTo(90);
        assertThat(read).hasSize(90).first().isEqualTo("2026-10-06");
    }

    /** Approves the first deletion, and those after it. */
    private void proposals() {
        nights.until(LocalDate.of(2026, 12, 3));
        Proposals.Proposal p = proposals.now().orElseThrow();
        proposals.approve(p.id(), "you", p.approver(), true);
    }

    @Test
    void aProgramThatNeedsMoreThanItsLimitMakesNoReportAndHarmsNothingElse() {
        limit(8_000_000);
        ask();

        List<Nights.Night> ran = nights.until(LocalDate.of(2026, 10, 31));

        Nights.Night failed = ran.stream().filter(n -> !n.customers().met()).findFirst().orElseThrow();
        assertThat(failed.customers().failure()).contains("ran out of memory", "may use 8 MB");
        assertThat(failed.customers().report()).isNull();
        assertThat(failed.customers().held()).isNull();
        assertThat(ran).allMatch(Nights.Night::met); // the sales report doesn't share its memory
        assertThat(memory.says().orElseThrow().now().state()).isEqualTo(Memory.State.OUT);
        assertThat(memory.says().orElseThrow().outSince()).isEqualTo(failed.night());
        assertThat(governor.outlooks()).noneMatch(o -> o.state() == Governor.State.FULL);
    }

    @Test
    void theNightTooLittleIsLeftIsNamedAheadAndComesBeforeTheProgramFails() {
        limit(24_000_000);
        ask();

        List<Nights.Night> ran = nights.until(LocalDate.of(2026, 11, 25));

        Memory.Outlook warned = memory.outlooks().stream().filter(Memory.Outlook::speaksUp).findFirst().orElseThrow();
        assertThat(warned.state()).isEqualTo(Memory.State.TIGHTENING);
        LocalDate tight = memory.outlooks().stream().filter(o -> o.state() == Memory.State.TIGHT).findFirst().orElseThrow().night();
        LocalDate failed = ran.stream().filter(n -> !n.customers().met()).findFirst().orElseThrow().night();
        assertThat(warned.tightOn()).isBetween(tight.minusDays(2), tight.plusDays(2));
        assertThat(warned.night()).isBefore(tight);
        assertThat(tight).isBefore(failed);
        assertThat(memory.outlooks().get(0).state()).isEqualTo(Memory.State.TOO_SOON);
        Memory.Says says = memory.says().orElseThrow();
        assertThat(says.since()).isEqualTo(warned.night());
        assertThat(says.said()).isEqualTo(warned.tightOn());
    }
}

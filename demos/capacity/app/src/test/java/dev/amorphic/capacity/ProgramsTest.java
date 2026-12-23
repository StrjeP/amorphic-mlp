package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.capacity.Programs.Action;
import dev.amorphic.capacity.Programs.Option;
import dev.amorphic.catalogue.FileCatalogue;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The ways out when the customers' report runs short of memory: tried beside it, compared, and only then instead. */
class ProgramsTest extends Wired {

    private static final String TRY_LEANER = "try-leaner-program";
    private static final String SWITCH_LEANER = "switch-to-leaner-program";
    private static final String TRY_BIGGER = "try-bigger-program";
    private static final String SWITCH_BIGGER = "switch-to-bigger-program";

    /** Runs the report with little memory, until the governor warns. */
    private void warned() {
        little(24_000_000);
        proposals.startCustomers("you", nights.next());
        while (programs.view().proposals().isEmpty()) {
            assertThat(nights.run().night()).isBefore("2026-11-15");
        }
    }

    private void little(long limit) {
        ObjectNode memory = this.memory.aspect(Memory.PROGRAM).deepCopy().put("limit", limit).put("step", 4_000_000);
        assertThat(catalogue.append(Proposals.GOVERNOR, Memory.PROGRAM, Map.of("memory", memory), "a test"))
                .isInstanceOf(FileCatalogue.Added.class);
    }

    private List<String> proposed() {
        return programs.view().proposals().stream().map(Programs.Proposal::id).toList();
    }

    private Nights.Night nights(int count) {
        Nights.Night last = null;
        for (int i = 0; i < count; i++) {
            last = nights.run();
        }
        return last;
    }

    @Test
    void theLeanerProgramIsTriedBesideItAndTakesOverOnceItsReportsMatch() {
        warned();
        assertThat(proposed()).containsExactly(TRY_LEANER);
        assertThatThrownBy(() -> programs.approve(TRY_BIGGER, "you")).hasMessageContaining("is proposed now"); // not its turn
        assertThat(nights.run().customers().trial()).isNull(); // nothing runs beside it until somebody says so

        programs.approve(TRY_LEANER, "you");
        Nights.Night first = nights.run();
        assertThat(first.customers().recipe()).isEqualTo(Memory.FIRST.toString());
        assertThat(first.customers().trial().same()).isTrue();
        assertThat(first.customers().trial().held()).isLessThan(first.customers().held());
        assertThat(proposed()).isEmpty();
        assertThatThrownBy(() -> programs.approve(SWITCH_LEANER, "you")).hasMessageContaining("is proposed now");

        nights(6);
        assertThat(proposed()).containsExactly(SWITCH_LEANER);
        assertThat(programs.view().proposals().get(0).trial().matched()).isEqualTo(7);

        programs.approve(SWITCH_LEANER, "you");
        Memory.Says says = memory.says().orElseThrow();
        assertThat(says.now().state()).isEqualTo(Memory.State.FINE); // it was measured on trial
        assertThat(says.since()).isNull();
        Nights.Night after = nights.run();
        assertThat(after.customers().recipe()).isEqualTo(Memory.BY_ROW.toString());
        assertThat(after.customers().met()).isTrue();
        assertThat(after.customers().trial()).isNull();
        assertThat(proposed()).isEmpty();
        assertThat(programs.decisions()).extracting(Programs.Decision::action).containsExactly(Action.TRY, Action.SWITCH);
    }

    @Test
    void turnedDownTheBiggerOneIsTriedAndGivesItRoomToSpare() {
        warned();
        programs.decline(TRY_LEANER, "you", "not yet");
        assertThat(proposed()).containsExactly(TRY_BIGGER);
        assertThat(programs.view().declined()).extracting(Programs.Proposal::id).containsExactly(TRY_LEANER);
        Programs.Proposal bigger = programs.view().proposals().get(0);
        assertThat(bigger.limit()).isGreaterThanOrEqualTo(bigger.needed());
        assertThat(bigger.limit() - bigger.needed()).isLessThan(4_000_000);
        assertThat(bigger.monthly()).isGreaterThan(bigger.before());

        programs.approve(TRY_BIGGER, "you");
        nights(7);
        programs.approve(SWITCH_BIGGER, "you");

        Nights.Night after = nights.run();
        assertThat(after.customers().recipe()).isEqualTo(Memory.LARGE.toString());
        assertThat(memory.says().orElseThrow().now().limit()).isEqualTo(bigger.limit());
        assertThat(memory.limit(Memory.FIRST)).isEqualTo(24_000_000);
        assertThat(after.customers().met()).isTrue();
        // It goes on growing until all 90 nights are in, and then levels off, as the size it was given allows for.
        assertThat(nights.until(LocalDate.of(2026, 12, 20))).allMatch(n -> n.customers().met());
        assertThat(memory.outlooks()).filteredOn(o -> o.recipe().equals(Memory.LARGE.toString())).hasSizeGreaterThan(20)
                .noneMatch(Memory.Outlook::speaksUp);
    }

    @Test
    void sayingNoToEverythingLeavesItAsItIsAndCanBeTakenBack() {
        warned();
        programs.decline(TRY_LEANER, "you", null);
        programs.decline(TRY_BIGGER, "you", null);

        assertThat(proposed()).isEmpty();
        assertThat(nights.run().customers().recipe()).isEqualTo(Memory.FIRST.toString());
        assertThatThrownBy(() -> programs.decline(TRY_LEANER, "you", null)).hasMessageContaining("already been turned down");

        programs.approve(TRY_LEANER, "you");
        assertThat(nights.run().customers().trial().recipe()).isEqualTo(Memory.BY_ROW.toString());
    }

    @Test
    void aReportThatDiffersStopsTheTrialAndTheNextWayOutIsOffered() {
        warned();
        programs.approve(TRY_LEANER, "you");
        LocalDate night = nights.next();
        // Two shops' files where an order was sent twice, on different nights: the leaner program counts it twice.
        String earlier = store.list("orders/" + night.minusDays(1)).get(0);
        String row = store.read(earlier).lines().skip(1).findFirst().orElseThrow();
        String older = store.list("orders/" + night.minusDays(2)).get(0);
        store.write(older, store.read(older) + row + "\n");

        Nights.Night ran = nights.run();

        assertThat(ran.customers().met()).isTrue();
        assertThat(ran.customers().trial().same()).isFalse();
        assertThat(programs.view().trial()).isNull();
        assertThat(programs.view().stopped().why()).isEqualTo("its report wasn't the same");
        assertThat(proposed()).containsExactly(TRY_BIGGER);
        assertThat(nights.run().customers().trial()).isNull();
    }

    @Test
    void onceItHasRunOutThereIsNothingToCompareAndItSaysSo() {
        warned();
        while (memory.now().orElseThrow().state() != Memory.State.OUT) {
            assertThat(nights.run().night()).isBefore("2026-12-10");
        }
        assertThat(proposed()).containsExactly(SWITCH_LEANER);
        assertThat(programs.view().proposals().get(0).trial()).isNull();
        assertThatThrownBy(() -> programs.approve(TRY_LEANER, "you")).hasMessageContaining("is proposed now");

        programs.decline(SWITCH_LEANER, "you", null);
        programs.approve(SWITCH_BIGGER, "you");

        assertThat(nights.run().customers().met()).isTrue();
    }

    @Test
    void aTrialGoesOnAfterARestart() throws Exception {
        warned();
        programs.approve(TRY_LEANER, "you");
        nights(3);
        close();

        start();

        assertThat(programs.view().trial().option()).isEqualTo(Option.LEANER);
        assertThat(programs.view().trial().matched()).isEqualTo(3);
        nights(4);
        assertThat(proposed()).containsExactly(SWITCH_LEANER);
    }
}

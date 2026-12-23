package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Room made by moving what must be kept and needn't be quick: found by the same name, and never lost (slice 4). */
class MovingTest extends Wired {

    private static final Address COPIES = Address.parse("pkg:dataset/working-copies");
    private static final Address ORDERS = Address.parse("pkg:dataset/orders");
    private static final List<String> STEPS = List.of("copy-item", "check-copy", "point-name", "remove-original");

    private String move(String night) {
        return moves.move(ORDERS, List.of(night), Store.SLOWER, "move-orders-to-2026-10-04", "you");
    }

    /** What a reader gets for a night's orders, asking only by name. */
    private String orders(String night) {
        return store.list("orders/" + night).stream().map(f -> f + "\n" + store.read(f)).collect(Collectors.joining("\n"));
    }

    @Test
    void thePlannerPutsTheFourStepsInTheOnlySafeOrderAndEachWaitsForTheOneBefore() {
        assertThat(moves.recipe().waves()).isEqualTo(STEPS.stream().map(List::of).toList());
    }

    @Test
    void aMovedNightReadsTheSameByTheSameNameAndLeavesTheDisk() {
        nights.until(LocalDate.of(2026, 10, 2));
        String before = orders("2026-10-01");
        long used = disk.usage().used();

        assertThat(move("2026-10-01")).isNull();

        assertThat(orders("2026-10-01")).isEqualTo(before);
        assertThat(disk.item("orders", "2026-10-01")).isEmpty();
        assertThat(store.slower().usage().used()).isEqualTo(used - disk.usage().used()).isPositive();
        Deletions.Found found = deletions.find(ORDERS, "2026-10-01");
        assertThat(found.place()).isEqualTo("pkg:location/slower-storage");
        assertThat(found.asMoved()).isTrue();
        assertThat(found.millis()).isGreaterThanOrEqualTo(200); // it waits for each file
        assertThat(deletions.find(ORDERS, "2026-10-02").place()).isEqualTo("pkg:location/disk");

        // The app started again finds it too: the places are read back.
        assertThat(config.store(disk, catalogue, records).place("pkg:dataset/orders?id=2026-10-01")).isEqualTo(Store.SLOWER);
    }

    @Test
    void aMoveStoppedBeforeAnyStepLosesNothingAndIsFinishedByStartingAgain() {
        nights.until(LocalDate.of(2026, 10, 4));
        for (int i = 0; i < STEPS.size(); i++) {
            String step = STEPS.get(i);
            String night = "2026-10-0" + (i + 1);
            String before = orders(night);
            steps.before(s -> {
                if (s.equals(step)) {
                    throw new IllegalStateException("the power went");
                }
            });

            assertThat(move(night)).contains(step).contains("the power went");

            assertThat(orders(night)).as("stopped before %s", step).isEqualTo(before);
            assertThat(disk.item("orders", night)).as("the original, stopped before %s", step).isPresent();

            steps.before(s -> {});
            assertThat(move(night)).isNull();
            assertThat(orders(night)).isEqualTo(before);
            assertThat(disk.item("orders", night)).isEmpty();
        }
    }

    @Test
    void aCopyThatIsNotTheSameStopsTheMoveAndTheOriginalStays() {
        nights.until(LocalDate.of(2026, 10, 2));
        String before = orders("2026-10-01");
        steps.before(s -> {
            if (s.equals("check-copy")) {
                store.at(Store.SLOWER).write("orders/2026-10-01/leeds.csv", "spoiled");
            }
        });

        assertThat(move("2026-10-01")).contains("check-copy").contains("isn't the same as the original");

        assertThat(store.place("pkg:dataset/orders?id=2026-10-01")).isEqualTo(Store.DISK);
        assertThat(orders("2026-10-01")).isEqualTo(before);

        steps.before(s -> {}); // the spoiled copy is made again
        assertThat(move("2026-10-01")).isNull();
        assertThat(orders("2026-10-01")).isEqualTo(before);
    }

    @Test
    void aMoveIsUndoneIfThereIsRoom() {
        nights.until(LocalDate.of(2026, 10, 2));
        String before = orders("2026-10-01");
        long used = disk.usage().used();
        move("2026-10-01");
        String id = "move-orders-to-2026-10-04";
        disk.write("other/filler.csv", "x".repeat((int) disk.usage().free() - 10_000));
        assertThatThrownBy(() -> proposals.undo(id, "you")).hasMessageContaining("stay where they are");
        disk.delete(disk.item("other", "filler").orElseThrow());

        Proposals.Decision d = proposals.undo(id, "you");

        assertThat(d.items()).isEqualTo(1);
        assertThat(d.made()).isEqualTo(d.promised()).isNegative();
        assertThat(disk.usage().used()).isEqualTo(used);
        assertThat(orders("2026-10-01")).isEqualTo(before);
        assertThat(deletions.find(ORDERS, "2026-10-01").place()).isEqualTo("pkg:location/disk");
        assertThat(store.slower().usage().used()).isZero();
        assertThatThrownBy(() -> proposals.undo(id, "you")).hasMessageContaining("nothing that");
        assertThatThrownBy(() -> proposals.undo("delete-orders-to-2026-10-04", "you")).hasMessageContaining("can't be undone");
    }

    @Test
    void onceThereIsTooLittleLeftToDeleteOldOrdersMoveAndNoReportIsMissed() {
        Proposals.Proposal p = null;
        while (p == null) {
            assertThat(nights.run().met()).isTrue();
            assertThat(nights.next()).isBefore("2027-03-01");
            while (proposals.now().isPresent() && p == null) {
                Proposals.Proposal now = proposals.now().get();
                if (now.action().equals(Proposals.MOVE)) {
                    p = now;
                } else {
                    proposals.approve(now.id(), "you", "reporting", false); // the cheapest goes first
                }
            }
        }
        LocalDate night = governor.now().orElseThrow().night();
        assertThat(p.dataset()).isEqualTo("pkg:dataset/orders");
        assertThat(p.items()).startsWith("2026-10-01").allSatisfy(
                i -> assertThat(LocalDate.parse(i).plusDays(90)).isBeforeOrEqualTo(night));
        assertThat(p.to().monthly()).isBetween(new java.math.BigDecimal("0.01"), new java.math.BigDecimal("0.10"));
        String id = p.id();
        assertThatThrownBy(() -> proposals.approve(id, "you", "intake", false)).hasMessageContaining("in charge");

        Proposals.Decision d = proposals.approve(id, "you", Proposals.IN_CHARGE, false);

        assertThat(d.stopped()).isNull();
        assertThat(d.items()).isEqualTo(p.items().size());
        assertThat(d.made()).isEqualTo(d.promised()).isPositive();
        assertThat(d.fullOnAfter()).isAfter(d.fullOnBefore()).isEqualTo(p.fullOn());
        // The copies deleted in December can still be made again: their orders moved, and are found by name.
        assertThat(deletions.find(COPIES, "2026-10-01").sourceKept()).isTrue();
        assertThat(nights.run().met()).isTrue();
    }
}

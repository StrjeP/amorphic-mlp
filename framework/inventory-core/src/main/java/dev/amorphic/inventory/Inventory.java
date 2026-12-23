package dev.amorphic.inventory;

import java.time.Duration;

/**
 * The inventory, seen from its callers. Presumed remote: every call has a deadline, returns a
 * value (never shared mutable state), and reports failure as a result rather than an exception.
 * The same interface is served in-process or by a separate inventory service.
 */
public interface Inventory {

    /** Observes the system now: every answer is from a look made for it, never from an earlier one. */
    Result observe(Duration timeout);

    /**
     * Takes note that a version is about to be started, or stopped on purpose. An inventory that can't be told says so,
     * and goes on working from what it sees.
     */
    default Told tell(Notice notice, Duration timeout) {
        return new NotNoted("this inventory can't be told anything");
    }

    sealed interface Told permits Noted, NotNoted {}

    record Noted() implements Told {}

    record NotNoted(String reason) implements Told {}

    sealed interface Result permits Observed, Unavailable {}

    /** A complete observation. */
    record Observed(InventorySnapshot snapshot) implements Result {}

    /** The inventory couldn't observe the system within the deadline, or a source failed. */
    record Unavailable(String reason) implements Result {}
}

package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.Objects;

/**
 * Evidence that a check passes: runs have sent {@code check} data holding {@code on}, and it never stopped the run.
 * The planner relies on a check to find a fact nothing earlier claims only where such evidence covers the data it
 * would be sent (a dataset holding at least {@code on}). Where a fact is claimed, the check is redundant at plan time
 * and needs no evidence; where nothing claims it and nothing shows the check passes, a plan resting on the check
 * would stop on any data that isn't already that way.
 */
public record Passed(Address check, Clause on) {

    public Passed {
        Objects.requireNonNull(check, "check");
        Objects.requireNonNull(on, "on");
    }

    /** Whether this evidence covers running {@code action} on a dataset holding {@code dataset}. */
    public boolean covers(Action action, Clause dataset) {
        return action.address().equals(check) && on.heldBy(dataset);
    }
}

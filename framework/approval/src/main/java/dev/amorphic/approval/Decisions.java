package dev.amorphic.approval;

import java.util.ArrayList;
import java.util.List;

/**
 * A demo's decision log: every decision, oldest first. Nothing reads the decisions except through this, so the log can
 * later be a store or an event stream.
 */
public interface Decisions {

    /** Appends a decision. */
    void add(Decision decision);

    /** Every decision, oldest first. */
    List<Decision> all();

    /** A log kept in memory only, for a demo run with no records and for tests. */
    static Decisions inMemory() {
        List<Decision> held = new ArrayList<>();
        return new Decisions() {
            @Override
            public synchronized void add(Decision decision) {
                held.add(decision);
            }

            @Override
            public synchronized List<Decision> all() {
                return List.copyOf(held);
            }
        };
    }
}

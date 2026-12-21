package dev.amorphic.approval;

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
}

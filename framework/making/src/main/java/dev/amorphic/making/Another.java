package dev.amorphic.making;

import java.time.Instant;

/**
 * One line about an instance that a team would have of its own, from a recipe that was approved for somebody else before. The
 * last line for each recipe and team says where that stands.
 *
 * @param happened one of the words below
 * @param of       the recipe as it was first wanted, but for this team: it would own what is made
 */
record Another(String schema, Instant at, String happened, Wanted of) {

    static final String SCHEMA = "pkg:schema/another@1.0";

    /** The people it concerns are asked. */
    static final String ASKED = "asked";
    /** They agreed, so the team may have one. */
    static final String APPROVED = "approved";
    /** Somebody else has it now. */
    static final String HANDED_ON = "handed-on";

    /** The filled recipe and the team, which there is one of. */
    String key() {
        return of.name() + " for " + of.by();
    }
}

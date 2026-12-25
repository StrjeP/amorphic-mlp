package dev.amorphic.making;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One line in the record of who uses what was started, besides its owner.
 *
 * @param happened one of the words below
 * @param instance what it is about, {@code pkg:instance/<name>}
 * @param team     whose use of it this is; for {@link #GIVEN_UP}, its owner
 * @param by       who did this, by name
 * @param as       whom they answered for
 * @param why      why, in their words
 * @param until    for {@link #GIVEN_UP}, the day from which it may be stopped although others use it; otherwise null
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Share(String schema, Instant at, String happened, String instance, String team, String by, String as, String why,
        LocalDate until) {

    static final String SCHEMA = "pkg:schema/share@1.0";

    /** The team would like to use it too. */
    static final String ASKED = "asked";
    /** Its owner agreed. */
    static final String SHARED = "shared";
    /** Its owner said no. */
    static final String REFUSED = "refused";
    /** The team doesn't use it any more. */
    static final String LEFT = "left";
    /** Its owner doesn't need it any more. */
    static final String GIVEN_UP = "given-up";
    /** The team was asked to take it over, and won't. */
    static final String NOT_TAKEN = "not-taken";

    /** The same, about whatever takes the place of the instance. */
    Share about(String other) {
        return new Share(schema, at, happened, other, team, by, as, why, until);
    }
}

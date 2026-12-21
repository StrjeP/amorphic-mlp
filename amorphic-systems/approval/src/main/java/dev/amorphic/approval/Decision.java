package dev.amorphic.approval;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.time.Instant;
import java.util.List;

/**
 * A decision, as recorded: appended to the demo's decision log and never changed.
 *
 * @param schema   {@link #SCHEMA} on every line written in this shape; a line without it was written before
 * @param at       the real moment it was made
 * @param on       the demo's own day (a night, a story day), or null where it has none
 * @param by       who made it
 * @param as       whom they answered for: an owner, a role; null if nobody in particular
 * @param how      one of {@link #APPROVED}, {@link #WITHDRAWN}, {@link #DECLINED}, {@link #MADE}, {@link #STOPPED},
 *                 {@link #BY_HAND} or {@link #IN_ADVANCE}
 * @param proposal the proposal's id, or null for a change nobody proposed
 * @param kind     the proposal's kind, in the demo's words
 * @param subject  what it is about, or null
 * @param why      why, in words
 * @param evidence what it rested on, in words
 * @param changes  what was done, in words ({@code pkg:catalogue/published change 58})
 * @param details  the demo's own, as JSON; null if nothing
 * @param closes   true when it made a proposal that ends every round on its subject; null otherwise
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Decision(String schema, Instant at, String on, String by, String as, String how, String proposal,
        String kind, Address subject, String why, List<String> evidence, List<String> changes, JsonNode details,
        Boolean closes) {

    /** The shape every decision is written in from now on. */
    public static final String SCHEMA = "pkg:schema/decision@1.0";

    /** An approval given. */
    public static final String APPROVED = "approved";
    /** An approval taken back. */
    public static final String WITHDRAWN = "withdrawn";
    /** A proposal turned down. */
    public static final String DECLINED = "declined";
    /** The change carried out. */
    public static final String MADE = "made";
    /** Stopped by the governor itself: a wait, or a trial. */
    public static final String STOPPED = "stopped";
    /** A change nobody proposed. */
    public static final String BY_HAND = "by-hand";
    /** An approval given ahead of time, or taken back. */
    public static final String IN_ADVANCE = "in-advance";

    public Decision {
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        changes = changes == null ? List.of() : List.copyOf(changes);
        closes = Boolean.TRUE.equals(closes) ? Boolean.TRUE : null;
    }

    /** Whom the approval was for: {@code as}, or {@code by} where nobody in particular. */
    public String approver() {
        return as != null ? as : by;
    }
}

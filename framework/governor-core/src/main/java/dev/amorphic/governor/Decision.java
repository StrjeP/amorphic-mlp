package dev.amorphic.governor;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.approval.InAdvance;
import java.time.Instant;
import java.util.List;

/**
 * One decision about the running system, kept for later: a governor proposal a person approved, or a change a person
 * made by hand. It says when, who, what changed and the evidence it rested on, so the move can be accounted for
 * afterwards. Fields that don't apply are null.
 *
 * @param how        "approved" (a governor proposal), "approved, needs the app redeployed", "by hand",
 *                   "by hand, deploying the app" or "redeployed for an approval" (the app started with the table);
 *                   for a whole move, {@link #IN_ADVANCE} when it is approved, {@link #AS_APPROVED} for each step the
 *                   governor then makes, and {@link #ENDED} when the approval is over
 * @param change     "table" (routing), "catalogue", or "move" (an approval of a whole move, given or ended)
 * @param generation the address table's generation once applied (tables only)
 * @param table      the table now applied, or to be applied after a redeploy
 * @param catalogueChangeNumber the catalogue's change number afterwards (written as catalogueVersion until 22 December 2026)
 * @param deploy     for a redeploy, the deploy's id, so a restart of the same deploy isn't recorded twice
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Decision(Instant at, String by, String how, String change, String proposal, String rule, String why,
        String evidence, List<String> seen, Long generation, String table, String catalogue,
        @JsonAlias("catalogueVersion") String catalogueChangeNumber, String deploy) {

    /** A whole move, approved by a person. {@code why} says what it lets the governor do. */
    public static final String IN_ADVANCE = "approved in advance";
    /** One step of it, made by the governor: {@code by} is who approved the move. */
    public static final String AS_APPROVED = "as approved in advance";
    /** The approval is over: {@code by} is who ended it, the governor or a person. */
    public static final String ENDED = "ended";

    /** A step of a whole move that {@code by} approved. */
    static Decision step(Instant at, String by, Proposal p, long generation) {
        return new Decision(at, by, AS_APPROVED, "table", p.id(), p.rule(), p.why(), p.gate(), p.seen(), generation,
                p.toTable(), null, null, null);
    }

    /** The approval of a whole move, given or ended, as the shared governor keeps it. */
    static Decision move(dev.amorphic.approval.Decision d) {
        return new Decision(d.at(), d.by(), InAdvance.given(d).held() ? IN_ADVANCE : ENDED, "move", null, null, d.why(),
                null, null, null, null, null, null, null);
    }

    static Decision approved(Instant at, String by, Proposal p, Governor.ApproveResult result) {
        return switch (result) {
            case Governor.Applied a -> new Decision(at, by, "approved", "table", p.id(), p.rule(), p.why(), p.gate(),
                    p.seen(), a.generation(), p.toTable(), null, null, null);
            case Governor.NeedsRebuild r -> new Decision(at, by, "approved, needs the app redeployed", "table", p.id(),
                    p.rule(), p.why(), p.gate(), p.seen(), null, p.toTable(), null, null, null);
            case Governor.Changed c -> new Decision(at, by, "approved", "catalogue", p.id(), p.rule(), p.why(),
                    p.gate(), p.seen(), null, null, c.catalogue(), c.changeNumber(), null);
            case Governor.Rejected r -> throw new IllegalArgumentException("a rejected approval decides nothing");
        };
    }

    /** A table a person applied by hand, named by where it came from. */
    public static Decision byHand(Instant at, String by, String source, long generation, String table) {
        return new Decision(at, by, "by hand", "table", null, null, source, null, null, generation, table, null, null,
                null);
    }

    /**
     * The app started with a table, after a redeploy: by hand (a stage that needs the app rebuilt), or to carry out
     * an approved proposal that needed it ({@code proposal} not null). The approval is recorded on its own; this is
     * its outcome.
     */
    public static Decision redeployed(Instant at, String by, String source, String proposal, long generation,
            String table, String deploy) {
        String how = proposal == null ? "by hand, deploying the app" : "redeployed for an approval";
        return new Decision(at, by, how, "table", proposal, null, source, null, null, generation, table, null, null,
                deploy);
    }
}

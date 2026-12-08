package dev.amorphic.governor;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/**
 * One decision about the running system, kept for later: a governor proposal a person approved, or a change a person
 * made by hand. It says when, who, what changed and the evidence it rested on, so the move can be accounted for
 * afterwards. Fields that don't apply are null.
 *
 * @param how        "approved" (a governor proposal), "approved, needs the app redeployed" or "by hand"
 * @param change     "table" (routing) or "catalogue"
 * @param generation the address table's generation once applied (tables only)
 * @param table      the table now applied, or to be applied after a redeploy
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Decision(Instant at, String by, String how, String change, String proposal, String rule, String why,
        String evidence, List<String> seen, Long generation, String table, String catalogue,
        String catalogueVersion) {

    static Decision approved(Instant at, String by, Proposal p, Governor.ApproveResult result) {
        return switch (result) {
            case Governor.Applied a -> new Decision(at, by, "approved", "table", p.id(), p.rule(), p.why(), p.gate(),
                    p.seen(), a.generation(), p.toTable(), null, null);
            case Governor.NeedsRebuild r -> new Decision(at, by, "approved, needs the app redeployed", "table", p.id(),
                    p.rule(), p.why(), p.gate(), p.seen(), null, p.toTable(), null, null);
            case Governor.Changed c -> new Decision(at, by, "approved", "catalogue", p.id(), p.rule(), p.why(),
                    p.gate(), p.seen(), null, null, c.catalogue(), c.version());
            case Governor.Rejected r -> throw new IllegalArgumentException("a rejected approval decides nothing");
        };
    }

    /** A table a person applied by hand, named by where it came from. */
    public static Decision byHand(Instant at, String by, String source, long generation, String table) {
        return new Decision(at, by, "by hand", "table", null, null, source, null, null, generation, table, null, null);
    }
}

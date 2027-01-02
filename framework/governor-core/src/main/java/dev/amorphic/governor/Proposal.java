package dev.amorphic.governor;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.approval.CatalogueChange;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.RoutingView;
import java.time.Instant;
import java.util.List;

/**
 * A proposed address table and everything behind it: the rule that fired, why, and the evidence.
 *
 * @param basedOnGeneration the live table generation the proposal was made from; approval fails if it has changed
 * @param gate              how the rule's evidence gate was met, in words (null if the rule has no gate)
 * @param fromTable         the live table, rendered in the stage-file layout
 * @param toTable           the proposed table, in the same layout
 * @param needsRebuild      true if the app must be rebuilt to honour it (folding a module in)
 * @param seen              the mismatches in the evidence when it was proposed, in words: the instances compared and
 *                          the topology, and any outcome whose shadow result differed (empty if none)
 * @param change            for a proposal about a recipe (spec 05, section 41), the catalogue change it makes; null for
 *                          a proposed address table. A change leaves the table as it is: {@code fromTable} and
 *                          {@code toTable} are the live table, and {@code toRoles} its roles.
 * @param wholeMove         the rest of the move this is a step of, in words, if all of it can be approved at once
 *                          ({@link Governor#approveWholeMove}); null if this is its last step, or a change on its own
 * @param asked             what a person asked for, in their words, and who they are, if this is a step towards it; else null
 */
public record Proposal(
        String id,
        Instant createdAt,
        long basedOnGeneration,
        String capability,
        String rule,
        String why,
        String gate,
        EvidenceView evidence,
        String fromTable,
        String toTable,
        List<RoutingView.Role> toRoles,
        boolean needsRebuild,
        List<String> seen,
        CatalogueChange change,
        @JsonInclude(JsonInclude.Include.NON_NULL) String wholeMove,
        @JsonInclude(JsonInclude.Include.NON_NULL) String asked) {

    public Proposal {
        toRoles = List.copyOf(toRoles);
        seen = seen == null ? List.of() : List.copyOf(seen);
    }

    public Proposal(String id, Instant createdAt, long basedOnGeneration, String capability, String rule, String why,
            String gate, EvidenceView evidence, String fromTable, String toTable, List<RoutingView.Role> toRoles,
            boolean needsRebuild) {
        this(id, createdAt, basedOnGeneration, capability, rule, why, gate, evidence, fromTable, toTable, toRoles,
                needsRebuild, List.of(), null, null, null);
    }

    public Proposal(String id, Instant createdAt, long basedOnGeneration, String capability, String rule, String why,
            String gate, EvidenceView evidence, String fromTable, String toTable, List<RoutingView.Role> toRoles,
            boolean needsRebuild, List<String> seen) {
        this(id, createdAt, basedOnGeneration, capability, rule, why, gate, evidence, fromTable, toTable, toRoles,
                needsRebuild, seen, null, null, null);
    }
}

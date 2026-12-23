package dev.amorphic.approval;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.List;

/**
 * What a governor proposes. The demo works out its proposals afresh each time it looks; nothing here is stored.
 *
 * @param id        what people approve it by, such as {@code publish-1.2}
 * @param kind      the demo's word for it ({@code publish}, {@code delete}, {@code try}); never switched on here, and
 *                  in time an address of its own
 * @param subject   what it is about: a recipe, a dataset, a location, a build
 * @param why       why it is proposed, in words
 * @param evidence  what it rests on, in words
 * @param approvers who must approve it
 * @param changes   the catalogue changes approving it makes
 * @param details   whatever else the demo shows or carries out, as JSON; null if nothing
 * @param closes    whether carrying it out ends every round on its subject, so earlier approvals no longer count
 */
public record Proposal(String id, String kind, Address subject, String why, List<String> evidence,
        Approvers approvers, List<CatalogueChange> changes, JsonNode details, boolean closes) {

    public Proposal {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("a proposal needs an id to be approved by");
        }
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        approvers = approvers == null ? new Approvers.Anyone() : approvers;
        changes = changes == null ? List.of() : List.copyOf(changes);
    }
}

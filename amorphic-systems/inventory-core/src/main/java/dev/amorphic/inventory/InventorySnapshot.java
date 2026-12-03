package dev.amorphic.inventory;

import java.time.Instant;
import java.util.List;

/**
 * One observation of the system. Immutable, and built fresh on every call.
 *
 * @param ready           true when every remote address answers /health, the evidence belongs to the live
 *                        table's generation, and there is enough of it to judge
 * @param notReadyBecause why it isn't ready, in plain words (empty when ready)
 * @param placements      what the live table routes, and how each address is doing
 * @param catalogue       every catalogued version and how it is currently used
 * @param problems        mismatches between the table and the catalogue; reported, not acted on
 * @param catalogueCopy   the state of the catalogue copy this observation used (spec 05), or null if not known
 */
public record InventorySnapshot(
        Instant observedAt,
        long generation,
        String tableSource,
        boolean ready,
        List<String> notReadyBecause,
        int minEvidence,
        List<Placement> placements,
        EvidenceView evidence,
        List<CatalogueEntry> catalogue,
        List<String> problems,
        CatalogueView.State catalogueCopy) {

    public InventorySnapshot(Instant observedAt, long generation, String tableSource, boolean ready,
            List<String> notReadyBecause, int minEvidence, List<Placement> placements, EvidenceView evidence,
            List<CatalogueEntry> catalogue, List<String> problems) {
        this(observedAt, generation, tableSource, ready, notReadyBecause, minEvidence, placements, evidence, catalogue,
                problems, null);
    }

    /**
     * One routed role: where it is bound, whether it answers {@code /health}, and who answers there ({@code /meta},
     * spec 03). {@code answered} is null when the observation didn't ask.
     */
    public record Placement(String capability, String role, String address, String bindingType, String url,
            Integer weight, HealthCheck health, MetaCheck answered) {

        public Placement(String capability, String role, String address, String bindingType, String url,
                Integer weight, HealthCheck health) {
            this(capability, role, address, bindingType, url, weight, health, null);
        }
    }

    /**
     * One catalogued version: the roles it plays in the address table, and, for tooling the table doesn't
     * route yet, where it is actually running.
     */
    public record CatalogueEntry(String capability, String kind, String address, List<String> locations,
            String withdrawn, String planned, List<String> routedAs, String runningAs) {}

    public InventorySnapshot {
        notReadyBecause = List.copyOf(notReadyBecause);
        placements = List.copyOf(placements);
        catalogue = List.copyOf(catalogue);
        problems = List.copyOf(problems);
    }
}

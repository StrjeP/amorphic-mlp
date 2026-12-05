package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One observation of the system. Immutable, and built fresh on every call.
 *
 * @param ready           true when every remote address answers /health, the evidence belongs to the live
 *                        table's generation, and there is enough of it to judge
 * @param notReadyBecause why it isn't ready, in plain words (empty when ready)
 * @param placements      what the live table routes, and how each address is doing
 * @param catalogue       every catalogued version and how it is currently used
 * @param problems        mismatches between the table and the catalogue; reported, not acted on
 * @param catalogueCache   the state of the catalogue copy this observation used (spec 05), or null if not known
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
        CatalogueView.State catalogueCache) {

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
     * route yet, where it is actually running. {@code from} names the catalogue it came from when that is not the one
     * read first (the workshop, by referral); null otherwise.
     */
    public record CatalogueEntry(String capability, String kind, String address, List<String> locations,
            String withdrawn, String planned, List<String> routedAs, String runningAs, String from) {

        public CatalogueEntry(String capability, String kind, String address, List<String> locations,
                String withdrawn, String planned, List<String> routedAs, String runningAs) {
            this(capability, kind, address, locations, withdrawn, planned, routedAs, runningAs, null);
        }
    }

    /**
     * The versions running now: each routed address that answers {@code /health} (or runs in-process), and tooling
     * seen running where the table doesn't route it. This is what the planner may use (only what is observed).
     */
    public Set<Address> available() {
        Set<Address> out = new LinkedHashSet<>();
        for (Placement p : placements) {
            if (p.health() != null && p.health().healthy()) {
                parse(p.address(), out);
            }
        }
        for (CatalogueEntry e : catalogue) {
            if (e.runningAs() != null) {
                parse(e.address(), out);
            }
        }
        return out;
    }

    private static void parse(String address, Set<Address> into) {
        try {
            into.add(Address.parse(address));
        } catch (AddressException e) {
            // A bad routed address is already reported among the problems; it is simply not available.
        }
    }

    public InventorySnapshot {
        notReadyBecause = List.copyOf(notReadyBecause);
        placements = List.copyOf(placements);
        catalogue = List.copyOf(catalogue);
        problems = List.copyOf(problems);
    }
}

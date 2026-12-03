package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * The app's evidence counters for one address table generation, in the shapes the app records them: each comparison
 * names the two instances compared and the topology it was last seen on (spec 03), and each outcome counts its served
 * result against its shadow result (spec 04).
 */
public record EvidenceView(long generation, List<Served> served, List<Comparison> comparisons,
        List<Outcome> outcomes) {

    public record Served(String address, String binding, long total) {}

    /** Which instance served and which shadowed; either is null when the app doesn't know who answered. */
    public record Instances(String served, String shadow) {}

    /**
     * @param instances the two instances compared, or null if not known
     * @param topology  the address of the topology this comparison was last seen on ({@code pkg:topology/…}), or null
     */
    public record Comparison(String served, String shadow, Instances instances, String topology, long total,
            long matches, long mismatches, long consecutiveMatches) {

        public Comparison(String served, String shadow, long total, long matches, long mismatches,
                long consecutiveMatches) {
            this(served, shadow, null, null, total, matches, mismatches, consecutiveMatches);
        }

        /** In words: the addresses compared and, where known, who answered for each. */
        public String describe() {
            return side(served, instances == null ? null : instances.served()) + " vs "
                    + side(shadow, instances == null ? null : instances.shadow());
        }

        private static String side(String address, String instance) {
            return instance == null ? address : instance + " (" + address + ")";
        }
    }

    /**
     * One outcome's served results against the results the shadow would have given.
     *
     * @param lastMismatch the latest time they differed, or null if they never have
     */
    public record Outcome(String outcome, long total, long matches, long mismatches, OutcomeMismatch lastMismatch) {

        public Outcome(String outcome, long total, long matches, long mismatches) {
            this(outcome, total, matches, mismatches, null);
        }
    }

    /**
     * What an outcome came to when served, and what it would have come to on the shadow's answers (or why the shadow
     * gave none), on the topology named.
     */
    public record OutcomeMismatch(JsonNode served, JsonNode shadow, String shadowError, String topology) {}

    public EvidenceView {
        served = List.copyOf(served);
        comparisons = List.copyOf(comparisons);
        outcomes = outcomes == null ? List.of() : List.copyOf(outcomes);
    }

    public EvidenceView(long generation, List<Served> served, List<Comparison> comparisons) {
        this(generation, served, comparisons, List.of());
    }

    public long servedTotal() {
        return served.stream().mapToLong(Served::total).sum();
    }
}

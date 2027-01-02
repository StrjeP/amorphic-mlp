package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * The app's evidence counters for one address table generation, in the shapes the app records them: each comparison
 * names the two instances compared and the topology it was last seen on (spec 03), each outcome counts its served
 * result against its shadow result (spec 04), and each departure counts the runs of a planned recipe whose step was
 * served by another version than its plan chose.
 */
public record EvidenceView(long generation, List<Served> served, List<Comparison> comparisons,
        List<Outcome> outcomes, List<Departure> departures) {

    public record Served(String address, String binding, long total) {}

    /** Which instance served and which shadowed; either is null when the app doesn't know who answered. */
    public record Instances(String served, String shadow) {}

    /**
     * @param instances the two instances compared, or null if not known
     * @param topology  the address of the topology this comparison was last seen on ({@code pkg:topology/…}), or null
     * @param differed  requests that the two answered differently: a few, those asked most often first
     */
    public record Comparison(String served, String shadow, Instances instances, String topology, long total,
            long matches, long mismatches, long consecutiveMatches, List<Differed> differed) {

        public Comparison {
            differed = differed == null ? List.of() : List.copyOf(differed);
        }

        public Comparison(String served, String shadow, Instances instances, String topology, long total,
                long matches, long mismatches, long consecutiveMatches) {
            this(served, shadow, instances, topology, total, matches, mismatches, consecutiveMatches, List.of());
        }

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
     * One request that two versions answered differently, {@code times} times.
     *
     * @param input  what was asked, as it was sent
     * @param shadow what the other version answered, or why it gave no answer
     */
    public record Differed(JsonNode input, long times, String served, String shadow) {

        /** "amount 732.98, from GBP, to USD". */
        public String asked() {
            return input.properties().stream().map(e -> e.getKey() + " " + e.getValue().asText())
                    .collect(java.util.stream.Collectors.joining(", "));
        }
    }

    /**
     * One outcome's served results against the results the shadow would have given.
     *
     * @param lastMismatch the latest time they differed, or null if they never have
     * @param against      the shadow recipe compared, a newer recipe for the same outcome being proved (spec 04, section
     *                     10); null when the comparison was of a step's versions within one recipe
     * @param cost         what a run of each recipe cost on average, over the runs where both answered; null when
     *                     there is no {@code against}, or none has answered yet
     */
    public record Outcome(String outcome, long total, long matches, long mismatches, OutcomeMismatch lastMismatch,
            String against, Cost cost) {

        public Outcome(String outcome, long total, long matches, long mismatches, OutcomeMismatch lastMismatch,
                String against) {
            this(outcome, total, matches, mismatches, lastMismatch, against, null);
        }

        public Outcome(String outcome, long total, long matches, long mismatches, OutcomeMismatch lastMismatch) {
            this(outcome, total, matches, mismatches, lastMismatch, null, null);
        }

        public Outcome(String outcome, long total, long matches, long mismatches) {
            this(outcome, total, matches, mismatches, null, null, null);
        }

        /** "outcome quote@1.0", or "outcome quote@1.0 against quote@1.1". */
        public String describe() {
            return "outcome " + outcome + (against == null ? "" : " against the recipe " + against);
        }
    }

    /** What a run of the served recipe cost, and of the recipe {@code against} it, on average. */
    public record Cost(RecipeCost served, RecipeCost against) {

        /** Whether the recipe against makes more calls, on average, than the served one. */
        public boolean againstCostsMore() {
            return served != null && against != null && against.calls() > served.calls();
        }

    }

    /**
     * Over {@code runs}, the average calls a run made and the milliseconds its steps took. Calls are exact; time is
     * only a guide, since a recipe run beside another runs in the background, after the served one has answered.
     */
    public record RecipeCost(long runs, double calls, double ms) {

        /** "3.0 calls a run". */
        public String describe() {
            return String.format(java.util.Locale.ROOT, "%.1f calls a run", calls);
        }
    }

    /**
     * What an outcome came to when served, and what it would have come to on the shadow's answers (or why the shadow
     * gave none), on the topology named.
     */
    public record OutcomeMismatch(JsonNode served, JsonNode shadow, String shadowError, String topology) {}

    /**
     * Runs of a planned recipe in which {@code step} was served by {@code resolved} (as {@code role}: serving or
     * canary) though the plan chose {@code planned}. Within the step's major, so the contract held, but not what was
     * intended: the routing has moved on since the plan was made, or a canary took the call.
     *
     * @param plan     the plan's address ({@code pkg:plan/<name>?hash=...})
     * @param topology the topology of the latest such run, or null
     */
    public record Departure(String plan, String outcome, String step, String planned, String resolved, String role,
            long total, String topology) {

        /** In words, for holds and proposals. */
        public String describe() {
            return "plan " + plan + " (" + outcome + "): step " + step + " was served by " + resolved + " as " + ("serve".equals(role) ? "the serving version" : role)
                    + ", not the planned " + planned + ", in " + total + (total == 1 ? " run" : " runs")
                    + (topology == null ? "" : ", last on " + topology);
        }
    }

    public EvidenceView {
        served = List.copyOf(served);
        comparisons = List.copyOf(comparisons);
        outcomes = outcomes == null ? List.of() : List.copyOf(outcomes);
        departures = departures == null ? List.of() : List.copyOf(departures);
    }

    public EvidenceView(long generation, List<Served> served, List<Comparison> comparisons, List<Outcome> outcomes) {
        this(generation, served, comparisons, outcomes, List.of());
    }

    public EvidenceView(long generation, List<Served> served, List<Comparison> comparisons) {
        this(generation, served, comparisons, List.of());
    }

    public long servedTotal() {
        return served.stream().mapToLong(Served::total).sum();
    }
}

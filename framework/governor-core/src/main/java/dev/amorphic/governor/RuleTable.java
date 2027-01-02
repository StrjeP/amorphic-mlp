package dev.amorphic.governor;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The governor's rule table (governor-rules.yaml). The first rule whose situation matches is used. */
public record RuleTable(List<Rule> rules) {

    static final String SPEC_NOT_NEEDED = "old-spec-not-needed";

    static final Set<String> SITUATIONS = Set.of("shadow-withdrawn", "coming-in-misses-newest", "coming-in-deprecated", "mismatch", "serving-alone-newer",
            "shadow-newer", "canary-below", "canary-at-least", "shadow-older", "serving-alone-remote",
            "in-process-shadow", "service-shadow",
            // A recipe in the workshop, made from a plan and newer than the one serving (spec 05, section 41).
            "recipe-mismatch", "recipe-costlier", "recipe-private", "recipe-shadow",
            // A specification that is deprecated, and that nothing running was built for (spec 05, section 55).
            RuleTable.SPEC_NOT_NEEDED);
    static final Set<String> PROPOSALS = Set.of("shadow-newest", "hold", "canary", "promote", "drop-shadow",
            "shadow-in-process", "widen-to-shadow", "publish", "withdraw-spec");
    /** Proposals that bring a module in-process, so the running app has to be rebuilt with it first. */
    static final Set<String> NEEDS_REBUILD = Set.of("shadow-in-process");

    /** Proposals that are steps of one move, a version taking over: it answers some customers, then more, then everyone. */
    static final Set<String> TAKING_OVER = Set.of("canary", "promote");

    /** The situations about a recipe; the rest are about a capability's versions. */
    static final Set<String> RECIPE_SITUATIONS = Set.of("recipe-mismatch", "recipe-costlier", "recipe-private", "recipe-shadow");

    /**
     * @param gate   minimum consecutive matches (with zero mismatches) before the rule may propose; null for none
     * @param weight canary weight the situation is measured against, and the weight a canary proposal uses
     */
    public record Rule(String id, String when, Integer gate, Integer weight, String propose, String why) {}

    public RuleTable {
        rules = List.copyOf(rules);
        for (Rule r : rules) {
            if (r.id() == null || !SITUATIONS.contains(r.when()) || !PROPOSALS.contains(r.propose())) {
                throw new IllegalArgumentException("invalid rule " + r.id() + ": when=" + r.when() + " propose="
                        + r.propose() + " (situations " + SITUATIONS + ", proposals " + PROPOSALS + ")");
            }
            boolean needsWeight = r.when().startsWith("canary-") || r.propose().equals("canary");
            if (needsWeight && (r.weight() == null || r.weight() < 0 || r.weight() > 100)) {
                throw new IllegalArgumentException("rule " + r.id() + " needs a weight between 0 and 100");
            }
        }
    }

    boolean takingOver(String ruleId) {
        return rules.stream().anyMatch(r -> r.id().equals(ruleId) && TAKING_OVER.contains(r.propose()));
    }

    /**
     * What {@code rule} and the rules after it do with a version that is taking over, as the share of customers it
     * answers after each: 10, 50, 100. Empty if they don't lead to its answering everyone.
     */
    List<Integer> sharesFrom(Rule rule) {
        List<Integer> shares = new ArrayList<>();
        Rule r = rule;
        while (r != null && r.propose().equals("canary") && (shares.isEmpty() || r.weight() > shares.getLast())) {
            int weight = r.weight();
            shares.add(weight);
            r = rules.stream().filter(n -> n.when().equals("canary-below") && weight < n.weight()
                    || n.when().equals("canary-at-least") && weight >= n.weight()).findFirst().orElse(null);
        }
        if (r == null || !r.propose().equals("promote")) {
            return List.of();
        }
        shares.add(100);
        return List.copyOf(shares);
    }

    /** The rules that a version taking over goes by, as they are now: what makes each step, and what stops it. */
    String rulesForTakingOver() {
        return rules.stream().filter(r -> !RECIPE_SITUATIONS.contains(r.when()))
                .filter(r -> TAKING_OVER.contains(r.propose()) || r.propose().equals("hold"))
                .map(r -> r.id() + ": when " + r.when() + (r.gate() == null ? "" : ", gate " + r.gate())
                        + (r.weight() == null ? "" : ", weight " + r.weight()) + ", " + r.propose())
                .collect(java.util.stream.Collectors.joining("; "));
    }

    public static RuleTable load(Path path) {
        try {
            RuleTable t = new ObjectMapper(new YAMLFactory())
                    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
                    .readValue(Files.readString(path), RuleTable.class);
            if (t == null || t.rules() == null || t.rules().isEmpty()) {
                throw new IllegalArgumentException("rule table " + path + " has no rules");
            }
            return t;
        } catch (java.nio.file.NoSuchFileException e) {
            throw new IllegalArgumentException("cannot read rule table " + path + ": file not found", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read rule table " + path + ": " + e.getMessage(), e);
        }
    }
}

package dev.amorphic.pipeline;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the runs show (slice 2): for each recipe that ran, how many runs, what the catalogue says a run costs and what
 * the runs measured, and any step whose measure disagrees with its catalogued cost, which is evidence in itself
 * (decision 13). Beside them, the planner's plan with its catalogued cost; it hasn't run yet.
 */
public final class Evidence {

    private final NightlyRuns runs;
    private final Planning planning;

    public Evidence(NightlyRuns runs, Planning planning) {
        this.runs = runs;
        this.planning = planning;
    }

    /** A step that did other work than the catalogue says it costs. */
    public record Disagreement(String step, String served, int passes, int copies, Map<String, Long> catalogued) {}

    /**
     * One recipe's runs. {@code catalogued} is what the catalogue says its last run's steps cost, added up;
     * {@code measured} what the runs did, averaged over them.
     */
    public record RecipeRuns(String outcome, String plan, int runs, Map<String, Long> catalogued,
            Map<String, Double> measured, List<Disagreement> disagreements) {}

    /** The planner's plan by the catalogue's costs, not yet run. */
    public record Planned(String plan, Map<String, Long> catalogued, int runs) {}

    public record View(List<RecipeRuns> recipes, Planned planned, String summary) {}

    public View view() {
        Map<String, List<NightlyRuns.RunRecord>> byRecipe = new LinkedHashMap<>();
        runs.runs().stream().filter(r -> r.failure() == null)
                .forEach(r -> byRecipe.computeIfAbsent(r.outcome() + " " + r.plan(), k -> new ArrayList<>()).add(r));

        List<RecipeRuns> recipes = new ArrayList<>();
        byRecipe.values().forEach(list -> {
            NightlyRuns.RunRecord last = list.get(list.size() - 1);
            Map<String, Long> catalogued = new LinkedHashMap<>();
            last.steps().forEach(s -> s.catalogued().forEach((m, n) -> catalogued.merge(m, n, Long::sum)));
            last.bundles().forEach(b -> b.catalogued().forEach((m, n) -> catalogued.merge(m, n, Long::sum)));
            Map<String, Double> measured = new LinkedHashMap<>();
            measured.put(NightlyRuns.PASSES, list.stream().mapToInt(NightlyRuns.RunRecord::passes).average().orElse(0));
            measured.put(NightlyRuns.COPIES, list.stream().mapToInt(NightlyRuns.RunRecord::copies).average().orElse(0));
            Map<String, Disagreement> disagreements = new LinkedHashMap<>();
            list.forEach(r -> r.steps().stream().filter(s -> s.bundle() == null && !s.asCatalogued())
                    .forEach(s -> disagreements.putIfAbsent(s.step() + " " + s.passes() + " " + s.copies(),
                            new Disagreement(s.step(), s.served(), s.passes(), s.copies(), s.catalogued()))));
            // A bundle's parts are weighed together, against what the catalogue says they cost sharing a pass.
            list.forEach(r -> r.bundles().stream().filter(b -> !b.asCatalogued()).forEach(b -> {
                String parts = String.join(" + ", b.parts());
                disagreements.putIfAbsent(parts + " " + b.passes() + " " + b.copies(),
                        new Disagreement(parts, b.bundle(), b.passes(), b.copies(), b.catalogued()));
            }));
            recipes.add(new RecipeRuns(last.outcome(), last.plan(), list.size(), catalogued, measured,
                    List.copyOf(disagreements.values())));
        });

        Planning.View p = planning.plan();
        Planned planned = p.plan() == null ? null : new Planned(p.plan().address(), p.plan().cost(),
                (int) runs.runs().stream().filter(r -> p.plan().address().equals(r.plan())).count());

        StringBuilder summary = new StringBuilder();
        if (recipes.isEmpty()) {
            summary.append("No runs yet.");
        }
        for (RecipeRuns r : recipes) {
            summary.append(r.runs()).append(r.runs() == 1 ? " run" : " runs").append(" of ")
                    .append(r.plan() == null ? r.outcome() : "the planner's plan")
                    .append(": ").append(count(r.measured().get(NightlyRuns.PASSES), "pass", "passes")).append(" and ")
                    .append(count(r.measured().get(NightlyRuns.COPIES), "copy", "copies")).append(" a run, ")
                    .append(r.disagreements().isEmpty() ? "as the catalogue says." : "not as the catalogue says.")
                    .append(" ");
        }
        if (planned != null && planned.runs() == 0) {
            summary.append("By the catalogue the planner's plan makes ")
                    .append(count(planned.catalogued().getOrDefault(NightlyRuns.PASSES, 0L), "pass", "passes"))
                    .append(" and ")
                    .append(count(planned.catalogued().getOrDefault(NightlyRuns.COPIES, 0L), "copy", "copies"))
                    .append("; it hasn't run yet.");
        }
        return new View(recipes, planned, summary.toString().trim());
    }

    /** "1 copy", "3 copies", "2.5 copies". */
    private static String count(double n, String one, String many) {
        return fmt(n) + " " + (n == 1 ? one : many);
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.format("%.1f", d);
    }
}

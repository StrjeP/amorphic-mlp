package dev.amorphic.pipeline;

import java.util.function.Supplier;

import dev.amorphic.catalogue.Catalogue;

import dev.amorphic.catalogue.FileCatalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Bundle;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Cost;
import dev.amorphic.planner.Plan;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import dev.amorphic.planner.Replay;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the planner makes of the report: the cheapest plan by the catalogue's costs, weighed in the order
 * {@code problems.yaml} names (passes, then copies, slice 2), beside what the recipe the teams run costs by the same
 * measure; each as a graph, which step takes from which, and the waves of steps that run side by side (slice 3).
 * The plan fuses steps that work row by row into one pass ({@link Bundle}, slice 4). The plan's recipe can be run
 * ({@link #run}), and added to the workshop ({@link #add}, slice 6), where it can be widened to shadow.
 */
public final class Planning {

    private final Composer composer;
    private final Supplier<CatalogueCopy> catalogue;
    private final Problems problems;
    private final NightlyRuns runs;
    private final FileCatalogue workshop;

    public Planning(Composer composer, Supplier<CatalogueCopy> catalogue, Problems problems, NightlyRuns runs,
            FileCatalogue workshop) {
        this.composer = composer;
        this.catalogue = catalogue;
        this.problems = problems;
        this.runs = runs;
        this.workshop = workshop;
    }

    /** What adding the plan's recipe to the workshop did: its address, and whether it was added now or already held. */
    public record Added(String recipe, String outcome, boolean already, String workshopVersion) {}

    /**
     * Adds the plan's recipe to the workshop, as the next minor version of the outcome, private to the planner
     * ({@link PlannedRecipes}); a plan already held is left as it is.
     */
    public Added add() {
        if (workshop == null) {
            throw new IllegalStateException("this app has no workshop");
        }
        Recipe recipe = composer.recipe(NightlyRuns.OUTCOME);
        Problem problem = problems.get(recipe.name()).over(catalogue.get());
        if (!(Planner.plan(problem) instanceof PlanResult.Found found)) {
            throw new IllegalArgumentException("the planner found no way to the report");
        }
        Catalogue seen = Catalogue.join(catalogue.get().catalogue(), workshop.current().catalogue());
        return switch (PlannedRecipes.add(workshop, seen, Address.of(recipe.address().kind(), recipe.name()),
                recipe.input(), recipe.description(), problem, found.plan())) {
            case PlannedRecipes.Added a -> new Added(a.recipe().address().toString(), recipe.name(), false, a.changeNumber());
            case PlannedRecipes.AlreadyHeld h -> new Added(h.recipe().address().toString(), recipe.name(), true,
                    workshop.current().changeNumber());
            case PlannedRecipes.Refused r -> throw new IllegalArgumentException("the workshop refused the recipe: "
                    + r.reason());
        };
    }

    /** One step: its name, its team, the version it runs, whether it checks or transforms, and its cost. */
    public record StepView(String step, String owner, String action, String kind, Map<String, Long> cost) {}

    /**
     * A way to the report, planned or written by hand: its address, its steps, what they cost in all, which steps each
     * step takes from ({@code feeds}), and the steps in waves, each wave's steps running side by side.
     */
    public record Way(String address, List<StepView> steps, Map<String, Long> cost, Map<String, Set<String>> feeds,
            List<List<String>> waves, List<BundleView> bundles) {}

    /**
     * Steps fused into one pass: the bundle's address, its parts, what it requires and ensures (derived from the
     * parts) and what it costs.
     */
    public record BundleView(String address, List<String> parts, Map<String, String> requires,
            Map<String, String> ensures, Map<String, Long> cost) {

        static BundleView of(Bundle b) {
            return new BundleView(b.address().toString(), b.parts(), text(b.contract().requires()),
                    text(b.contract().ensures()), b.cost().measures());
        }

        private static Map<String, String> text(Map<String, Clause> clauses) {
            Map<String, String> m = new java.util.TreeMap<>();
            clauses.forEach((field, clause) -> m.put(field, clause.toString()));
            return m;
        }
    }

    /**
     * @param weigh    the costs that matter, in order
     * @param plan     the planner's plan, or null when there is none ({@code noPlan} says why)
     * @param recipe   the recipe serving the outcome now
     * @param cheaper  whether the plan costs less than the recipe, weighed in that order
     */
    public record View(String problem, List<String> weigh, Way plan, String noPlan, Way recipe, boolean cheaper,
            String summary) {}

    public View plan() {
        Recipe recipe = composer.recipe(NightlyRuns.OUTCOME);
        Problems.Spec spec = problems.get(recipe.name());
        Problem problem = spec.over(catalogue.get());

        Replay replay = Replay.of(recipe, spec.have(), catalogue.get().catalogue().actions());
        List<StepView> recipeSteps = new ArrayList<>();
        replay.steps().forEach(s -> recipeSteps.add(step(s.name(), s.action())));
        Way current = new Way(recipe.address().toString(), recipeSteps, replay.cost().measures(), recipe.feeds(),
                recipe.waves(), List.of());

        PlanResult result = Planner.plan(problem);
        if (result instanceof PlanResult.NoPlan none) {
            return new View(spec.name(), spec.weigh(), null, "nothing ensures " + none.unreachable(), current, false,
                    "The planner found no way to the report.");
        }
        Plan plan = ((PlanResult.Found) result).plan();
        List<StepView> planSteps = new ArrayList<>();
        for (int i = 0; i < plan.steps().size(); i++) {
            planSteps.add(step(plan.names().get(i), plan.steps().get(i)));
        }
        Recipe planRecipe = recipe(recipe, problem, plan);
        Way planned = new Way(plan.address().toString(), planSteps, plan.cost().measures(), planRecipe.feeds(),
                planRecipe.waves(), plan.bundles().stream().map(BundleView::of).toList());
        boolean cheaper = Cost.weighed(spec.weigh()).compare(plan.cost(), replay.cost()) < 0;
        String fused = plan.bundles().stream().map(b -> ", " + number(b.parts().size()) + " of them in one pass")
                .collect(Collectors.joining());
        return new View(spec.name(), spec.weigh(), planned, null, current, cheaper,
                "The planner's plan: " + words(plan.cost(), spec.weigh()) + ", in " + planSteps.size()
                        + " steps" + fused + ". The recipe the teams run: " + words(replay.cost(), spec.weigh())
                        + ", in " + recipeSteps.size() + " steps.");
    }

    /** Runs the plan's recipe for {@code night}, as the planner (the recipe is private to it), and records the run. */
    public NightlyRuns.RunRecord run(String night) {
        Recipe recipe = composer.recipe(NightlyRuns.OUTCOME);
        Problem problem = problems.get(recipe.name()).over(catalogue.get());
        if (!(Planner.plan(problem) instanceof PlanResult.Found found)) {
            throw new IllegalArgumentException("the planner found no way to the report");
        }
        return runs.run(night, recipe(recipe, problem, found.plan()), PlanRecipe.PLANNER);
    }

    /** The plan as a recipe for the outcome's next version, private to the planner. */
    private Recipe recipe(Recipe current, Problem problem, Plan plan) {
        Address next = PlannedRecipes.next(Address.of(current.address().kind(), current.name()), catalogue.get().catalogue());
        return PlanRecipe.of(next, current.input(), current.description(), problem, plan);
    }

    private StepView step(String name, Action action) {
        return action == null ? new StepView(name, null, null, null, Map.of())
                : new StepView(name, NightlyRuns.owner(catalogue.get(), action.address()), action.address().toString(),
                        action.contract().kind().text(), action.cost().measures());
    }

    private static String number(int n) {
        return n < 10 ? List.of("none", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine").get(n)
                : String.valueOf(n);
    }

    /** "4 passes and 3 copies", measures in the order weighed. */
    static String words(Cost cost, List<String> weigh) {
        return weigh.stream().map(m -> cost.get(m) + " " + (cost.get(m) == 1 ? one(m) : m))
                .collect(Collectors.joining(" and "));
    }

    private static String one(String measure) {
        return measure.endsWith("ies") ? measure.substring(0, measure.length() - 3) + "y"
                : measure.endsWith("sses") ? measure.substring(0, measure.length() - 2)
                : measure.endsWith("s") ? measure.substring(0, measure.length() - 1) : measure;
    }
}

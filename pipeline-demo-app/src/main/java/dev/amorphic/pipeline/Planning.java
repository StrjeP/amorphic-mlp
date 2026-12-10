package dev.amorphic.pipeline;

import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Cost;
import dev.amorphic.planner.Plan;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import dev.amorphic.planner.Replay;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What the planner makes of the report (slice 2): the cheapest plan by the catalogue's costs, weighed in the order
 * {@code problems.yaml} names (passes, then copies), beside what the recipe the teams run costs by the same measure.
 * Planning only: nothing is added to the catalogue or run.
 */
public final class Planning {

    private final Composer composer;
    private final CatalogueCopy catalogue;
    private final Problems problems;

    public Planning(Composer composer, CatalogueCopy catalogue, Problems problems) {
        this.composer = composer;
        this.catalogue = catalogue;
        this.problems = problems;
    }

    /** One step: its name, its team, the version it runs, whether it checks or transforms, and its cost. */
    public record StepView(String step, String owner, String action, String kind, Map<String, Long> cost) {}

    /** A way to the report, planned or written by hand: its address, its steps and what they cost in all. */
    public record Way(String address, List<StepView> steps, Map<String, Long> cost) {}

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
        Problem problem = spec.over(catalogue);

        Replay replay = Replay.of(recipe, spec.have(), catalogue.catalogue().actions());
        List<StepView> recipeSteps = new ArrayList<>();
        replay.steps().forEach(s -> recipeSteps.add(step(s.name(), s.action())));
        Way current = new Way(recipe.address().toString(), recipeSteps, replay.cost().measures());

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
        Way planned = new Way(plan.address().toString(), planSteps, plan.cost().measures());
        boolean cheaper = Cost.weighed(spec.weigh()).compare(plan.cost(), replay.cost()) < 0;
        return new View(spec.name(), spec.weigh(), planned, null, current, cheaper,
                "The planner's plan: " + words(plan.cost(), spec.weigh()) + ", in " + planSteps.size()
                        + " steps. The recipe the teams run: " + words(replay.cost(), spec.weigh()) + ", in "
                        + recipeSteps.size() + " steps.");
    }

    private StepView step(String name, Action action) {
        return action == null ? new StepView(name, null, null, null, Map.of())
                : new StepView(name, NightlyRuns.owner(catalogue, action.address()), action.address().toString(),
                        action.contract().kind().text(), action.cost().measures());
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

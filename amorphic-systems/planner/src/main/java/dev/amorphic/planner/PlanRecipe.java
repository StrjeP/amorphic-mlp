package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.composer.Recipe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a plan into a recipe the composer runs (spec 04). Each step is one of the plan's actions: it asks for the
 * action's major version ({@code bake@1.*}), keeps the plan's exact choice as {@code planned} ({@code bake@1.0}), and
 * is sent its contract's request schema. Each field the action requires is taken from the dataset the plan gives it:
 * a field of the input ({@code input.flour}) or of an earlier step's reply ({@code prove.dough}). Unless the planner
 * chose otherwise, that is the latest dataset that satisfies the field, so a step gets the most worked-on value
 * (proved dough rather than the dough it was proved from).
 *
 * <p>A recipe's result is its last step's output, so every want must be ensured by the last step. The recipe names the
 * plan's address, so every call it makes is recorded with the plan it came from.
 *
 * <p>A recipe made from a plan starts private to the planner ({@link #PLANNER}): no other caller can have it until
 * its visibility is widened, each step earned by evidence and approved.
 */
public final class PlanRecipe {

    /** The caller a new recipe is private to. */
    public static final String PLANNER = "planner";

    private PlanRecipe() {}

    /**
     * @param outcome the outcome the recipe is for, {@code pkg:outcome/<name>@<version>}
     * @param input   the schema of the outcome's input, whose fields are the problem's {@code have}
     * @throws IllegalArgumentException naming the reason, when the plan can't be a recipe
     */
    public static Recipe of(Address outcome, Address input, String description, Problem problem, Plan plan) {
        if (plan.steps().isEmpty()) {
            throw new IllegalArgumentException("the plan has no steps (what is wanted is already held), so there is"
                    + " no recipe to run");
        }
        List<String> faults = plan.faults(problem);
        if (!faults.isEmpty()) {
            throw new IllegalArgumentException("the plan doesn't check out: " + String.join("; ", faults));
        }

        // Each step asks for its action's major, is sent its contract's request, and takes each field from the
        // dataset the plan gives it, named as a recipe names it (input.<field> or <step>.<field>).
        List<String> names = plan.names();
        List<Recipe.Step> steps = new ArrayList<>();
        for (int i = 0; i < plan.steps().size(); i++) {
            Action action = plan.steps().get(i);
            Map<String, String> with = new LinkedHashMap<>(new java.util.TreeMap<>(plan.with().get(i)));
            // Ask for the major: every version in it keeps the contract, so the routing may serve, shadow or canary
            // any of them. The plan's own choice is kept as planned, so serving another is seen as a departure.
            Address major = action.address().at(action.major() + ".*");
            steps.add(new Recipe.Step(names.get(i), major, action.contract().request(), null, null, with,
                    action.address()));
        }

        // The result is the last step's output: what it ensured, on the datasets it gave back.
        int lastIndex = plan.steps().size() - 1;
        Action last = plan.steps().get(lastIndex);
        Datasets held = plan.held();
        List<Clause> outputs = new ArrayList<>();
        last.contract().ensures().keySet().forEach(field -> held.get(last.contract().passesThrough()
                ? plan.with().get(lastIndex).get(field) : names.get(lastIndex) + "." + field).ifPresent(outputs::add));
        List<Clause> notInResult = Facts.of(outputs).unsatisfied(problem.want());
        if (!notInResult.isEmpty()) {
            throw new IllegalArgumentException("a recipe's result is its last step's output, but " + last
                    + " doesn't ensure " + Facts.text(notInResult) + " (it comes from an earlier step)");
        }
        return new Recipe(outcome, input, description, steps, plan.address(), Visibility.privateTo(PLANNER));
    }
}

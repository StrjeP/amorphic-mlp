package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.composer.Recipe;
import java.util.ArrayList;
import java.util.HashMap;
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
 * <p>A check or an update passes its dataset through, so every step after it that uses the same dataset takes it from
 * there ({@code wash.pan} rather than {@code input.pan}). Otherwise nothing in the recipe would make the later step
 * wait, and it could run beside the very check the plan put before it.
 *
 * <p>A recipe's result is its last step's output when the last step ensures every want. Otherwise the result is
 * gathered ({@link Recipe.Result}): one field per want, taken from the latest dataset that holds it, under the schema
 * {@code pkg:schema/<outcome>-result@1.0}. Where the last step checks what an earlier one gave back whole, the result is
 * that whole, and not the checker's reply around it. The recipe's steps form a graph, as the plan's datasets do, so steps that
 * don't take from each other run at the same time. The recipe names the plan's address, so every call it makes is
 * recorded with the plan it came from.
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
        // Where each dataset was last handed on by a step that passes it through, once one has.
        Map<String, String> handedOn = new HashMap<>();
        Datasets named = plan.held();
        for (int i = 0; i < plan.steps().size(); i++) {
            Action action = plan.steps().get(i);
            Map<String, String> with = new LinkedHashMap<>();
            new java.util.TreeMap<>(plan.with().get(i)).forEach((field, source) -> {
                String dataset = named.resolve(source);
                with.put(field, handedOn.getOrDefault(dataset, dataset));
            });
            if (action.contract().passesThrough()) {
                String step = names.get(i);
                Map<String, String> given = plan.with().get(i);
                action.contract().ensures().keySet()
                        .forEach(field -> handedOn.put(named.resolve(given.get(field)), step + "." + field));
            }
            // Ask for the major: every version in it keeps the contract, so the routing may serve, shadow or canary
            // any of them. The plan's own choice is kept as planned, so serving another is seen as a departure.
            Address major = action.address().at(action.major() + ".*");
            // A part of a bundle says so: the composer runs the bundle's parts as one pass where it can.
            Address bundle = plan.bundleOf(names.get(i)).map(Bundle::address).orElse(null);
            steps.add(new Recipe.Step(names.get(i), major, action.contract().request(), null, null, with,
                    action.address(), bundle));
        }

        // The result is the last step's output, if that holds every want: what it ensured, on the datasets it gave back.
        int lastIndex = plan.steps().size() - 1;
        Action last = plan.steps().get(lastIndex);
        Datasets held = plan.held();
        List<Clause> outputs = new ArrayList<>();
        last.contract().ensures().keySet().forEach(field -> held.get(last.contract().passesThrough()
                ? plan.with().get(lastIndex).get(field) : Datasets.output(names.get(lastIndex), field)).ifPresent(outputs::add));
        Recipe.Result result = null;
        if (!Facts.of(outputs).unsatisfied(problem.want()).isEmpty()) {
            // Gathered instead: each want from the latest dataset holding it, named by its field.
            Map<String, String> gather = new java.util.TreeMap<>();
            for (Clause want : problem.want().stream().sorted(java.util.Comparator.comparing(Clause::toString))
                    .toList()) {
                String source = held.candidates(want).get(0);
                String field = source.substring(source.indexOf('.') + 1);
                gather.put(gather.containsKey(field) ? source.replace('.', '-') : field,
                        handedOn.getOrDefault(source, source));
            }
            result = new Recipe.Result(Address.of("schema", outcome.name() + "-result").at("1.0"), gather);
        } else if (last.contract().passesThrough()) {
            // The last step hands on, in one of its fields, what an earlier step gave back whole: the result is that whole.
            List<String> wanted = problem.want().stream().map(w -> held.candidates(w).get(0)).distinct().toList();
            if (wanted.size() == 1 && !wanted.get(0).contains(".")) {
                result = new Recipe.Result(held.get(wanted.get(0)).orElseThrow().schema(),
                        Map.of(Recipe.Result.WHOLE, handedOn.get(wanted.get(0))));
            }
        }
        return new Recipe(outcome, input, description, steps, plan.address(), Visibility.privateTo(PLANNER), result);
    }
}

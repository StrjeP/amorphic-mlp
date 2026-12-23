package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolver;
import dev.amorphic.composer.Recipe;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A recipe, whoever wrote it, run on paper against the contracts of its steps: what each step is given, what it
 * ensures, and which checks ensure nothing that wasn't already held. A plan the planner makes never repeats a check
 * (it never schedules a step that adds nothing), but a recipe written by hand may, and this says so, naming the step
 * that first ensured each fact and the transforms that kept it since.
 *
 * <p>This is the plan-time claim: a check is redundant if every step keeps its contract. Whether they did is for the
 * evidence of runs to show.
 */
public final class Replay {

    /**
     * One step, replayed.
     *
     * @param action      the version whose contract was used: the one the recipe planned, else the highest catalogued
     *                    version its capability matches; null if none has a contract
     * @param with        the dataset given to each field the contract requires
     * @param alreadyHeld what the step ensured that was held already, and where each had come from
     * @param found       what a check found that nothing earlier claimed: the recipe rests on the check passing
     * @param addsNothing whether everything the step ensures was held already
     * @param fault       why the step couldn't be replayed, or null; no later step is replayed after one
     */
    public record Step(String name, Action action, Map<String, String> with, List<Datasets.AlreadyHeld> alreadyHeld,
            List<Datasets.Found> found, boolean addsNothing, String fault) {

        public Step {
            alreadyHeld = List.copyOf(alreadyHeld);
            found = List.copyOf(found);
        }

        /**
         * A step that passes its data through (a check or an update) and ensures nothing new: the recipe would be the
         * same without it, if every step keeps its word.
         */
        public boolean redundant() {
            return fault == null && action != null && action.contract().passesThrough() && addsNothing;
        }
    }

    private final List<Step> steps;
    private final Datasets held;

    private Replay(List<Step> steps, Datasets held) {
        this.steps = List.copyOf(steps);
        this.held = held;
    }

    /**
     * Replays {@code recipe}, starting from {@code have} (each field of the outcome's input and the clause it
     * satisfies), with the contracts of {@code actions} (the catalogued versions).
     */
    public static Replay of(Recipe recipe, Map<String, Clause> have, List<Action> actions) {
        Datasets held = Datasets.of(have);
        List<Step> out = new ArrayList<>();
        for (Recipe.Step step : recipe.steps()) {
            Optional<Action> action = action(step, actions);
            if (action.isEmpty()) {
                out.add(new Step(step.name(), null, Map.of(), List.of(), List.of(), false, "no catalogued version of "
                        + step.capability() + " has a contract, so nothing can be said about it"));
                break;
            }
            if (step.fansOut()) {
                out.add(new Step(step.name(), action.get(), Map.of(), List.of(), List.of(), false,
                        "it runs once per item, which a replay doesn't follow yet"));
                break;
            }
            Map<String, String> with = new LinkedHashMap<>();
            String fault = null;
            for (Map.Entry<String, Clause> r : action.get().contract().requires().entrySet()) {
                String expression = step.with().get(r.getKey());
                if (expression == null) {
                    fault = "it isn't given '" + r.getKey() + "', which its contract requires";
                    break;
                }
                Optional<Clause> dataset = held.get(expression);
                if (dataset.isEmpty()) {
                    fault = "'" + r.getKey() + "' is given " + expression + ", which isn't a dataset held here";
                    break;
                }
                if (!r.getValue().heldBy(dataset.get())) {
                    fault = "'" + r.getKey() + "' is given " + expression + ", which holds " + dataset.get()
                            + ", not " + r.getValue();
                    break;
                }
                with.put(r.getKey(), expression);
            }
            if (fault != null) {
                out.add(new Step(step.name(), action.get(), with, List.of(), List.of(), false, fault));
                break;
            }
            Datasets.Applied applied = held.apply(step.name(), action.get(), with);
            out.add(new Step(step.name(), action.get(), with, applied.alreadyHeld(), applied.found(), !applied.newSomething(), null));
            held = applied.after();
        }
        return new Replay(out, held);
    }

    private static Optional<Action> action(Recipe.Step step, List<Action> actions) {
        if (step.planned() != null) {
            Optional<Action> planned = actions.stream().filter(a -> a.address().equals(step.planned())).findFirst();
            if (planned.isPresent()) {
                return planned;
            }
        }
        Address capability = step.capability();
        return Resolver.resolve(capability, actions.stream().filter(a -> !a.isWithdrawn()).toList(),
                Preference.HIGHEST_VERSION).chosen();
    }

    public List<Step> steps() {
        return steps;
    }

    /** The checks that ensure nothing new, in recipe order. */
    public List<Step> redundant() {
        return steps.stream().filter(Step::redundant).toList();
    }

    /** What is held once the replay ends. */
    public Datasets held() {
        return held;
    }

    /** What the recipe costs by the catalogue: every replayed step's cost, added up, the redundant ones too. */
    public Cost cost() {
        return steps.stream().filter(s -> s.action() != null).map(s -> s.action().cost()).reduce(Cost.NONE, Cost::plus);
    }

    /** Whether every step was replayed. */
    public boolean complete() {
        return steps.stream().noneMatch(s -> s.fault() != null);
    }
}

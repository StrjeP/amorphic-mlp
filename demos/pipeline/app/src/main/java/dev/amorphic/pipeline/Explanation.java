package dev.amorphic.pipeline;

import java.util.function.Supplier;

import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Datasets;
import dev.amorphic.planner.Replay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The report's recipe, as the teams run it, read against its steps' contracts (slice 1): each step, whether it is a
 * check or a transform, and for each check that ensures nothing new, one line naming the team, the fact, and the
 * team and step that first made it true.
 */
public final class Explanation {

    private final Composer composer;
    private final Supplier<CatalogueCopy> catalogue;
    private final Problems problems;

    public Explanation(Composer composer, Supplier<CatalogueCopy> catalogue, Problems problems) {
        this.composer = composer;
        this.catalogue = catalogue;
        this.problems = problems;
    }

    /** One step: its team, whether it checks or transforms, and why it adds nothing, if it doesn't. */
    public record StepView(String step, String owner, String kind, String action, boolean redundant, String why,
            String fault) {}

    public record View(String outcome, String plan, List<StepView> steps, int redundant, String summary) {}

    /** The recipe that serves the report now, replayed. */
    public View explain() {
        Recipe recipe = composer.recipe(NightlyRuns.OUTCOME);
        Replay replay = Replay.of(recipe, problems.get(recipe.name()).have(), catalogue.get().catalogue().actions());
        Map<String, String> owners = new LinkedHashMap<>();
        replay.steps().forEach(s -> owners.put(s.name(),
                s.action() == null ? null : NightlyRuns.owner(catalogue.get(), s.action().address())));

        List<StepView> steps = new ArrayList<>();
        for (Replay.Step s : replay.steps()) {
            String kind = s.action() == null ? null : s.action().contract().kind().text();
            steps.add(new StepView(s.name(), owners.get(s.name()), kind,
                    s.action() == null ? null : s.action().address().toString(), s.redundant(),
                    s.redundant() ? why(s, owners) : null, s.fault()));
        }
        int redundant = replay.redundant().size();
        String summary = !replay.complete() ? "A step couldn't be read, so this stops before the end."
                : redundant == 0 ? "Every step adds something."
                : redundant == 1 ? "1 of " + steps.size() + " steps adds nothing: it checks what an earlier team already"
                        + " made true."
                : redundant + " of " + steps.size() + " steps add nothing: each checks what an earlier team already"
                        + " made true.";
        return new View(recipe.address().toString(), recipe.plan() == null ? null : recipe.plan().toString(), steps,
                redundant, summary);
    }

    /** "the orders from intake are already complete: Intake's intake made them so". */
    static String why(Replay.Step s, Map<String, String> owners) {
        List<String> parts = new ArrayList<>();
        for (Datasets.AlreadyHeld h : s.alreadyHeld()) {
            Datasets.Origin o = h.origin();
            String by = o == null ? "an earlier step" : o.ensuredBy().equals(Datasets.INPUT) ? "the input"
                    : team(owners.get(o.ensuredBy())) + "'s " + o.ensuredBy();
            String kept = o == null || o.keptBy().isEmpty() ? ""
                    : ", and " + String.join(" and ", o.keptBy()) + " kept them so";
            parts.add(from(h.source()) + " are already " + h.condition() + ": " + by + " made them so" + kept);
        }
        return String.join("; ", parts);
    }

    /** "the orders from intake", for {@code intake.orders}. */
    private static String from(String source) {
        int dot = source.indexOf('.');
        return dot < 0 ? "the " + source : "the " + source.substring(dot + 1) + " from " + source.substring(0, dot);
    }

    private static String team(String owner) {
        return owner == null ? "an unowned" : Character.toUpperCase(owner.charAt(0)) + owner.substring(1);
    }
}

package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Datasets;
import dev.amorphic.planner.Replay;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private final Composer composer;
    private final CatalogueCopy catalogue;
    private final Path problems;

    public Explanation(Composer composer, CatalogueCopy catalogue, Path problems) {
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
        Replay replay = Replay.of(recipe, have(recipe.name()), catalogue.catalogue().actions());
        Map<String, String> owners = new LinkedHashMap<>();
        replay.steps().forEach(s -> owners.put(s.name(),
                s.action() == null ? null : NightlyRuns.owner(catalogue, s.action().address())));

        List<StepView> steps = new ArrayList<>();
        for (Replay.Step s : replay.steps()) {
            String kind = s.action() == null ? null : s.action().contract().kind().text();
            steps.add(new StepView(s.name(), owners.get(s.name()), kind,
                    s.action() == null ? null : s.action().address().toString(), s.redundant(),
                    s.redundant() ? why(s, owners) : null, s.fault()));
        }
        int redundant = replay.redundant().size();
        String summary = !replay.complete() ? "The replay stopped before the end: see the step that couldn't be read."
                : redundant == 0 ? "Every step adds something."
                : redundant + " of " + steps.size() + " steps add nothing: each checks what an earlier team already"
                        + " made true.";
        return new View(recipe.address().toString(), recipe.plan() == null ? null : recipe.plan().toString(), steps,
                redundant, summary);
    }

    /** "intake.orders is already complete, made so by Intake's intake". */
    static String why(Replay.Step s, Map<String, String> owners) {
        List<String> parts = new ArrayList<>();
        for (Datasets.AlreadyHeld h : s.alreadyHeld()) {
            Datasets.Origin o = h.origin();
            String by = o == null ? "an earlier step" : o.ensuredBy().equals(Datasets.INPUT) ? "the input"
                    : team(owners.get(o.ensuredBy())) + "'s " + o.ensuredBy();
            String kept = o == null || o.keptBy().isEmpty() ? "" : ", and kept so by " + String.join(" and ", o.keptBy());
            parts.add(h.source() + " is already " + h.condition() + ", made so by " + by + kept);
        }
        return String.join("; ", parts);
    }

    private static String team(String owner) {
        return owner == null ? "an unowned" : Character.toUpperCase(owner.charAt(0)) + owner.substring(1);
    }

    /** What the outcome starts from, from problems.yaml. */
    Map<String, Clause> have(String outcome) {
        try {
            JsonNode p = YAML.readTree(Files.readString(problems)).path("problems").path(outcome);
            if (p.isMissingNode()) {
                throw new IllegalArgumentException("problems.yaml says nothing about " + outcome);
            }
            Map<String, Clause> have = new LinkedHashMap<>();
            p.path("have").properties().forEach(e -> have.put(e.getKey(), Clause.parse(e.getValue().asText())));
            return have;
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + problems, e);
        }
    }
}

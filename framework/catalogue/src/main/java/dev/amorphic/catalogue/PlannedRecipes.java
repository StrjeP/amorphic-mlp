package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Version;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Plan;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.Problem;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Adds a recipe the planner made to a catalogue it may write to, the workshop (spec 05, section 38): a new version of
 * the outcome, the next minor after the highest the planner can see, private to the planner, naming its plan. The same
 * plan already held, in any catalogue the planner sees, adds nothing.
 */
public final class PlannedRecipes {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private PlannedRecipes() {}

    /** What {@link #add} did. */
    public sealed interface Result permits Added, AlreadyHeld, Refused {}

    /** Added as {@code recipe}, the catalogue now at {@code changeNumber}. */
    public record Added(Recipe recipe, String changeNumber) implements Result {}

    /** The plan is already held, by {@code recipe}; nothing was added. */
    public record AlreadyHeld(Recipe recipe) implements Result {}

    /** The catalogue refused it, or the plan can't be a recipe. */
    public record Refused(String reason) implements Result {}

    /**
     * @param to      the catalogue to add to (it must take changes from the planner)
     * @param seen    every outcome the planner can see, in every catalogue (the joined answer)
     * @param outcome the outcome's name, {@code pkg:outcome/<name>}
     */
    public static Result add(FileCatalogue to, Catalogue seen, Address outcome, Address input, String description,
            Problem problem, Plan plan) {
        Optional<Recipe> held = seen.outcomes().stream().filter(r -> plan.address().equals(r.plan())).findFirst();
        if (held.isPresent()) {
            return new AlreadyHeld(held.get());
        }
        Recipe recipe;
        try {
            recipe = PlanRecipe.of(next(outcome, seen), input, description, problem, plan);
        } catch (IllegalArgumentException e) {
            return new Refused(e.getMessage());
        }
        String note = "Made by the planner from " + plan.address() + ", planned against catalogue change "
                + plan.catalogueChangeNumber() + ".";
        return switch (to.append(PlanRecipe.PLANNER, recipe.address(), aspects(recipe, plan.catalogueChangeNumber()), note)) {
            case FileCatalogue.Added a -> new Added(recipe, a.changeNumber());
            case FileCatalogue.Refused r -> new Refused(r.reason());
        };
    }

    /** The next minor version of {@code outcome} after the highest in {@code seen}; 1.0 if there is none. */
    public static Address next(Address outcome, Catalogue seen) {
        Version highest = null;
        for (Recipe r : seen.outcomes()) {
            if (r.address().kind().equals(outcome.kind()) && r.address().name().equals(outcome.name())) {
                Version v = r.address().version().orElseThrow();
                if (highest == null || v.isNewerThan(highest)) {
                    highest = v;
                }
            }
        }
        String version = highest == null ? "1.0" : highest.part(0) + "." + (highest.part(1) + 1);
        return Address.of(outcome.kind(), outcome.name()).at(version);
    }

    /** The recipe as a catalogue entry's aspects: {@code about}, {@code recipe}, {@code visibility} and {@code plan}. */
    public static Map<String, JsonNode> aspects(Recipe recipe, String catalogueChangeNumber) {
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        if (recipe.description() != null) {
            aspects.put(Aspects.ABOUT, F.objectNode().put("description", recipe.description()));
        }
        ObjectNode body = F.objectNode().put("input", recipe.input().toString());
        var steps = body.putArray("steps");
        for (Recipe.Step s : recipe.steps()) {
            ObjectNode step = steps.addObject().put("name", s.name()).put("capability", s.capability().toString())
                    .put("schema", s.schema().toString());
            if (s.each() != null) {
                step.put("each", s.each());
            }
            if (s.passThrough() != null) {
                step.putObject("pass-through").put("when", s.passThrough().when())
                        .put("equals", s.passThrough().equals());
            }
            if (!s.with().isEmpty()) {
                ObjectNode with = step.putObject("with");
                s.with().forEach(with::put);
            }
            if (s.planned() != null) {
                step.put("planned", s.planned().toString());
            }
            if (s.bundle() != null) {
                step.put("bundle", s.bundle().toString());
            }
        }
        if (recipe.result() != null) {
            ObjectNode result = body.putObject("result").put("schema", recipe.result().schema().toString());
            ObjectNode with = result.putObject("with");
            recipe.result().with().forEach(with::put);
        }
        aspects.put(Aspects.RECIPE, body);
        Visibility v = recipe.visibility();
        if (v != null) {
            ObjectNode vis = F.objectNode().put("stage", v.stage().name().toLowerCase(Locale.ROOT));
            if (!v.callers().isEmpty()) {
                var callers = vis.putArray("callers");
                v.callers().stream().sorted().forEach(callers::add);
            }
            aspects.put(Aspects.VISIBILITY, vis);
        }
        ObjectNode planAspect = F.objectNode().put("address", recipe.plan().toString());
        if (catalogueChangeNumber != null) {
            planAspect.put("catalogue", catalogueChangeNumber);
        }
        aspects.put(Aspects.PLAN, planAspect);
        return aspects;
    }
}

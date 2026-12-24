package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A recipe of parts with nothing left open, so that it can be followed (spec 10, section 6).
 *
 * @param recipe the one with the gap, whose owner still answers for it
 * @param parts  every part, and exactly which version it is
 * @param filled what went into each part that was left open
 * @param room   what it needs altogether: every part is there at once, so they are added
 */
public record FilledRecipe(RecipeOfParts recipe, Map<String, Address> parts, Map<String, Module> filled, Room room) {

    /**
     * A version that can be picked up and used in other programs.
     *
     * @param owner    who has to agree to a new way of reaching it
     * @param answers  the schema of the request it answers
     * @param starts   where to start, such as the name of a Java class
     * @param settings what whoever starts it has to give, each with what it is for
     */
    public record Module(Address address, String owner, Address answers, String starts, Map<String, String> settings,
            Room room) {
        public Module {
            settings = Collections.unmodifiableMap(new LinkedHashMap<>(settings));
        }
    }

    public FilledRecipe {
        parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
        filled = Collections.unmodifiableMap(new LinkedHashMap<>(filled));
    }

    /**
     * Refuses settings that the modules can't be started with, naming everything that is wrong at once. The values aren't
     * in the catalogue: they differ from one computer to the next, and some are private, so none is repeated here either.
     *
     * @param given the settings for each part that was left open, by its name
     */
    public void check(Map<String, Map<String, String>> given) {
        List<String> faults = new ArrayList<>();
        filled.forEach((part, module) -> {
            Map<String, String> its = given.getOrDefault(part, Map.of());
            module.settings().forEach((name, what) -> {
                if (its.get(name) == null || its.get(name).isBlank()) {
                    faults.add(module.address() + " has to be given its " + name + " (" + what + ")");
                }
            });
            its.keySet().stream().filter(name -> !module.settings().containsKey(name)).sorted()
                    .forEach(name -> faults.add(module.address() + " has no setting called " + name));
        });
        given.keySet().stream().filter(part -> !filled.containsKey(part)).sorted()
                .forEach(part -> faults.add(recipe.address() + " leaves no part open called " + part));
        if (!faults.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", faults));
        }
    }
}

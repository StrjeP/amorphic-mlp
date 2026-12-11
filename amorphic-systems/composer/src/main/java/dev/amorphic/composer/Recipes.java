package dev.amorphic.composer;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Preference;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Resolver;
import dev.amorphic.addressing.Visibility;
import java.util.List;
import java.util.function.Supplier;

/**
 * Where the composer gets an outcome's recipe: in the app, a lookup on the catalogue, which chooses (spec 05, pass 2).
 */
@FunctionalInterface
public interface Recipes {

    /** The recipe {@code outcome} resolves to when {@code caller} (an identity, or null) asks to serve it. */
    Resolution<Recipe> recipe(Address outcome, String caller);

    /**
     * The recipe {@code outcome} resolves to when {@code caller} asks for it for {@code use} (spec 01): to compare
     * (shadow), it may be one still being proved (spec 04, section 10). Recipes that only know how to serve say no
     * match for anything else.
     */
    default Resolution<Recipe> recipe(Address outcome, String caller, Visibility.Use use) {
        return use == Visibility.Use.SERVE ? recipe(outcome, caller)
                : new Resolution.NoMatch<>(outcome, "these recipes are only chosen to serve");
    }

    /**
     * An older recipe kept beside the one serving, to compare: the highest at stage shadow that isn't {@code served},
     * such as the recipe that served before a newer one was published, held as a fallback. Asked only when no newer
     * recipe is being proved. None by default.
     */
    default java.util.Optional<Recipe> heldBeside(Address outcome, String caller, Recipe served) {
        return java.util.Optional.empty();
    }

    /** Chooses among {@code recipes}, read each time, by best match for the caller and the use (spec 01). */
    static Recipes among(Supplier<List<Recipe>> recipes) {
        return new Recipes() {
            @Override
            public Resolution<Recipe> recipe(Address outcome, String caller) {
                return recipe(outcome, caller, Visibility.Use.SERVE);
            }

            @Override
            public Resolution<Recipe> recipe(Address outcome, String caller, Visibility.Use use) {
                return Resolver.resolve(outcome, recipes.get(), Preference.HIGHEST_VERSION, caller, use);
            }

            @Override
            public java.util.Optional<Recipe> heldBeside(Address outcome, String caller, Recipe served) {
                List<Recipe> held = recipes.get().stream()
                        .filter(r -> r.visibility().stage() == Visibility.Stage.SHADOW)
                        .filter(r -> !r.address().equals(served.address())).toList();
                return held.isEmpty() ? java.util.Optional.empty()
                        : Resolver.resolve(outcome, held, Preference.HIGHEST_VERSION, caller, Visibility.Use.SHADOW)
                                .chosen();
            }
        };
    }
}

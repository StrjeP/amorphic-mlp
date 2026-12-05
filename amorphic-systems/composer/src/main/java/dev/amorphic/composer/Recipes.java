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
        };
    }
}

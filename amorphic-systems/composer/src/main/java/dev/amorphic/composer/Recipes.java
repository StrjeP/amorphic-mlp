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

    /** Chooses among {@code recipes}, read each time, by best match for the caller (spec 01). */
    static Recipes among(Supplier<List<Recipe>> recipes) {
        return (outcome, caller) -> Resolver.resolve(outcome, recipes.get(), Preference.HIGHEST_VERSION, caller,
                Visibility.Use.SERVE);
    }
}

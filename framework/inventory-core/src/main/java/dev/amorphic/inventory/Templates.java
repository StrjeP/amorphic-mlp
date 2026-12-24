package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.RecipesOfParts;
import dev.amorphic.expectation.Expectation;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * The terms a version is held to where it is reached, from the catalogue's templates (spec 07, section 5): the template its entry
 * names, or else the one for where it runs. The catalogue is asked each time, so a changed template is used by the next
 * deployment.
 */
public final class Templates implements BiFunction<String, Address, Bindings.Terms> {

    private final Supplier<Catalogue> catalogue;
    private final Supplier<RecipesOfParts> recipes;

    public Templates(Supplier<Catalogue> catalogue) {
        this(catalogue, RecipesOfParts::none);
    }

    /** @param recipes the recipes of parts, which may name a template for what is made from them */
    public Templates(Supplier<Catalogue> catalogue, Supplier<RecipesOfParts> recipes) {
        this.catalogue = catalogue;
        this.recipes = recipes;
    }

    @Override
    public Bindings.Terms apply(String where, Address version) {
        Catalogue.Template t = catalogue.get().template(version, runs(where), recipes.get().template(version).orElse(null));
        try {
            return new Bindings.Terms(Expectation.read(t.starting()), Expectation.read(t.comingBack()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(t.address() + " can't be used: " + e.getMessage(), e);
        }
    }

    /** How something at {@code where} runs, as a placement says it: at a URL it is remote, and inside a host it is local. */
    private static String runs(String where) {
        return where.contains("://") ? "remote" : "local";
    }
}

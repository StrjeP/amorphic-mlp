package dev.amorphic.pipeline;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Recipes;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The report's recipes, with the fallback run only on the nights it is still held for (slice 8, decision 21): once
 * every cycle a night belongs to has been proved without it, the recipe held in shadow doesn't run that night. A
 * recipe on trial always runs; only one held beside the serving one is gated.
 */
final class FallbackGate implements Recipes {

    private final Recipes recipes;
    private final ThreadLocal<Boolean> held = ThreadLocal.withInitial(() -> true);

    FallbackGate(Recipes recipes) {
        this.recipes = recipes;
    }

    @Override
    public Resolution<Recipe> recipe(Address outcome, String caller) {
        return recipes.recipe(outcome, caller);
    }

    @Override
    public Resolution<Recipe> recipe(Address outcome, String caller, Visibility.Use use) {
        return recipes.recipe(outcome, caller, use);
    }

    @Override
    public Optional<Recipe> heldBeside(Address outcome, String caller, Recipe served) {
        return held.get() ? recipes.heldBeside(outcome, caller, served) : Optional.empty();
    }

    /** Runs {@code run} with the fallback held ({@code held}) or not, on this thread. */
    <T> T holding(boolean held, Supplier<T> run) {
        this.held.set(held);
        try {
            return run.get();
        } finally {
            this.held.remove();
        }
    }
}

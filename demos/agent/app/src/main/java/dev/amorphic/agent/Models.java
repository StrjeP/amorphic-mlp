package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.Recordings;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Recipe;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Cost;
import dev.amorphic.planner.Permission;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * What the catalogue says of the language models: what each may be sent and for which uses, and what it costs. A step names its
 * model in its address ({@code ?model=}); code names none, is sent nothing outside, and costs nothing here.
 */
public final class Models {

    /** Prices are for so many tokens. */
    private static final double TOKENS = 1_000_000;

    /** The measure of a plan that matters most here: how often it asks a model. */
    static final String CALLS = "calls";

    private final Supplier<CatalogueCopy> published;
    private final UnaryOperator<Address> realises;

    /** @param realises the full address a step's is served at */
    Models(Supplier<CatalogueCopy> published, UnaryOperator<Address> realises) {
        this.published = published;
        this.realises = realises;
    }

    /** The model that {@code version} runs on, if it runs on one. */
    static Optional<Address> of(Address version) {
        return version.qualifier("model").map(m -> Address.of("model", m));
    }

    private Optional<JsonNode> aspect(Address model, String name) {
        return published.get().entries().stream().filter(e -> e.address().equals(model) && e.aspects().containsKey(name))
                .map(e -> e.aspects().get(name).body()).findFirst();
    }

    /** What {@code model} may be sent; empty if nobody has said anything about it. */
    Optional<Permission> permission(Address model) {
        return aspect(model, "permission").map(Permission::read);
    }

    /**
     * {@code action} as the planner weighs it: what its model may be sent is part of what it requires, and asking a model is what it
     * costs ({@link #CALLS}).
     */
    Action onTerms(Action action) {
        return of(action.address()).map(model -> new Action(action.address(),
                permission(model).map(p -> p.on(action.contract())).orElse(action.contract()), action.withdrawn(), action.planned(),
                action.cost().plus(Cost.of(Map.of(CALLS, 1L))), action.fusion(), action.deprecated())).orElse(action);
    }

    /** How many times answering one ticket asks a model. */
    int calls(Recipe recipe) {
        return (int) versions(recipe).stream().filter(v -> of(v).isPresent()).count();
    }

    /** The full addresses of what serves {@code recipe}. */
    List<Address> versions(Recipe recipe) {
        return recipe.steps().stream().map(SupportSteps::chosen).map(realises).toList();
    }

    /** The models among what {@code versions} run on that nobody has signed for {@code use}. */
    List<Address> unsigned(Collection<Address> versions, Permission.Use use) {
        return versions.stream().flatMap(v -> of(v).stream()).distinct()
                .filter(m -> permission(m).filter(p -> p.covers(use)).isEmpty()).toList();
    }

    /** What answering cost, in dollars at the catalogue's prices; a model's thinking is charged as output. */
    double dollars(List<Support.StepAnswer> steps) {
        return steps.stream().mapToDouble(s -> s.tokens() == null ? 0 : dollars(Address.parse(s.served()), s.tokens())).sum();
    }

    private double dollars(Address version, Recordings.Tokens tokens) {
        Address model = of(version).orElseThrow();
        JsonNode price = aspect(model, "price").orElseThrow(() -> new IllegalStateException("the catalogue has no price for " + model));
        return (tokens.input() * price.path("input").asDouble()
                + (tokens.output() + tokens.thinking()) * price.path("output").asDouble()) / TOKENS;
    }

    /** What one answer costs on average over {@code results}, or null where there are none, or nothing says what they took. */
    Double average(Stream<Evals.Result> results) {
        var all = results.flatMap(r -> r.runs().stream()).mapToDouble(r -> dollars(r.steps())).summaryStatistics();
        return all.getCount() == 0 || all.getSum() == 0 ? null : all.getAverage();
    }
}

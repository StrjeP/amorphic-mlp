package dev.amorphic.composer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Reply;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.topology.Topology;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Turns an outcome request into a plan and runs it (spec 04).
 *
 * <ol>
 *   <li>Finds the outcome's recipe, by best match among the recipes it is given (spec 01).</li>
 *   <li>Chooses every step's route once, from one snapshot of the routing (section 5).</li>
 *   <li>Runs the steps wave by wave ({@link Recipe#waves()}): steps that don't take from each other run at the same
 *       time. One {@code invoke} per call, each caused by the outcome request (section 6). A compared leg is called
 *       in the background with the same request.</li>
 *   <li>Once every comparison is in, finishes the plan on the compared answers to give the shadow result (section
 *       8), and records the plan's topology and every call (section 7).</li>
 * </ol>
 *
 * The composer computes nothing itself: every step is an addressed call.
 */
public final class Composer {

    private final Recipes recipes;
    private final Router router;
    private final Executor background;
    private final TopologyLog topologies;
    private final InstanceRef caller;
    private final Clock clock;

    /**
     * @param recipes    the recipes to choose from, read each time (the catalogue's)
     */
    public Composer(Supplier<List<Recipe>> recipes, Router router, Executor background, TopologyLog topologies,
            InstanceRef caller, Clock clock) {
        this(Recipes.among(recipes), router, background, topologies, caller, clock);
    }

    /**
     * @param recipes    where each outcome's recipe comes from, asked on every run (the catalogue)
     * @param background where comparisons run
     * @param topologies where each plan's topology and calls are recorded, or null to record none
     * @param caller     the instance asking: the caller in every topology
     */
    public Composer(Recipes recipes, Router router, Executor background, TopologyLog topologies,
            InstanceRef caller, Clock clock) {
        this.recipes = recipes;
        this.router = router;
        this.background = background;
        this.topologies = topologies;
        this.caller = caller;
        this.clock = clock;
    }

    /** The recipe that {@code outcome} resolves to, for a caller who doesn't say who they are. */
    public Recipe recipe(Address outcome) {
        return recipe(outcome, null);
    }

    /**
     * The recipe that {@code outcome} resolves to for {@code caller} (an identity, or null): among the recipes that
     * caller may have to serve ({@link Visibility}), so a recipe still private to the planner, or meant for other
     * callers, is never chosen for anyone else.
     */
    public Recipe recipe(Address outcome, String caller) {
        if (!Recipe.KIND.equals(outcome.kind())) {
            throw new CompositionException(outcome + " isn't an outcome (pkg:" + Recipe.KIND + "/<name>)");
        }
        Resolution<Recipe> r = recipes.recipe(outcome, caller);
        if (r instanceof Resolution.NoMatch<Recipe> none) {
            throw new CompositionException("no recipe for " + outcome + ": " + none.reason());
        }
        return r.chosen().orElseThrow();
    }

    /**
     * Runs {@code outcome} for {@code request}, whose primary aspect is the outcome's input.
     *
     * @throws CompositionException if no plan can be made, or a step can't reach what it is routed to
     */
    public Run run(Address outcome, Envelope request) {
        return run(outcome, request, null);
    }

    /** As {@link #run(Address, Envelope)}, for {@code caller}: the recipe is one that caller may have. */
    public Run run(Address outcome, Envelope request, String caller) {
        Recipe recipe = recipe(outcome, caller);
        Router.Routing routing = router.begin();
        Map<String, Router.Route> routes = new LinkedHashMap<>();
        for (Recipe.Step step : recipe.steps()) {
            routes.put(step.name(), checked(step, routing.route(step)));
        }

        long start = System.nanoTime();
        Map<String, JsonNode> outputs = new java.util.concurrent.ConcurrentHashMap<>();
        Scope scope = new Scope(request.primary().body(), outputs, null);
        Ran steps = runSteps(recipe, routes, scope, request.id(), true);
        List<Run.StepRun> ran = steps.ran();
        if (steps.failure() != null) {
            Run.Failure f = steps.failure();
            Envelope error = Envelope.error(request, "step '" + f.step() + "'"
                    + (f.item() >= 0 ? ", item " + f.item() : "") + ": " + f.reason());
            return new Run(request, recipe, routing.generation(), error, f, ran,
                    CompletableFuture.completedFuture(new Run.Completed(null, null, null, List.of())), since(start));
        }
        Envelope reply = Envelope.reply(request, result(recipe, ran, scope));
        List<CompletableFuture<?>> pending = new ArrayList<>(ran.stream().flatMap(s -> s.calls().stream())
                .map(Run.Call::compared).filter(Objects::nonNull).toList());
        Run run = new Run(request, recipe, routing.generation(), reply, null, List.copyOf(ran), new CompletableFuture<>(),
                since(start));
        // A newer recipe being proved runs beside this one, once this one has answered (spec 04, section 10).
        Recipe other = shadowRecipe(outcome, caller, recipe);
        CompletableFuture<Run.RecipeShadow> beside = other == null ? CompletableFuture.completedFuture(null)
                : CompletableFuture.supplyAsync(() -> runBeside(other, routing, request), background);
        pending.add(beside);
        CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                .thenApply(v -> {
                    Run.Completed c = complete(run, routes);
                    return new Run.Completed(c.topology(), c.shadowResult(), c.shadowError(), c.shadowCalls(),
                            c.departures(), beside.join());
                })
                .whenComplete((c, e) -> {
                    if (e != null) {
                        run.completed().completeExceptionally(e);
                    } else {
                        run.completed().complete(c);
                    }
                });
        return run;
    }

    /**
     * The recipe {@code caller} may have to compare, when it isn't the one serving: a recipe still being proved. None
     * if the recipes can't say, or say the same one.
     */
    private Recipe shadowRecipe(Address outcome, String caller, Recipe served) {
        try {
            return recipes.recipe(outcome, caller, Visibility.Use.SHADOW).chosen()
                    .filter(r -> !r.address().equals(served.address())).orElse(null);
        } catch (RuntimeException e) {
            return null; // a shadow is never worth failing the request for
        }
    }

    /**
     * Runs {@code recipe} as a plan of its own beside the served one: a request of its own, caused by the outcome
     * request, each step on its served leg with no comparisons, recorded with its own topology and plan. Its result
     * is evidence, never the answer; anything that goes wrong is its error.
     */
    private Run.RecipeShadow runBeside(Recipe recipe, Router.Routing routing, Envelope outcomeRequest) {
        Envelope request = Envelope.request(outcomeRequest.primary(), outcomeRequest.id());
        try {
            Map<String, Router.Route> routes = new LinkedHashMap<>();
            for (Recipe.Step step : recipe.steps()) {
                routes.put(step.name(), new Router.Route(checked(step, routing.route(step)).served(), null));
            }
            long start = System.nanoTime();
            Map<String, JsonNode> outputs = new java.util.concurrent.ConcurrentHashMap<>();
            Scope scope = new Scope(request.primary().body(), outputs, null);
            Ran steps = runSteps(recipe, routes, scope, request.id(), false);
            if (steps.failure() != null) {
                Run.Failure f = steps.failure();
                return new Run.RecipeShadow(recipe, null, null, "step '" + f.step() + "'"
                        + (f.item() >= 0 ? ", item " + f.item() : "") + ": " + f.reason(), null);
            }
            Envelope reply = Envelope.reply(request, result(recipe, steps.ran(), scope));
            Run run = new Run(request, recipe, routing.generation(), reply, null, steps.ran(),
                    new CompletableFuture<>(), since(start));
            Run.Completed completed = new Run.Completed(record(run, List.of()), null, null, List.of(), departures(run));
            run.completed().complete(completed);
            return new Run.RecipeShadow(recipe, run, reply.primary().body(), null, completed);
        } catch (RuntimeException e) {
            return new Run.RecipeShadow(recipe, null, null, e.getMessage(), null);
        }
    }

    private static java.time.Duration since(long startNanos) {
        return java.time.Duration.ofNanos(System.nanoTime() - startNanos);
    }

    /** A route whose legs don't realise what the step asks for is refused: nothing falls back silently. */
    private static Router.Route checked(Recipe.Step step, Router.Route route) {
        for (Router.Leg leg : java.util.Arrays.asList(route.served(), route.compared())) {
            if (leg != null && !step.capability().matches(leg.resolved())) {
                throw new CompositionException("step '" + step.name() + "' asks for " + step.capability()
                        + ", but the routing gives " + leg.resolved());
            }
        }
        return route;
    }

    private record StepResult(Run.StepRun run, Run.Failure failure) {}

    private record Ran(List<Run.StepRun> ran, Run.Failure failure) {}

    /** Runs a wave's steps side by side: each on a thread of its own, since a step mostly waits on its call. */
    private static final Executor SIDE_BY_SIDE = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();

    /**
     * Runs the recipe's steps wave by wave, the steps of a wave at the same time, each step's output put in the scope
     * once its wave is done. Stops after the wave where a step fails, naming the first failure in step order.
     */
    private Ran runSteps(Recipe recipe, Map<String, Router.Route> routes, Scope scope, String causedBy,
            boolean compare) {
        Map<String, Run.StepRun> done = new java.util.HashMap<>();
        Run.Failure failure = null;
        for (List<String> wave : recipe.waves()) {
            List<StepResult> results = new ArrayList<>();
            if (wave.size() == 1) {
                Recipe.Step step = recipe.step(wave.get(0));
                results.add(runStep(step, routes.get(step.name()), scope, causedBy, compare));
            } else {
                List<CompletableFuture<StepResult>> running = wave.stream().map(recipe::step)
                        .map(step -> CompletableFuture.supplyAsync(
                                () -> runStep(step, routes.get(step.name()), scope, causedBy, compare), SIDE_BY_SIDE))
                        .toList();
                for (CompletableFuture<StepResult> r : running) {
                    try {
                        results.add(r.join());
                    } catch (java.util.concurrent.CompletionException e) {
                        throw e.getCause() instanceof RuntimeException re ? re : e;
                    }
                }
            }
            for (int i = 0; i < wave.size(); i++) {
                StepResult r = results.get(i);
                if (r.failure() != null) {
                    failure = failure == null ? r.failure() : failure;
                } else {
                    done.put(wave.get(i), r.run());
                    scope.outputs().put(wave.get(i), r.run().output());
                }
            }
            if (failure != null) {
                break;
            }
        }
        List<Run.StepRun> ran = recipe.steps().stream().map(s -> done.get(s.name())).filter(Objects::nonNull).toList();
        return new Ran(ran, failure);
    }

    /**
     * The outcome's result: the last step's output, under the schema it replied with; or, where the recipe gathers it
     * ({@link Recipe#result()}), an object of the result's schema, each field taken from where the recipe says.
     */
    private static Aspect result(Recipe recipe, List<Run.StepRun> ran, Scope scope) {
        if (recipe.result() == null) {
            Run.StepRun last = ran.get(ran.size() - 1);
            return new Aspect(last.calls().get(0).reply().envelope().primary().schema(), last.output());
        }
        return new Aspect(recipe.result().schema(), gather(recipe, scope));
    }

    private static JsonNode gather(Recipe recipe, Scope scope) {
        if (recipe.result() == null) {
            return scope.outputs().get(recipe.steps().get(recipe.steps().size() - 1).name());
        }
        ObjectNode out = Envelope.body();
        recipe.result().with().forEach((field, expression) -> {
            try {
                out.set(field, scope.eval(expression));
            } catch (IllegalArgumentException e) {
                throw new CompositionException("the result of " + recipe.address() + ": " + e.getMessage(), e);
            }
        });
        return out;
    }

    private StepResult runStep(Recipe.Step step, Router.Route route, Scope scope, String causedBy, boolean compare) {
        List<Run.Call> calls = new ArrayList<>();
        if (!step.fansOut()) {
            Run.Call call = call(step, -1, route, scope, causedBy, compare);
            calls.add(call);
            Run.Failure f = failure(call);
            return f != null ? new StepResult(null, f)
                    : new StepResult(new Run.StepRun(step, route, body(call.reply()), null, calls), null);
        }
        JsonNode list = eval(step, scope, step.each());
        if (!list.isArray()) {
            throw new CompositionException("step '" + step.name() + "': '" + step.each() + "' isn't a list");
        }
        List<JsonNode> items = new ArrayList<>();
        list.forEach(items::add);
        ArrayNode output = JsonNodeFactory.instance.arrayNode();
        for (int i = 0; i < items.size(); i++) {
            Scope s = scope.withItem(items.get(i));
            if (passesThrough(step, s)) {
                output.add(items.get(i));
                continue;
            }
            Run.Call call = call(step, i, route, s, causedBy, compare);
            calls.add(call);
            Run.Failure f = failure(call);
            if (f != null) {
                return new StepResult(null, f);
            }
            output.add(body(call.reply()));
        }
        return new StepResult(new Run.StepRun(step, route, output, List.copyOf(items), List.copyOf(calls)), null);
    }

    private static boolean passesThrough(Recipe.Step step, Scope s) {
        Recipe.PassThrough p = step.passThrough();
        return p != null && eval(step, s, p.when()).equals(eval(step, s, p.equals()));
    }

    private Run.Call call(Recipe.Step step, int item, Router.Route route, Scope scope, String causedBy,
            boolean compare) {
        ObjectNode primary = Envelope.body();
        step.with().forEach((field, expression) -> primary.set(field, eval(step, scope, expression)));
        Envelope request = Envelope.request(new Aspect(step.schema(), primary), causedBy);
        Router.Leg served = route.served();
        Reply reply;
        try {
            reply = served.invoker().invoke(served.resolved(), request);
        } catch (RuntimeException e) {
            throw new CompositionException("step '" + step.name() + "' can't reach " + served.resolved() + ": "
                    + e.getMessage(), e);
        }
        CompletableFuture<Run.Compared> compared = compare && route.compared() != null
                ? CompletableFuture.supplyAsync(() -> compare(route.compared(), request), background)
                : null;
        return new Run.Call(step, item, request, reply, answered(served, reply), compared);
    }

    private static Run.Compared compare(Router.Leg leg, Envelope request) {
        try {
            Reply r = leg.invoker().invoke(leg.resolved(), request);
            return new Run.Compared(r, answered(leg, r), r.envelope().errorReason().orElse(null));
        } catch (RuntimeException e) {
            // Nothing answered, so the topology names who the handshake found there.
            return new Run.Compared(null, leg.expected(), e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** Who answered: what the reply says, where the service speaks the envelope; otherwise who was expected. */
    private static InstanceRef answered(Router.Leg leg, Reply reply) {
        return InstanceRef.from(reply.envelope()).orElse(leg.expected());
    }

    private static Run.Failure failure(Run.Call call) {
        return call.reply().envelope().errorReason()
                .map(reason -> new Run.Failure(call.step().name(), call.item(), reason)).orElse(null);
    }

    private static JsonNode body(Reply reply) {
        return reply.envelope().primary().body();
    }

    private static JsonNode eval(Recipe.Step step, Scope scope, String expression) {
        try {
            return scope.eval(expression);
        } catch (IllegalArgumentException e) {
            throw new CompositionException("step '" + step.name() + "': " + e.getMessage(), e);
        }
    }

    /** Every comparison is in: work out the shadow result, then record the topology and the calls. */
    private Run.Completed complete(Run run, Map<String, Router.Route> routes) {
        Map<String, JsonNode> shadow = new LinkedHashMap<>();
        Scope scope = new Scope(run.request().primary().body(), shadow, null);
        List<Run.Call> shadowCalls = new ArrayList<>();
        boolean active = false;
        String error = null;
        for (Run.StepRun s : run.steps()) {
            JsonNode out;
            if (s.route().compared() != null) {
                active = true;
                ShadowOutput so = shadowOutput(s);
                if (so.error() != null) {
                    error = so.error();
                    break;
                }
                out = so.output();
            } else if (active) {
                StepResult r;
                try {
                    r = runStep(s.step(), s.route(), scope, run.request().id(), false);
                } catch (CompositionException e) {
                    error = e.getMessage();
                    break;
                }
                if (r.failure() != null) {
                    error = "step '" + r.failure().step() + "': " + r.failure().reason();
                    break;
                }
                shadowCalls.addAll(r.run().calls());
                out = r.run().output();
            } else {
                out = s.output();
            }
            shadow.put(s.step().name(), out);
        }
        JsonNode result = null;
        if (active && error == null) {
            try {
                result = gather(run.recipe(), scope);
            } catch (CompositionException e) {
                error = e.getMessage();
            }
        }
        Address topology = record(run, shadowCalls);
        return new Run.Completed(topology, result, active ? error : null, List.copyOf(shadowCalls), departures(run));
    }

    /**
     * For each step with a {@code planned} version (a recipe made from a plan) that made calls: whether it was served by
     * that version. The routing may serve another within what the step asks for, since every version there keeps the
     * contract, so this is evidence, not a failure. The compared leg is meant to differ, so it doesn't count; a step
     * whose items all passed through used nothing, so it doesn't either.
     */
    static List<Run.Departure> departures(Run run) {
        List<Run.Departure> out = new ArrayList<>();
        for (Run.StepRun s : run.steps()) {
            Address planned = s.step().planned();
            Router.Leg served = s.route().served();
            if (planned != null && !s.calls().isEmpty() && !served.resolved().equals(planned)) {
                out.add(new Run.Departure(s.step().name(), planned, served.resolved(), served.role()));
            }
        }
        return out;
    }

    private record ShadowOutput(JsonNode output, String error) {}

    private static ShadowOutput shadowOutput(Run.StepRun s) {
        if (!s.step().fansOut()) {
            Run.Compared c = s.calls().get(0).compared().join();
            return c.ok() ? new ShadowOutput(body(c.reply()), null) : new ShadowOutput(null, "step '" + s.step().name() + "': " + c.error());
        }
        ArrayNode out = JsonNodeFactory.instance.arrayNode();
        for (int i = 0; i < s.items().size(); i++) {
            var call = s.callFor(i);
            if (call.isEmpty()) {
                out.add(s.items().get(i));
                continue;
            }
            Run.Compared c = call.get().compared().join();
            if (!c.ok()) {
                return new ShadowOutput(null, "step '" + s.step().name() + "', item " + i + ": " + c.error());
            }
            out.add(body(c.reply()));
        }
        return new ShadowOutput(out, null);
    }

    /** One topology for the whole plan, and one record for the outcome request and for every call. */
    private Address record(Run run, List<Run.Call> shadowCalls) {
        if (topologies == null) {
            return null;
        }
        List<Topology.Role> roles = new ArrayList<>();
        for (Run.StepRun s : run.steps()) {
            List<Run.Call> calls = new ArrayList<>(s.calls());
            shadowCalls.stream().filter(c -> c.step().name().equals(s.step().name())).forEach(calls::add);
            if (calls.isEmpty()) {
                continue; // every item passed through: this step used nothing
            }
            Set<InstanceRef> served = new LinkedHashSet<>();
            calls.forEach(c -> served.add(c.answered()));
            served.forEach(i -> roles.add(role(s.step(), s.route().served(), i)));
            if (s.route().compared() != null) {
                Set<InstanceRef> compared = new LinkedHashSet<>();
                s.calls().forEach(c -> compared.add(c.compared().join().answered()));
                compared.forEach(i -> roles.add(role(s.step(), s.route().compared(), i)));
            }
        }
        if (roles.isEmpty()) {
            return null;
        }
        Topology topology = new Topology(run.recipe().name(), caller, roles);
        var now = clock.instant();
        Address plan = run.recipe().plan();
        Address address = topologies.record(topology, run.request().id(), run.request().causedBy(), run.generation(), now,
                plan);
        List<Run.Call> all = new ArrayList<>();
        run.steps().forEach(s -> all.addAll(s.calls()));
        all.addAll(shadowCalls);
        for (Run.Call c : all) {
            topologies.record(topology, c.request().id(), c.request().causedBy(), run.generation(), now, plan);
        }
        return address;
    }

    private static Topology.Role role(Recipe.Step step, Router.Leg leg, InstanceRef answered) {
        return new Topology.Role(step.name(), leg.role(), step.capability(), leg.resolved(), leg.binding(),
                leg.handle(), answered, leg.undeclared());
    }
}

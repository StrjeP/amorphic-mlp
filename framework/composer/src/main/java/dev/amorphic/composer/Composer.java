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
import dev.amorphic.envelope.Quality;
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
 * Turns an outcome request into a run and carries it out (spec 04).
 *
 * <ol>
 *   <li>Finds the outcome's recipe, by best match among the recipes it is given (spec 01).</li>
 *   <li>Chooses every step's route once, from one snapshot of the routing (section 5).</li>
 *   <li>Runs the steps wave by wave ({@link Recipe#waves()}): steps that don't take from each other run at the same
 *       time. One {@code invoke} per call, each caused by the outcome request (section 6). A compared leg is called
 *       in the background with the same request.</li>
 *   <li>Once every comparison is in, finishes the run on the compared answers to give the shadow result (section
 *       8), and records the run's topology and every call (section 7).</li>
 * </ol>
 *
 * The composer computes nothing itself: every step is an addressed call, or needs the result of another recipe, which it
 * runs in the same way, as a run of its own (spec 10, section 5).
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
     * @param topologies where each run's topology and calls are recorded, or null to record none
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
     * @throws CompositionException if no run can be made, or a step can't reach what it is routed to
     */
    public Run run(Address outcome, Envelope request) {
        return run(outcome, request, null);
    }

    /** As {@link #run(Address, Envelope)}, for {@code caller}: the recipe is one that caller may have. */
    public Run run(Address outcome, Envelope request, String caller) {
        Recipe recipe = recipe(outcome, caller);
        Router.Routing routing = router.begin();
        Ready ready = ready(recipe, routing, caller, true, List.of());
        // A newer recipe being proved runs beside this one, once this one has answered (spec 04, section 10). It is
        // asked even if this one stopped: where one stops, the other may not.
        return carryOut(ready, request, List.of(), () -> {
            Recipe other = shadowRecipe(outcome, caller, recipe);
            return other == null ? CompletableFuture.completedFuture(null)
                    : CompletableFuture.supplyAsync(() -> runBeside(other, routing, caller, request), background);
        });
    }

    /**
     * A recipe made ready to run: each step's route, chosen once. For a step that needs another recipe's result,
     * {@code needed} is that recipe, made ready too, and {@code trial} a newer one to compare it with, if there is one.
     *
     * @param asker who asked, which decides the recipes they may have
     * @param path  this recipe and those that need it, from the one asked for
     */
    private record Ready(Recipe recipe, Router.Routing routing, Map<String, Router.Route> routes,
            Map<String, Ready> needed, Map<String, Recipe> trial, String asker, List<Address> path) {

        /** The same, comparing nothing. */
        Ready servedOnly() {
            Map<String, Router.Route> served = new LinkedHashMap<>();
            routes.forEach((name, route) -> served.put(name, Router.Route.of(route.served())));
            Map<String, Ready> below = new LinkedHashMap<>();
            needed.forEach((name, r) -> below.put(name, r.servedOnly()));
            return new Ready(recipe, routing, served, below, Map.of(), asker, path);
        }
    }

    /**
     * Makes {@code recipe} ready, and every recipe it needs, however far down, all on one snapshot of the routing. So a
     * recipe that can't be found, or that needs itself, stops the run before any step has started.
     */
    private Ready ready(Recipe recipe, Router.Routing routing, String asker, boolean compare, List<Address> above) {
        List<Address> path = new ArrayList<>(above);
        path.add(recipe.address());
        if (above.contains(recipe.address())) {
            throw new CompositionException("a recipe can't need itself: "
                    + Recipe.inWords(path.subList(path.indexOf(recipe.address()), path.size())));
        }
        Map<String, Router.Route> routes = new LinkedHashMap<>();
        Map<String, Ready> needed = new LinkedHashMap<>();
        Map<String, Recipe> trial = new LinkedHashMap<>();
        for (Recipe.Step step : recipe.steps()) {
            if (!step.needsRecipe()) {
                Router.Route route = checked(step, routing.route(step));
                routes.put(step.name(), compare ? route : Router.Route.of(route.served()));
                continue;
            }
            Recipe chosen;
            try {
                chosen = recipe(step.capability(), asker);
            } catch (CompositionException e) {
                throw new CompositionException("step '" + step.name() + "' of " + recipe.address() + ": " + e.getMessage(), e);
            }
            needed.put(step.name(), ready(chosen, routing, asker, compare, path));
            Recipe newer = compare ? shadowRecipe(step.capability(), asker, chosen) : null;
            if (newer != null) {
                trial.put(step.name(), newer);
            }
            routes.put(step.name(), new Router.Route(leg("serve", chosen), newer == null ? null : leg("shadow", newer)));
        }
        return new Ready(recipe, routing, routes, needed, trial, asker, List.copyOf(path));
    }

    /** The leg of a step that another recipe answers: whoever runs this composer is who makes it. */
    private Router.Leg leg(String role, Recipe recipe) {
        return new Router.Leg(role, recipe.address(), Router.RECIPE, null, caller, false, null);
    }

    /**
     * Carries out a run of {@code ready} for {@code request}.
     *
     * @param given  the facts already known about what it was sent: its steps are told them, and its reply doesn't
     *               repeat them
     * @param beside starts whatever runs beside it, once it has answered
     */
    private Run carryOut(Ready ready, Envelope request, List<Quality.Fact> given,
            Supplier<CompletableFuture<Run.RecipeShadow>> beside) {
        Recipe recipe = ready.recipe();
        long generation = ready.routing().generation();
        long start = System.nanoTime();
        Map<String, JsonNode> outputs = new java.util.concurrent.ConcurrentHashMap<>();
        Scope scope = Scope.of(request.primary().body(), outputs);
        scope.facts().addAll(given);
        Ran steps = runSteps(ready, scope, request.id());
        List<Run.StepRun> ran = steps.ran();
        Quality found = new Quality(scope.facts().subList(given.size(), scope.facts().size()));
        if (steps.failure() != null) {
            Run.Failure f = steps.failure();
            // The error carries the facts the steps reported, the failing check's among them.
            Envelope error = found.on(Envelope.error(request, "step '" + f.step() + "'"
                    + (f.item() >= 0 ? ", item " + f.item() : "") + ": " + f.reason()));
            return new Run(request, recipe, generation, error, f, ran,
                    beside.get().thenApply(b -> new Run.Completed(null, null, null, List.of(), List.of(), b)), since(start));
        }
        // The reply carries every quality fact the steps reported: the result's lineage is the whole run.
        Envelope reply = found.on(Envelope.reply(request, result(recipe, ran, scope)));
        Run run = new Run(request, recipe, generation, reply, null, List.copyOf(ran), new CompletableFuture<>(),
                since(start));
        List<CompletableFuture<?>> pending = new ArrayList<>();
        ran.stream().flatMap(s -> s.calls().stream()).forEach(c -> {
            if (c.isCompared()) {
                pending.add(c.compared());
            }
            if (c.made() != null) {
                pending.add(c.made().completed());
            }
        });
        CompletableFuture<Run.RecipeShadow> other = beside.get();
        pending.add(other);
        CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
                .thenApply(v -> {
                    Run.Completed c = complete(run, ready);
                    return new Run.Completed(c.topology(), c.shadowResult(), c.shadowError(), c.shadowCalls(),
                            c.departures(), other.join());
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

    /** Nothing runs beside it. */
    private static CompletableFuture<Run.RecipeShadow> alone() {
        return CompletableFuture.completedFuture(null);
    }

    /**
     * The recipe {@code caller} may have to compare, when it isn't the one serving: a recipe still being proved, or else
     * an older one held beside it at stage shadow (a fallback). None if the recipes can't say, or say the same one.
     */
    private Recipe shadowRecipe(Address outcome, String caller, Recipe served) {
        try {
            return recipes.recipe(outcome, caller, Visibility.Use.SHADOW).chosen()
                    .filter(r -> !r.address().equals(served.address()))
                    .or(() -> recipes.heldBeside(outcome, caller, served)).orElse(null);
        } catch (RuntimeException e) {
            return null; // a shadow is never worth failing the request for
        }
    }

    /**
     * Runs {@code recipe} as a run of its own beside the served one: a request of its own, caused by the outcome
     * request, each step on its served leg with no comparisons, recorded with its own topology and plan. Its result
     * is evidence, never the answer; anything that goes wrong is its error.
     */
    private Run.RecipeShadow runBeside(Recipe recipe, Router.Routing routing, String asker, Envelope outcomeRequest) {
        Envelope request = Envelope.request(outcomeRequest.primary(), outcomeRequest.id());
        try {
            Run run = carryOut(ready(recipe, routing, asker, false, List.of()), request, List.of(), Composer::alone);
            Run.Completed completed = run.completed().join(); // it compares nothing, so there is nothing to wait for
            return run.failed()
                    ? new Run.RecipeShadow(recipe, run, null, run.reply().errorReason().orElseThrow(), completed)
                    : new Run.RecipeShadow(recipe, run, run.result(), null, completed);
        } catch (java.util.concurrent.CompletionException e) {
            return new Run.RecipeShadow(recipe, null, null, e.getCause() == null ? e.getMessage() : e.getCause().getMessage(), null);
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

    /** What one unit of a wave did: a step, or a bundle's parts run as one pass. */
    private record Done(List<Run.StepRun> runs, Run.Failure failure) {
        static Done of(String name, StepResult r) {
            return new Done(r.run() == null ? List.of() : List.of(r.run()), r.failure());
        }
    }

    /**
     * A bundle's parts as one pass: each opened with its request (less the rows the part before hands on), the
     * first reading its rows, each handing them on row by row, the last ending the pass. Each part is recorded as a
     * call on its served leg, with the reply it gave, so topologies and departures read as they do for any step;
     * its rows aren't compared step by step.
     */
    private Done runPass(Ready ready, List<String> names, Map<String, Fusible> fusible, Scope scope, String causedBy) {
        Recipe recipe = ready.recipe();
        Map<String, Router.Route> routes = ready.routes();
        List<Recipe.Step> parts = names.stream().map(recipe::step).toList();
        List<Envelope> requests = new ArrayList<>();
        List<Fusible.Part> opened = new ArrayList<>();
        long start = System.nanoTime();
        try {
            for (int k = 0; k < parts.size(); k++) {
                Recipe.Step step = parts.get(k);
                String before = k == 0 ? null : parts.get(k - 1).name();
                ObjectNode primary = Envelope.body();
                step.with().forEach((field, expression) -> {
                    if (!expression.split("\\.")[0].equals(before)) {
                        primary.set(field, eval(step, scope, expression));
                    }
                });
                requests.add(Envelope.request(new Aspect(step.schema(), primary), causedBy));
                opened.add(fusible.get(step.name()).open(primary));
            }
            java.util.stream.Stream<?> rows = opened.get(0).read();
            for (int k = 0; k < opened.size() - 1; k++) {
                rows = opened.get(k).through(rows);
            }
            opened.get(opened.size() - 1).end(rows);
        } catch (CompositionException e) {
            throw e;
        } catch (RuntimeException e) {
            for (int k = 0; k < opened.size(); k++) {
                Router.Leg served = routes.get(parts.get(k).name()).served();
                report(scope, parts.get(k), served.expected(), opened.get(k).quality());
            }
            return new Done(List.of(), new Run.Failure(String.join(" + ", names), -1,
                    e.getMessage() == null ? e.toString() : e.getMessage()));
        }
        dev.amorphic.access.Timing timing = dev.amorphic.access.Timing.of(start);
        List<Run.StepRun> runs = new ArrayList<>();
        for (int k = 0; k < parts.size(); k++) {
            Recipe.Step step = parts.get(k);
            Router.Leg served = routes.get(step.name()).served();
            Aspect primary = opened.get(k).reply();
            Quality reported = opened.get(k).quality();
            Reply reply = new Reply(reported.on(Envelope.reply(requests.get(k), primary)), timing);
            report(scope, step, answered(served, reply), reported);
            Run.Call call = new Run.Call(step, -1, requests.get(k), reply, answered(served, reply), null);
            runs.add(new Run.StepRun(step, Router.Route.of(served), body(reply), null, List.of(call)));
        }
        return new Done(List.copyOf(runs), null);
    }

    /** Runs a wave's steps side by side: each on a thread of its own, since a step mostly waits on its call. */
    private static final Executor SIDE_BY_SIDE = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();

    /**
     * Runs the recipe's steps wave by wave, the steps of a wave at the same time, each step's output put in the scope
     * once its wave is done. Stops after the wave where a step fails, naming the first failure in step order.
     */
    private Ran runSteps(Ready ready, Scope scope, String causedBy) {
        Recipe recipe = ready.recipe();
        // A bundle whose every part can share a pass runs as one, when its last part's wave comes: by then everything
        // any part takes from outside the bundle is done. Otherwise its parts run one by one, as usual.
        Map<String, List<String>> passes = new java.util.HashMap<>();
        Map<String, Fusible> fusible = new java.util.HashMap<>();
        Set<String> inside = new java.util.HashSet<>();
        recipe.bundles().forEach((bundle, parts) -> {
            Map<String, Fusible> found = new java.util.HashMap<>();
            parts.forEach(p -> ready.routing().fusible(ready.routes().get(p).served()).ifPresent(f -> found.put(p, f)));
            if (found.size() == parts.size()) {
                fusible.putAll(found);
                passes.put(parts.get(parts.size() - 1), parts);
                inside.addAll(parts.subList(0, parts.size() - 1));
            }
        });
        Map<String, Run.StepRun> done = new java.util.HashMap<>();
        Run.Failure failure = null;
        for (List<String> wave : recipe.waves()) {
            List<String> units = wave.stream().filter(n -> !inside.contains(n)).toList();
            java.util.function.Function<String, Done> unit = name -> passes.containsKey(name)
                    ? runPass(ready, passes.get(name), fusible, scope, causedBy)
                    : Done.of(name, runStep(ready, recipe.step(name), scope, causedBy));
            List<Done> results = new ArrayList<>();
            if (units.size() == 1) {
                results.add(unit.apply(units.get(0)));
            } else {
                List<CompletableFuture<Done>> running = units.stream()
                        .map(name -> CompletableFuture.supplyAsync(() -> unit.apply(name), SIDE_BY_SIDE)).toList();
                for (CompletableFuture<Done> r : running) {
                    try {
                        results.add(r.join());
                    } catch (java.util.concurrent.CompletionException e) {
                        throw e.getCause() instanceof RuntimeException re ? re : e;
                    }
                }
            }
            for (Done r : results) {
                if (r.failure() != null) {
                    failure = failure == null ? r.failure() : failure;
                } else {
                    for (Run.StepRun s : r.runs()) {
                        done.put(s.step().name(), s);
                        scope.outputs().put(s.step().name(), s.output());
                    }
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
        String whole = recipe.result().with().get(Recipe.Result.WHOLE);
        if (whole != null) {
            return taken(recipe, whole, scope);
        }
        ObjectNode out = Envelope.body();
        recipe.result().with().forEach((field, expression) -> out.set(field, taken(recipe, expression, scope)));
        return out;
    }

    private static JsonNode taken(Recipe recipe, String expression, Scope scope) {
        try {
            return scope.eval(expression);
        } catch (IllegalArgumentException e) {
            throw new CompositionException("the result of " + recipe.address() + ": " + e.getMessage(), e);
        }
    }

    private StepResult runStep(Ready ready, Recipe.Step step, Scope scope, String causedBy) {
        Router.Route route = ready.routes().get(step.name());
        List<Run.Call> calls = new ArrayList<>();
        if (!step.fansOut()) {
            Run.Call call = call(ready, step, -1, scope, causedBy);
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
            Run.Call call = call(ready, step, i, s, causedBy);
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

    private Run.Call call(Ready ready, Recipe.Step step, int item, Scope scope, String causedBy) {
        ObjectNode primary = Envelope.body();
        step.with().forEach((field, expression) -> primary.set(field, eval(step, scope, expression)));
        // The step is sent the facts measured so far on the data it is sent.
        Envelope request = new Quality(scope.facts()).about(references(primary))
                .on(Envelope.request(new Aspect(step.schema(), primary), causedBy));
        if (step.needsRecipe()) {
            return make(ready, step, item, request, scope);
        }
        Router.Route route = ready.routes().get(step.name());
        Router.Leg served = route.served();
        Reply reply;
        try {
            reply = served.invoker().invoke(served.resolved(), request);
        } catch (RuntimeException e) {
            throw new CompositionException("step '" + step.name() + "' can't reach " + served.resolved() + ": "
                    + e.getMessage(), e);
        }
        report(scope, step, answered(served, reply), Quality.from(reply.envelope()).orElse(Quality.NONE));
        CompletableFuture<Run.Compared> compared = route.compared() != null
                ? CompletableFuture.supplyAsync(() -> compare(route.compared(), request), background)
                : null;
        return new Run.Call(step, item, request, reply, answered(served, reply), compared);
    }

    /**
     * The call of a step that needs another recipe's result: a run of that recipe, with a topology of its own, caused by
     * this one. What is compared inside it is carried up, so this run's shadow result says what it would have been with
     * the ingredient on trial. A newer recipe for the ingredient is compared in the same way, and is preferred: one
     * shadow result can't show two changes.
     */
    private Run.Call make(Ready ready, Recipe.Step step, int item, Envelope request, Scope scope) {
        long start = System.nanoTime();
        List<Quality.Fact> given = Quality.from(request).orElse(Quality.NONE).facts();
        Run made;
        try {
            made = carryOut(ready.needed().get(step.name()), request, given, Composer::alone);
        } catch (CompositionException e) {
            throw new CompositionException("step '" + step.name() + "': " + e.getMessage(), e);
        }
        Reply reply = new Reply(made.reply(), dev.amorphic.access.Timing.of(start));
        // Each fact keeps who measured it; its step is named from here: sauce/boil.
        made.quality().facts().forEach(f -> scope.facts().add(f.by(step.name() + "/" + f.step(), f.instance())));
        Recipe newer = ready.trial().get(step.name());
        CompletableFuture<Run.Compared> compared = null;
        if (newer != null) {
            compared = CompletableFuture.supplyAsync(() -> makeBeside(ready, newer, request, given), background);
        } else if (made.steps().stream().flatMap(s -> s.calls().stream()).anyMatch(Run.Call::isCompared)) {
            compared = made.completed().thenApply(c -> c.shadowError() != null
                    ? new Run.Compared(null, caller, c.shadowError())
                    : new Run.Compared(new Reply(Envelope.reply(request, new Aspect(made.reply().primary().schema(),
                            c.shadowResult())), reply.timing()), caller, null));
        }
        return new Run.Call(step, item, request, reply, caller, compared, made);
    }

    /** What the newer recipe {@code trial} makes of the same request, as a run of its own that is never the answer. */
    private Run.Compared makeBeside(Ready ready, Recipe trial, Envelope request, List<Quality.Fact> given) {
        long start = System.nanoTime();
        try {
            Envelope own = new Quality(given).on(Envelope.request(request.primary(), request.id()));
            Run made = carryOut(ready(trial, ready.routing(), ready.asker(), false, ready.path()), own, given, Composer::alone);
            return new Run.Compared(new Reply(made.reply(), dev.amorphic.access.Timing.of(start)), caller,
                    made.reply().errorReason().orElse(null));
        } catch (RuntimeException e) {
            return new Run.Compared(null, caller, e.getMessage());
        }
    }

    /** Adds what a step reported to the run's facts, each stamped with the step and the instance that answered. */
    private static void report(Scope scope, Recipe.Step step, InstanceRef answered, Quality reported) {
        reported.facts().forEach(f -> scope.facts().add(f.by(step.name(), answered == null ? null : answered.identity())));
    }

    /** The text values of a request's primary aspect: the references to the data it is sent. */
    private static Set<String> references(ObjectNode primary) {
        Set<String> refs = new java.util.HashSet<>();
        primary.properties().forEach(e -> {
            if (e.getValue().isTextual()) {
                refs.add(e.getValue().asText());
            }
        });
        return refs;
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
    private Run.Completed complete(Run run, Ready ready) {
        Map<String, JsonNode> shadow = new LinkedHashMap<>();
        Scope scope = Scope.of(run.request().primary().body(), shadow);
        List<Run.Call> shadowCalls = new ArrayList<>();
        Ready served = ready.servedOnly();
        boolean active = false;
        String error = null;
        for (Run.StepRun s : run.steps()) {
            JsonNode out;
            if (s.route().compared() != null || s.calls().stream().anyMatch(Run.Call::isCompared)) {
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
                    r = runStep(served, s.step(), scope, run.request().id());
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
            if (!call.get().isCompared()) {
                out.add(body(call.get().reply())); // nothing in the recipe that made it was compared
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

    /** One topology for the whole run, and one record for the outcome request and for every call. */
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
            if (c.made() != null && c.made().completed().join().topology() != null) {
                continue; // the run that made it has a topology of its own, and its record names this one as its cause
            }
            topologies.record(topology, c.request().id(), c.request().causedBy(), run.generation(), now, plan);
        }
        return address;
    }

    private static Topology.Role role(Recipe.Step step, Router.Leg leg, InstanceRef answered) {
        return new Topology.Role(step.name(), leg.role(), step.capability(), leg.resolved(), leg.binding(),
                leg.handle(), answered, leg.undeclared());
    }
}

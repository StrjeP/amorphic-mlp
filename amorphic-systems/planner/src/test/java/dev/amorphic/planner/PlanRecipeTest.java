package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Invoker;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.composer.Run;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A plan becomes a recipe, and the composer runs it. Neutral examples only (a kitchen). */
class PlanRecipeTest {

    static final Address OUTCOME = Address.parse("pkg:outcome/bread@0.1");
    static final Address INGREDIENTS = Address.parse("pkg:schema/ingredients@1.0");

    static Recipe recipeFor(String testCase) {
        Problem problem = ProblemYaml.load(testCase).problem();
        Plan plan = ((PlanResult.Found) Planner.plan(problem)).plan();
        return PlanRecipe.of(OUTCOME, INGREDIENTS, "Bread from what is in the cupboard.", problem, plan);
    }

    @Test
    void eachStepTakesEachFieldFromWhereItWasLastEnsured() {
        Recipe recipe = recipeFor("bread.yaml");

        assertThat(recipe.address()).isEqualTo(OUTCOME);
        assertThat(recipe.plan().toString()).startsWith("pkg:plan/bread?hash=");
        assertThat(recipe.input()).isEqualTo(INGREDIENTS);
        assertThat(recipe.steps()).extracting(Recipe.Step::name).containsExactly("mix", "prove", "bake");
        assertThat(recipe.step("mix").capability()).hasToString("pkg:amorphic/mix@1.*");
        assertThat(recipe.step("mix").planned()).hasToString("pkg:amorphic/mix@1.0");
        assertThat(recipe.step("mix").schema()).hasToString("pkg:schema/mix-request@1.0");
        assertThat(recipe.step("mix").with())
                .isEqualTo(Map.of("flour", "input.flour", "water", "input.water", "yeast", "input.yeast"));
        assertThat(recipe.step("prove").with()).isEqualTo(Map.of("dough", "mix.dough"));
        // Proved dough comes from prove, not the plain dough mix gave.
        assertThat(recipe.step("bake").with()).isEqualTo(Map.of("dough", "prove.dough"));
    }

    @Test
    void wantsFromSeveralStepsAreGatheredAndIndependentStepsShareAWave() {
        Recipe recipe = recipeFor("breakfast.yaml");

        assertThat(recipe.result()).isNotNull();
        assertThat(recipe.result().schema()).hasToString("pkg:schema/" + OUTCOME.name() + "-result@1.0");
        assertThat(recipe.result().with()).isEqualTo(Map.of("bread", "bake.bread", "tea", "brew.tea"));
        assertThat(recipe.waves()).hasSize(3);
        assertThat(recipe.waves().get(0)).containsExactlyInAnyOrder("mix", "boil");
        assertThat(recipe.feeds().get("brew")).containsExactly("boil");
    }

    @Test
    void aStepWaitsForTheUpdatesAndChecksThePlanPutBeforeIt() {
        Address ask = Address.parse("pkg:schema/pan-request@1.0");
        Clause pan = Clause.parse("pkg:schema/pan@1.0");
        Clause clean = Clause.parse("pkg:schema/pan@1.0 is clean");
        Clause hot = Clause.parse("pkg:schema/pan@1.0 is hot");
        Clause egg = Clause.parse("pkg:schema/egg@1.0");
        List<Action> actions = List.of(
                Action.of("pkg:amorphic/wash@1.0", new Contract(ask, Map.of("pan", pan), Map.of("pan", clean),
                        Contract.Kind.UPDATE, Map.of())),
                Action.of("pkg:amorphic/heat@1.0", new Contract(ask, Map.of("pan", clean), Map.of("pan", hot),
                        Contract.Kind.UPDATE, Map.of())),
                Action.of("pkg:amorphic/fry@1.0", new Contract(ask,
                        Map.of("pan", Clause.parse("pkg:schema/pan@1.0 is clean, hot")), Map.of("egg", egg))));
        Problem problem = new Problem("egg", Map.of("pan", pan), Set.of(egg), actions,
                Set.copyOf(actions.stream().map(Action::address).toList()), "test");
        Plan plan = ((PlanResult.Found) Planner.plan(problem)).plan();

        Recipe recipe = PlanRecipe.of(OUTCOME, INGREDIENTS, "An egg.", problem, plan);

        assertThat(recipe.step("wash").with()).isEqualTo(Map.of("pan", "input.pan"));
        assertThat(recipe.step("heat").with()).isEqualTo(Map.of("pan", "wash.pan"));
        assertThat(recipe.step("fry").with()).isEqualTo(Map.of("pan", "heat.pan"));
        assertThat(recipe.waves()).containsExactly(List.of("wash"), List.of("heat"), List.of("fry"));
    }

    @Test
    void aResultFromTheLastStepIsNotGathered() {
        assertThat(recipeFor("bread.yaml").result()).isNull();
    }

    @Test
    void anEmptyPlanIsNoRecipe() {
        Clause bread = Clause.parse("pkg:schema/bread@1.0");
        Problem problem = new Problem("test", Map.of("bread", bread), Set.of(bread), List.of(), Set.of(), "test");
        Plan plan = ((PlanResult.Found) Planner.plan(problem)).plan();
        assertThatThrownBy(() -> PlanRecipe.of(OUTCOME, INGREDIENTS, "nothing to do", problem, plan))
                .hasMessageContaining("no steps");
    }

    @Test
    void aPlanThatDoesNotCheckOutIsNoRecipe() {
        Problem problem = ProblemYaml.load("bread.yaml").problem();
        Plan skipsProving = Plan.of(problem, List.of(problem.action("pkg:amorphic/mix@1.0").orElseThrow(),
                problem.action("pkg:amorphic/bake@1.0").orElseThrow()));
        assertThatThrownBy(() -> PlanRecipe.of(OUTCOME, INGREDIENTS, "too quick", problem, skipsProving))
                .hasMessageContaining("doesn't check out").hasMessageContaining("is proved");
    }

    // The composer runs the recipe: each step is an invoke, sent the fields the recipe names.

    static final InstanceRef APP = new InstanceRef("kitchen-1", Address.parse("pkg:amorphic/kitchen@1.0"), null);

    static Envelope reply(Envelope request, ObjectNode body) {
        return Envelope.reply(request, new Aspect(Address.parse("pkg:schema/reply@1.0"), body));
    }

    final Invoker mix = new LocalBinding(r -> {
        var in = r.primary().body();
        var dough = Envelope.body().put("made-of", in.path("flour").asText() + "+" + in.path("water").asText() + "+"
                + in.path("yeast").asText()).put("state", "mixed");
        return reply(r, (ObjectNode) Envelope.body().set("dough", dough));
    });

    final Invoker prove = new LocalBinding(r -> {
        var dough = ((ObjectNode) r.primary().body().path("dough").deepCopy()).put("state", "proved");
        return reply(r, (ObjectNode) Envelope.body().set("dough", dough));
    });

    final Invoker bake = new LocalBinding(r -> {
        var dough = r.primary().body().path("dough");
        if (!dough.path("state").asText().equals("proved")) {
            return Envelope.error(r, "the dough isn't proved");
        }
        return reply(r, (ObjectNode) Envelope.body().set("bread",
                Envelope.body().put("loaf", dough.path("made-of").asText())));
    });

    static Router.Leg leg(String role, Address at, Invoker invoker) {
        return new Router.Leg(role, at, "local", null, new InstanceRef(at.name() + "-" + role, at, null), false, invoker);
    }

    /** Serves each step with the version it asks for, unless {@code served} says otherwise; {@code shadows} compares. */
    Router router(Map<String, String> served, Map<String, String> shadows) {
        Map<String, Invoker> kitchen = Map.of("mix", mix, "prove", prove, "bake", bake);
        return () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                String name = step.capability().name();
                Address at = served.containsKey(name) ? Address.parse(served.get(name)) : step.planned();
                Router.Leg shadow = shadows.containsKey(name)
                        ? leg("shadow", Address.parse(shadows.get(name)), kitchen.get(name)) : null;
                return new Router.Route(leg("serve", at, kitchen.get(name)), shadow);
            }
        };
    }

    Router router() {
        return router(Map.of(), Map.of());
    }

    static final Envelope ASK = Envelope.request(new Aspect(INGREDIENTS,
            Envelope.body().put("flour", "rye").put("water", "spring").put("yeast", "wild")), "baker-1");

    static Run run(Recipe recipe, Router router) {
        return new Composer(() -> List.of(recipe), router, Runnable::run, TopologyLog.inMemory(), APP, Clock.systemUTC())
                .run(OUTCOME, ASK, PlanRecipe.PLANNER);
    }

    @Test
    void theComposerRunsTheRecipeAndTheResultIsWhatWasWanted() {
        Recipe recipe = recipeFor("bread.yaml");
        TopologyLog log = TopologyLog.inMemory();
        Composer composer = new Composer(() -> List.of(recipe), router(), Runnable::run, log, APP, Clock.systemUTC());

        Envelope ask = Envelope.request(new Aspect(INGREDIENTS,
                Envelope.body().put("flour", "rye").put("water", "spring").put("yeast", "wild")), "baker-1");
        Run run = composer.run(OUTCOME, ask, PlanRecipe.PLANNER);

        assertThat(run.failed()).as("%s", run.failure()).isFalse();
        assertThat(run.result().path("bread").path("loaf").asText()).isEqualTo("rye+spring+wild");

        // The intended shape and the shape that ran: every call names both the plan and the topology.
        Address topology = run.completed().join().topology();
        assertThat(log.calls(topology)).hasSize(4) // the outcome request, then mix, prove and bake
                .allSatisfy(c -> assertThat(c.plan()).isEqualTo(recipe.plan()));
        assertThat(log.topology(topology).orElseThrow().roles()).extracting(r -> r.resolved().toString())
                .containsExactly("pkg:amorphic/mix@1.0", "pkg:amorphic/prove@1.0", "pkg:amorphic/bake@1.0");
        assertThat(run.completed().join().followedPlan()).isTrue();
    }

    // A recipe the planner made starts private to the planner: until its visibility is widened, no one else has it.

    @Test
    void aNewRecipeIsThePlannersAlone() {
        Recipe recipe = recipeFor("bread.yaml");
        assertThat(recipe.visibility()).isEqualTo(dev.amorphic.addressing.Visibility.privateTo(PlanRecipe.PLANNER));
        Composer composer = new Composer(() -> List.of(recipe), router(), Runnable::run, TopologyLog.inMemory(), APP,
                Clock.systemUTC());

        assertThat(composer.recipe(OUTCOME, PlanRecipe.PLANNER)).isEqualTo(recipe);
        assertThatThrownBy(() -> composer.run(OUTCOME, ASK))
                .hasMessageContaining("no recipe for " + OUTCOME)
                .hasMessageContaining("private to planner, not visible to a caller who doesn't say");
        assertThatThrownBy(() -> composer.run(OUTCOME, ASK, "shop"))
                .hasMessageContaining("not visible to shop");
    }

    // The plan is what was intended, the topology what happened: where they differ, that is evidence.

    @Test
    void aStepServedByAnotherVersionThanPlannedIsADeparture() {
        Run run = run(recipeFor("bread.yaml"), router(Map.of("bake", "pkg:amorphic/bake@1.1"), Map.of()));

        assertThat(run.failed()).isFalse();
        var completed = run.completed().join();
        assertThat(completed.followedPlan()).isFalse();
        assertThat(completed.departures()).containsExactly(new Run.Departure("bake",
                Address.parse("pkg:amorphic/bake@1.0"), Address.parse("pkg:amorphic/bake@1.1"), "serve"));
    }

    @Test
    void aShadowThatDiffersIsMeantToAndIsNoDeparture() {
        Run run = run(recipeFor("bread.yaml"), router(Map.of(), Map.of("bake", "pkg:amorphic/bake@1.1")));

        var completed = run.completed().join();
        assertThat(completed.compared()).isTrue();
        assertThat(completed.followedPlan()).isTrue();
    }

    @Test
    void anotherMajorMightNotKeepTheContractSoTheRoutingMayNotUseIt() {
        assertThatThrownBy(() -> run(recipeFor("bread.yaml"), router(Map.of("bake", "pkg:amorphic/bake@2.0"), Map.of())))
                .hasMessageContaining("step 'bake' asks for pkg:amorphic/bake@1.*, but the routing gives pkg:amorphic/bake@2.0");
    }
}

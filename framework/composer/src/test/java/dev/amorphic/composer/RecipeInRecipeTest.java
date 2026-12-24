package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.envelope.Quality;
import dev.amorphic.topology.CallRecord;
import dev.amorphic.topology.Topology;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** A recipe can need another recipe's result (spec 10, section 5): lasagne needs bechamel, and bechamel has a recipe. */
class RecipeInRecipeTest {

    static final Address FOOD = Address.parse("pkg:schema/food@1.0");
    static final InstanceRef COOK = new InstanceRef("cook", Address.parse("pkg:kitchen/cook@1.0"), null);
    static final Visibility ON_TRIAL = new Visibility(Visibility.Stage.SHADOW, Set.of());

    static Recipe.Step step(String name, String needs, String from) {
        return new Recipe.Step(name, Address.parse(needs), FOOD, null, null, Map.of("food", from));
    }

    static Recipe recipe(String address, Visibility who, Recipe.Step... steps) {
        return new Recipe(Address.parse("pkg:outcome/" + address), FOOD, null, List.of(steps), null, who);
    }

    /** Milk is boiled and stirred. */
    static final Recipe SAUCE = recipe("bechamel@1.0", null, step("boil", "pkg:kitchen/boil", "input.food"),
            step("stir", "pkg:kitchen/stir", "boil.food"));
    /** A newer one, on trial, that whisks. */
    static final Recipe WHISKED = recipe("bechamel@1.1", ON_TRIAL, step("whisk", "pkg:kitchen/whisk", "input.food"));
    static final Recipe LASAGNE = recipe("lasagne@1.0", null, step("sauce", "pkg:outcome/bechamel@1.*", "input.food"),
            step("bake", "pkg:kitchen/bake", "sauce.food"));

    final List<Recipe> book = new ArrayList<>(List.of(SAUCE, LASAGNE));
    /** What each step does to its food, and what a newer version of it, on trial, would do. */
    final Map<String, String> does = new java.util.HashMap<>(Map.of("boil", "boiled", "stir", "stirred", "whisk", "whisked",
            "bake", "baked", "chop", "chopped"));
    final Map<String, String> wouldDo = new java.util.HashMap<>();
    final List<String> done = new CopyOnWriteArrayList<>();
    final List<Envelope> sent = new CopyOnWriteArrayList<>();
    final TopologyLog log = TopologyLog.inMemory();

    Router.Leg leg(String role, String step, String version, String what) {
        Address used = Address.parse("pkg:kitchen/" + step + "@" + version);
        return new Router.Leg(role, used, "local", null, new InstanceRef(step + "-" + version, used, null), false,
                new LocalBinding(r -> {
                    done.add(what);
                    sent.add(r);
                    if (what.equals("spilt")) {
                        return Envelope.error(r, "it was spilt");
                    }
                    if (what.startsWith("for ")) {
                        var laid = Envelope.body();
                        var plates = laid.putArray("food");
                        if (what.equals("for one")) {
                            plates.addObject().put("food", "milk");
                        }
                        return Envelope.reply(r, new Aspect(FOOD, laid));
                    }
                    String food = r.primary().body().path("food").asText() + ", " + what;
                    return Quality.of(Quality.Fact.of("milk", what, true, Map.of()))
                            .on(Envelope.reply(r, new Aspect(FOOD, Envelope.body().put("food", food))));
                }));
    }

    Composer composer() {
        return new Composer(() -> book, () -> new Router.Routing() {
            @Override
            public long generation() {
                return 7;
            }

            @Override
            public Router.Route route(Recipe.Step step) {
                assertThat(step.needsRecipe()).as("the routing is only asked for what runs").isFalse();
                String name = step.capability().name();
                return new Router.Route(leg("serve", name, "1.0", does.get(name)),
                        wouldDo.containsKey(name) ? leg("shadow", name, "1.1", wouldDo.get(name)) : null);
            }
        }, Runnable::run, log, COOK, Clock.systemUTC());
    }

    static final Envelope ASK = Envelope.request(new Aspect(FOOD, Envelope.body().put("food", "milk")), "table-4");

    Run make(String outcome) {
        return composer().run(Address.parse("pkg:outcome/" + outcome), ASK);
    }

    static String food(com.fasterxml.jackson.databind.JsonNode result) {
        return result == null ? null : result.path("food").asText();
    }

    List<Topology.Role> roles(Run run) {
        return log.topology(run.completed().join().topology()).orElseThrow().roles();
    }

    @Test
    void theIngredientIsMadeByItsOwnRecipe() {
        Run run = make("lasagne");

        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked");
        Run sauce = run.step("sauce").calls().getFirst().made();
        assertThat(sauce.recipe()).isEqualTo(SAUCE);
        assertThat(food(sauce.result())).isEqualTo("milk, boiled, stirred");
        assertThat(run.step("bake").calls().getFirst().made()).isNull();
        assertThat(run.calls()).as("two for the sauce, and one to bake").isEqualTo(3);
        assertThat(run.completed().join().compared()).isFalse();
    }

    @Test
    void whichVersionWasUsedIsRecordedAndTheIngredientHasARecordOfItsOwn() {
        Run run = make("lasagne");
        Run sauce = run.step("sauce").calls().getFirst().made();

        assertThat(roles(run)).extracting(Topology.Role::step, r -> r.requested().toString(), r -> r.resolved().toString(),
                Topology.Role::binding, r -> r.instance().identity()).containsExactly(
                        tuple("sauce", "pkg:outcome/bechamel@1.*", "pkg:outcome/bechamel@1.0", "recipe", "cook"),
                        tuple("bake", "pkg:kitchen/bake", "pkg:kitchen/bake@1.0", "local", "bake-1.0"));
        assertThat(roles(sauce)).extracting(Topology.Role::step).containsExactly("boil", "stir");

        List<CallRecord> lasagne = log.calls(run.completed().join().topology());
        List<CallRecord> bechamel = log.calls(sauce.completed().join().topology());
        assertThat(lasagne).extracting(CallRecord::envelope).containsExactly(run.request().id(),
                run.step("bake").calls().getFirst().request().id());
        assertThat(bechamel).extracting(CallRecord::envelope).startsWith(sauce.request().id()).hasSize(3);
        assertThat(bechamel.getFirst().causedBy()).as("from the dish to its sauce").containsExactly(run.request().id());
        assertThat(bechamel.get(1).causedBy()).as("and on to each step of the sauce").containsExactly(sauce.request().id());
    }

    @Test
    void aBetterIngredientIsUsedWithoutChangingTheDish() {
        book.add(recipe("bechamel@1.1", null, step("whisk", "pkg:kitchen/whisk", "input.food")));
        book.add(recipe("bechamel@2.0", null, step("chop", "pkg:kitchen/chop", "input.food")));

        assertThat(food(make("lasagne").result())).isEqualTo("milk, whisked, baked");
    }

    @Test
    void anIngredientOnTrialIsTriedInTheWholeDish() {
        book.add(WHISKED);
        Run run = make("lasagne");
        Run.Completed completed = run.completed().join();

        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked");
        assertThat(food(completed.shadowResult())).isEqualTo("milk, whisked, baked");
        assertThat(completed.recipeShadow()).as("the dish itself has no newer recipe").isNull();
        assertThat(done).containsExactly("boiled", "stirred", "whisked", "baked", "baked");
        assertThat(roles(run)).extracting(Topology.Role::step, Topology.Role::role, r -> r.resolved().toString())
                .contains(tuple("sauce", "shadow", "pkg:outcome/bechamel@1.1"));
        // It is a run of its own, with its own request, caused by the one it is compared with.
        Envelope tried = sent.get(2);
        CallRecord asked = log.topologies(Address.parse("pkg:topology/bechamel")).stream()
                .flatMap(t -> log.calls(t.address()).stream()).filter(c -> tried.causedBy().contains(c.envelope()))
                .findFirst().orElseThrow();
        assertThat(asked.causedBy()).containsExactly(run.step("sauce").calls().getFirst().request().id());
    }

    @Test
    void aStepOnTrialInsideTheIngredientIsTriedInTheWholeDishToo() {
        wouldDo.put("stir", "left alone");
        Run run = make("lasagne");
        Run sauce = run.step("sauce").calls().getFirst().made();

        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked");
        assertThat(food(sauce.completed().join().shadowResult())).isEqualTo("milk, boiled, left alone");
        assertThat(food(run.completed().join().shadowResult())).isEqualTo("milk, boiled, left alone, baked");
        assertThat(done.stream().filter("left alone"::equals)).as("tried once").hasSize(1);
        assertThat(roles(run)).as("no other sauce was made").extracting(Topology.Role::role).containsOnly("serve");
    }

    @Test
    void ifBothAreOnTrialTheNewerRecipeIsTheOneTriedInTheDish() {
        book.add(WHISKED);
        wouldDo.put("stir", "left alone");
        wouldDo.put("whisk", "shaken");
        Run run = make("lasagne");

        assertThat(food(run.completed().join().shadowResult())).isEqualTo("milk, whisked, baked");
        assertThat(food(run.step("sauce").calls().getFirst().made().completed().join().shadowResult()))
                .isEqualTo("milk, boiled, left alone");
        assertThat(done).as("nothing is compared with what is itself on trial").doesNotContain("shaken");
    }

    @Test
    void whatGoesWrongOnTrialNeverReachesTheTable() {
        book.add(WHISKED);
        does.put("whisk", "spilt");
        Run run = make("lasagne");
        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked");
        assertThat(run.completed().join().shadowError()).isEqualTo("step 'sauce': step 'whisk': it was spilt");

        book.set(2, recipe("bechamel@1.1", ON_TRIAL, step("cheat", "pkg:outcome/lasagne", "input.food")));
        run = make("lasagne");
        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked");
        assertThat(run.completed().join().shadowError()).contains("a recipe can't need itself");

        book.removeLast();
        wouldDo.put("stir", "spilt");
        assertThat(make("lasagne").completed().join().shadowError()).isEqualTo("step 'sauce': step 'stir': it was spilt");
    }

    @Test
    void whenAnIngredientFailsTheDishSaysWhere() {
        does.put("stir", "spilt");
        Run run = make("lasagne");

        assertThat(run.failure().step()).isEqualTo("sauce");
        assertThat(run.reply().errorReason()).hasValue("step 'sauce': step 'stir': it was spilt");
        assertThat(done).as("nothing is baked").containsExactly("boiled", "spilt");
        assertThat(run.quality().facts()).extracting(Quality.Fact::step).containsExactly("sauce/boil");
    }

    @Test
    void nothingStartsIfAnIngredientHasNoRecipe() {
        book.remove(SAUCE);
        assertThatThrownBy(() -> make("lasagne")).isInstanceOf(CompositionException.class)
                .hasMessageStartingWith("step 'sauce' of pkg:outcome/lasagne@1.0: no recipe for pkg:outcome/bechamel@1.*");

        book.add(recipe("bechamel@1.0", new Visibility(Visibility.Stage.PRIVATE, Set.of("chef")), SAUCE.steps().toArray(Recipe.Step[]::new)));
        assertThatThrownBy(() -> make("lasagne")).hasMessageContaining("no recipe for pkg:outcome/bechamel@1.*");
        assertThat(done).isEmpty();
        assertThat(food(composer().run(LASAGNE.address(), ASK, "chef").result())).isEqualTo("milk, boiled, stirred, baked");
    }

    @Test
    void aRecipeThatNeedsItselfIsNeverStarted() {
        book.set(0, recipe("bechamel@1.0", null, step("boil", "pkg:kitchen/boil", "input.food"),
                step("cheat", "pkg:outcome/lasagne", "boil.food")));

        assertThatThrownBy(() -> make("lasagne")).isInstanceOf(CompositionException.class).hasMessageContaining(
                "a recipe can't need itself: pkg:outcome/lasagne@1.0 needs pkg:outcome/bechamel@1.0, which needs pkg:outcome/lasagne@1.0");
        assertThat(done).isEmpty();
    }

    @Test
    void whatWasCheckedTravelsInAndOut() {
        book.set(1, recipe("lasagne@1.0", null, step("chop", "pkg:kitchen/chop", "input.food"),
                step("sauce", "pkg:outcome/bechamel", "input.food"), step("bake", "pkg:kitchen/bake", "sauce.food")));
        book.set(1, new Recipe(LASAGNE.address(), FOOD, null, List.of(book.get(1).steps().get(0),
                new Recipe.Step("sauce", Address.parse("pkg:outcome/bechamel"), FOOD, null, null,
                        Map.of("food", "input.food", "with", "chop.food")), book.get(1).steps().get(2))));
        Run run = make("lasagne");

        assertThat(run.quality().facts()).extracting(Quality.Fact::step, Quality.Fact::instance).containsExactly(
                tuple("chop", "chop-1.0"), tuple("sauce/boil", "boil-1.0"), tuple("sauce/stir", "stir-1.0"),
                tuple("bake", "bake-1.0"));
        assertThat(Quality.from(sent.get(1)).orElseThrow().facts()).as("boiling is told what chopping found about the milk")
                .extracting(Quality.Fact::step).containsExactly("chop");
    }

    @Test
    void oneCanBeMadeForEachThingInAList() {
        Recipe.Step each = new Recipe.Step("sauces", Address.parse("pkg:outcome/bechamel"), FOOD, "input.pans", null,
                Map.of("food", "item.food"));
        book.add(new Recipe(Address.parse("pkg:outcome/banquet@1.0"), FOOD, null, List.of(each), null, null,
                new Recipe.Result(FOOD, Map.of("pans", "sauces"))));
        wouldDo.put("stir", "left alone");
        var body = Envelope.body();
        body.putArray("pans").addObject().put("food", "milk");
        body.withArray("pans").addObject().put("food", "cream");
        Run run = composer().run(Address.parse("pkg:outcome/banquet"), Envelope.request(new Aspect(FOOD, body), "table-4"));

        assertThat(run.result().path("pans")).extracting(RecipeInRecipeTest::food)
                .containsExactly("milk, boiled, stirred", "cream, boiled, stirred");
        assertThat(run.completed().join().shadowResult().path("pans")).extracting(RecipeInRecipeTest::food)
                .containsExactly("milk, boiled, left alone", "cream, boiled, left alone");
        assertThat(run.calls()).isEqualTo(4);
    }

    @Test
    void ingredientsCanHaveIngredients() {
        book.add(recipe("dinner@1.0", null, step("main", "pkg:outcome/lasagne", "input.food"),
                step("chop", "pkg:kitchen/chop", "main.food")));
        book.add(WHISKED);
        Run run = make("dinner");

        assertThat(food(run.result())).isEqualTo("milk, boiled, stirred, baked, chopped");
        assertThat(food(run.completed().join().shadowResult())).isEqualTo("milk, whisked, baked, chopped");
        assertThat(run.quality().facts()).extracting(Quality.Fact::step).startsWith("main/sauce/boil");
    }

    @Test
    void anIngredientMadeLaterIsMadeAgainFromWhatWasOnTrial() {
        book.add(recipe("soup@1.0", null, step("chop", "pkg:kitchen/chop", "input.food"),
                step("sauce", "pkg:outcome/bechamel", "chop.food")));
        wouldDo.put("chop", "sliced");
        Run run = make("soup");

        assertThat(food(run.result())).isEqualTo("milk, chopped, boiled, stirred");
        assertThat(food(run.completed().join().shadowResult())).isEqualTo("milk, sliced, boiled, stirred");
    }

    /** Nobody sits down, so no plate is filled. On trial, somebody does. */
    @Test
    void whatIsMadeAgainComparesNothing() {
        does.put("lay", "for none");
        wouldDo.put("lay", "for one");
        wouldDo.put("stir", "left alone");
        book.add(new Recipe(Address.parse("pkg:outcome/plates@1.0"), FOOD, null, List.of(new Recipe.Step("fill",
                Address.parse("pkg:kitchen/stir"), FOOD, "input.food", null, Map.of("food", "item.food"))), null, null,
                new Recipe.Result(FOOD, Map.of("plates", "fill"))));
        book.add(recipe("supper@1.0", null, step("lay", "pkg:kitchen/lay", "input.food"),
                step("serve", "pkg:outcome/plates", "lay.food")));
        Run run = make("supper");

        assertThat(run.result().path("plates")).isEmpty();
        assertThat(run.completed().join().shadowResult().path("plates")).extracting(RecipeInRecipeTest::food)
                .containsExactly("milk, stirred");
        assertThat(done).doesNotContain("left alone");
    }

    @Test
    void aDishOnTrialMakesItsIngredientsToo() {
        book.add(recipe("lasagne@1.1", ON_TRIAL, step("sauce", "pkg:outcome/bechamel", "input.food")));
        book.add(WHISKED);
        wouldDo.put("stir", "left alone");
        Run.RecipeShadow beside = make("lasagne").completed().join().recipeShadow();

        assertThat(food(beside.result())).isEqualTo("milk, boiled, stirred");
        assertThat(beside.completed().compared()).as("one change at a time").isFalse();
        assertThat(beside.completed().topology().name()).isEqualTo("lasagne");
        assertThat(done.stream().filter("left alone"::equals)).as("only beside the sauce that was served").hasSize(1);
    }

    @Test
    void aPlanThatChoseAnotherVersionOfTheIngredientWasDepartedFrom() {
        Recipe.Step planned = new Recipe.Step("sauce", Address.parse("pkg:outcome/bechamel@1.*"), FOOD, null, null,
                Map.of("food", "input.food"), Address.parse("pkg:outcome/bechamel@1.4"));
        book.set(1, new Recipe(LASAGNE.address(), FOOD, null, List.of(planned), Address.parse("pkg:plan/lasagne?hash=1")));

        assertThat(make("lasagne").completed().join().departures()).singleElement()
                .satisfies(d -> assertThat(d.resolved()).isEqualTo(SAUCE.address()));
    }

    @Test
    void anIngredientCantShareAPass() {
        Address pass = Address.parse("pkg:bundle/pass@1.0");
        assertThatThrownBy(() -> recipe("lasagne@1.0", null,
                new Recipe.Step("sauce", Address.parse("pkg:outcome/bechamel"), FOOD, null, null, Map.of("food", "input.food"), null, pass),
                new Recipe.Step("bake", Address.parse("pkg:kitchen/bake"), FOOD, null, null, Map.of("food", "sauce.food"), null, pass)))
                .hasMessageContaining("'sauce' needs another recipe's result, so it can't share a pass");
    }
}

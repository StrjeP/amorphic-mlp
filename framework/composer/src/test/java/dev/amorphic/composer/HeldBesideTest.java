package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.envelope.Quality;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: soup. Once 2.0 serves, 1.0, the recipe that served before, is held at stage shadow and runs beside
 * it as a fallback; a withdrawn recipe is never chosen.
 */
class HeldBesideTest {

    static final Address SOUP = Address.parse("pkg:outcome/soup@1.*");
    static final Address BOWL = Address.parse("pkg:schema/bowl@1.0");

    static Recipe recipe(String version, Visibility visibility, String withdrawn) {
        return new Recipe(Address.parse("pkg:outcome/soup@" + version), BOWL, "Soup.",
                List.of(new Recipe.Step("stir", Address.parse("pkg:amorphic/stir"), BOWL, null, null,
                        Map.of("bowl", "input.bowl"))), null, visibility, null, withdrawn);
    }

    static final Recipe OLD = recipe("1.0", new Visibility(Visibility.Stage.SHADOW, java.util.Set.of()), null);
    static final Recipe NEW = recipe("1.1", Visibility.EVERYONE, null);

    @Test
    void anOlderRecipeHeldAtShadowRunsBesideTheOneServing() {
        Router router = () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                Address resolved = Address.parse("pkg:amorphic/stir@1.0");
                return Router.Route.of(new Router.Leg("serve", resolved, "local", null,
                        new InstanceRef("stir-1", resolved, null), false,
                        new LocalBinding(r -> Envelope.reply(r, new Aspect(BOWL, r.primary().body().deepCopy())))));
            }
        };
        Composer composer = new Composer(Recipes.among(() -> List.of(OLD, NEW)), router, Runnable::run,
                TopologyLog.inMemory(), new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null),
                Clock.systemUTC());

        Run run = composer.run(SOUP, Envelope.request(new Aspect(BOWL, Envelope.body().put("bowl", "b-1")), "c-1"));

        assertThat(run.recipe().address()).hasToString("pkg:outcome/soup@1.1");
        Run.RecipeShadow beside = run.completed().join().recipeShadow();
        assertThat(beside).isNotNull();
        assertThat(beside.recipe().address()).hasToString("pkg:outcome/soup@1.0");
        assertThat(beside.ok()).isTrue();
    }

    /** A recipe whose step serves the bowl inside a reply of its own, and stops when the bowl is b-0. */
    private static Composer tasting(Recipe... recipes) {
        Router router = () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                Address resolved = Address.parse(step.capability() + "@1.0");
                boolean tastes = step.name().equals("taste");
                return Router.Route.of(new Router.Leg("serve", resolved, "local", null, new InstanceRef(step.name() + "-1", resolved, null),
                        false, new LocalBinding(r -> {
                            boolean cold = r.primary().body().path("bowl").asText().equals("b-0");
                            if (!tastes) {
                                return Envelope.reply(r, new Aspect(BOWL, r.primary().body().deepCopy()));
                            }
                            return Quality.of(Quality.Fact.of("bowl", "warm", !cold, Map.of()))
                                    .on(cold ? Envelope.error(r, "it is cold") : Envelope.reply(r,
                                            new Aspect(BOWL, Envelope.body().set("tasted", r.primary().body().deepCopy()))));
                        })));
            }
        };
        return new Composer(Recipes.among(() -> List.of(recipes)), router, Runnable::run, TopologyLog.inMemory(),
                new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null), Clock.systemUTC());
    }

    private static Recipe tasted(String version, Visibility visibility) {
        return new Recipe(Address.parse("pkg:outcome/soup@" + version), BOWL, "Soup, tasted.",
                List.of(new Recipe.Step("taste", Address.parse("pkg:amorphic/taste"), BOWL, null, null, Map.of("bowl", "input.bowl"))),
                null, visibility, new Recipe.Result(BOWL, Map.of(Recipe.Result.WHOLE, "taste.tasted")));
    }

    private static Envelope ask(String bowl) {
        return Envelope.request(new Aspect(BOWL, Envelope.body().put("bowl", bowl)), "c-1");
    }

    @Test
    void aResultCanBeOneThingAsItIs() {
        Run run = tasting(tasted("1.0", null)).run(SOUP, ask("b-1"));
        assertThat(run.result()).isEqualTo(Envelope.body().put("bowl", "b-1"));
        assertThatThrownBy(() -> new Recipe.Result(BOWL, Map.of(Recipe.Result.WHOLE, "taste.tasted", "bowl", "taste.bowl")))
                .hasMessageContaining("not both");
    }

    @Test
    void whatStopsARunBesideIsKeptWithWhatItFound() {
        Run run = tasting(NEW, tasted("1.2", new Visibility(Visibility.Stage.SHADOW, java.util.Set.of()))).run(SOUP, ask("b-0"));
        assertThat(run.failed()).isFalse();
        Run.RecipeShadow beside = run.completed().join().recipeShadow();
        assertThat(beside.ok()).isFalse();
        assertThat(beside.error()).contains("it is cold");
        assertThat(beside.run().failure().step()).isEqualTo("taste");
        assertThat(beside.completed().topology()).isNull();
        assertThat(beside.completed().departures()).isEmpty();
        assertThat(beside.run().quality().failed()).singleElement().satisfies(f -> assertThat(f.condition()).isEqualTo("warm"));
    }

    @Test
    void aRunThatStopsIsStillComparedWithTheRecipeBesideIt() {
        Recipe untasted = recipe("1.2", new Visibility(Visibility.Stage.SHADOW, java.util.Set.of()), null);
        Run run = tasting(tasted("1.1", null), untasted).run(SOUP, ask("b-0"));
        assertThat(run.failed()).isTrue();
        assertThat(run.completed().join().recipeShadow().ok()).isTrue();
    }

    @Test
    void nothingIsHeldBesideWhenOnlyTheServingRecipeIsThere() {
        assertThat(Recipes.among(() -> List.of(NEW)).heldBeside(SOUP, null, NEW)).isEmpty();
    }

    @Test
    void aWithdrawnRecipeIsNeitherServedNorCompared() {
        Recipe withdrawn = recipe("1.2", new Visibility(Visibility.Stage.SHADOW, java.util.Set.of()),
                "Its soup was cold on two evenings.");
        Recipes recipes = Recipes.among(() -> List.of(NEW, withdrawn));

        assertThat(recipes.recipe(SOUP, null, Visibility.Use.SHADOW).chosen()).get()
                .extracting(r -> r.address().toString()).isEqualTo("pkg:outcome/soup@1.1");
        assertThat(recipes.heldBeside(SOUP, null, NEW)).isEmpty();
    }
}

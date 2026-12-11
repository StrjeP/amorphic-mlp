package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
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
                return Router.Route.of(new Router.Leg("champion", resolved, "local", null,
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

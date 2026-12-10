package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.access.Invoker;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: dinner is bread and a salad. Baking and tossing take only from the input, so they run at the same
 * time; the result gathers both.
 */
class GraphTest {

    static final Address DINNER = Address.parse("pkg:outcome/dinner@1.0");
    static final Address TEXT = Address.parse("pkg:schema/text@1.0");
    static final Address MEAL = Address.parse("pkg:schema/meal@1.0");
    static final InstanceRef APP = new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null);

    static Recipe.Step step(String name, Map<String, String> with) {
        return new Recipe.Step(name, Address.parse("pkg:amorphic/" + name), TEXT, null, null, with);
    }

    static final Recipe GATHERED = new Recipe(DINNER, TEXT, "Bread and a salad.", List.of(
            step("bake", Map.of("flour", "input.flour")),
            step("toss", Map.of("leaves", "input.leaves"))), null, null,
            new Recipe.Result(MEAL, Map.of("bread", "bake.text", "salad", "toss.text")));

    static final Recipe SERVED = new Recipe(DINNER, TEXT, "Bread and a salad, served.", List.of(
            step("bake", Map.of("flour", "input.flour")),
            step("toss", Map.of("leaves", "input.leaves")),
            step("serve", Map.of("bread", "bake.text", "salad", "toss.text"))));

    /** Each of baking and tossing waits for the other to start: it answers only if they run at the same time. */
    final CyclicBarrier together = new CyclicBarrier(2);

    Invoker cook(String made) {
        return new LocalBinding(r -> {
            try {
                together.await(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                return Envelope.error(r, "ran alone: " + e.getClass().getSimpleName());
            }
            return Envelope.reply(r, new Aspect(TEXT, Envelope.body().put("text", made)));
        });
    }

    final Invoker serve = new LocalBinding(r -> Envelope.reply(r, new Aspect(TEXT, Envelope.body().put("text",
            r.primary().body().path("bread").asText() + " and " + r.primary().body().path("salad").asText()))));

    Router router() {
        return () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                Address resolved = Address.parse("pkg:amorphic/" + step.name() + "@1.0");
                Invoker invoker = switch (step.name()) {
                    case "bake" -> cook("bread");
                    case "toss" -> cook("salad");
                    default -> serve;
                };
                return Router.Route.of(new Router.Leg("champion", resolved, "local", null,
                        new InstanceRef(step.name() + "-1", resolved, null), false, invoker));
            }
        };
    }

    Run run(Recipe recipe) {
        Composer composer = new Composer(() -> List.of(recipe), router(), Runnable::run, TopologyLog.inMemory(), APP,
                Clock.systemUTC());
        return composer.run(DINNER, Envelope.request(new Aspect(TEXT,
                Envelope.body().put("flour", "rye").put("leaves", "cos")), "caller-1"));
    }

    @Test
    void aRecipeIsAGraphAndStepsThatDontTakeFromEachOtherShareAWave() {
        assertThat(SERVED.feeds()).isEqualTo(Map.of("bake", Set.of(), "toss", Set.of(), "serve", Set.of("bake", "toss")));
        assertThat(SERVED.waves()).containsExactly(List.of("bake", "toss"), List.of("serve"));
        assertThat(GATHERED.waves()).containsExactly(List.of("bake", "toss"));
    }

    @Test
    void stepsOfOneWaveRunAtTheSameTime() {
        Run run = run(SERVED);

        assertThat(run.failed()).as("%s", run.failure()).isFalse();
        assertThat(run.result().path("text").asText()).isEqualTo("bread and salad");
        assertThat(run.steps()).extracting(s -> s.step().name()).containsExactly("bake", "toss", "serve");
    }

    @Test
    void aResultCanBeGatheredFromSeveralSteps() {
        Run run = run(GATHERED);

        assertThat(run.failed()).isFalse();
        assertThat(run.reply().primary().schema()).isEqualTo(MEAL);
        assertThat(run.result().path("bread").asText()).isEqualTo("bread");
        assertThat(run.result().path("salad").asText()).isEqualTo("salad");
    }

    @Test
    void aGatheredResultMayOnlyTakeFromTheInputAndTheSteps() {
        assertThatThrownBy(() -> new Recipe(DINNER, TEXT, null, List.of(step("bake", Map.of("flour", "input.flour"))),
                null, null, new Recipe.Result(MEAL, Map.of("bread", "oven.text"))))
                .hasMessageContaining("its result").hasMessageContaining("oven.text");
    }
}

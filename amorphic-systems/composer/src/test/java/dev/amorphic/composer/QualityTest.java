package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.access.Invoker;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.envelope.Quality;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: the washing up. Washing reports what it found on the plate it washed; inspecting is sent those
 * facts with the plate, and reports its own; the reply carries them all, each stamped with who measured it.
 */
class QualityTest {

    static final Address CLEAN = Address.parse("pkg:outcome/clean-plate@1.0");
    static final Address PLATE = Address.parse("pkg:schema/plate@1.0");
    static final InstanceRef APP = new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null);

    static final Recipe RECIPE = new Recipe(CLEAN, PLATE, "A clean plate.", List.of(
            new Recipe.Step("wash", Address.parse("pkg:amorphic/wash"), PLATE, null, null, Map.of("plate", "input.plate")),
            new Recipe.Step("inspect", Address.parse("pkg:amorphic/inspect"), PLATE, null, null,
                    Map.of("plate", "wash.plate"))));

    final AtomicReference<Quality> inspectWasSent = new AtomicReference<>();

    Invoker wash = new LocalBinding(r -> {
        String plate = r.primary().body().path("plate").asText();
        return Quality.of(Quality.Fact.of(plate, "washed", true, Map.of("spots_found", 3L)))
                .on(Envelope.reply(r, new Aspect(PLATE, Envelope.body().put("plate", plate))));
    });

    Invoker inspect = new LocalBinding(r -> {
        inspectWasSent.set(Quality.from(r).orElse(Quality.NONE));
        String plate = r.primary().body().path("plate").asText();
        boolean spotless = !plate.contains("greasy");
        Quality q = Quality.of(Quality.Fact.of(plate, "spotless", spotless,
                Map.of("spots_checked", 12L, "spots_left", spotless ? 0L : 2L)));
        return q.on(spotless ? Envelope.reply(r, new Aspect(PLATE, Envelope.body().put("plate", plate)))
                : Envelope.error(r, plate + " still has 2 spots"));
    });

    Run run(String plate) {
        Router router = () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                Address resolved = Address.parse("pkg:amorphic/" + step.name() + "@1.0");
                return Router.Route.of(new Router.Leg("champion", resolved, "local", null,
                        new InstanceRef(step.name() + "-1", resolved, null), false,
                        step.name().equals("wash") ? wash : inspect));
            }
        };
        Composer composer = new Composer(() -> List.of(RECIPE), router, Runnable::run, TopologyLog.inMemory(), APP,
                Clock.systemUTC());
        return composer.run(CLEAN, Envelope.request(new Aspect(PLATE, Envelope.body().put("plate", plate)), "caller-1"));
    }

    @Test
    void factsTravelWithTheDataToEachStepAndToTheReply() {
        Run run = run("plate-1");

        assertThat(run.failed()).isFalse();
        // Inspecting is sent what washing measured on the plate it is sent.
        assertThat(inspectWasSent.get().facts()).singleElement()
                .satisfies(f -> assertThat(f.condition()).isEqualTo("washed"));
        assertThat(run.quality().facts()).extracting(Quality.Fact::condition, Quality.Fact::step, Quality.Fact::instance)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("washed", "wash", "wash-1"),
                        org.assertj.core.groups.Tuple.tuple("spotless", "inspect", "inspect-1"));
        assertThat(run.quality().facts().get(1).measured()).containsEntry("spots_checked", 12L);
        assertThat(Quality.from(run.reply())).contains(run.quality());
    }

    @Test
    void aCheckThatFailsShowsOnTheRunItFailed() {
        Run run = run("greasy-plate");

        assertThat(run.failed()).isTrue();
        assertThat(run.quality().failed()).singleElement().satisfies(f -> {
            assertThat(f.dataset()).isEqualTo("greasy-plate");
            assertThat(f.condition()).isEqualTo("spotless");
            assertThat(f.step()).isEqualTo("inspect");
            assertThat(f.measured()).containsEntry("spots_left", 2L);
        });
    }
}

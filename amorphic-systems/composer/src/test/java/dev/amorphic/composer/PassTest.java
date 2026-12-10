package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import dev.amorphic.access.Invoker;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.topology.TopologyLog;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: a tray of cookies is glazed, iced and boxed. Each step goes over the tray once (a trip) when it
 * runs on its own; as a bundle, each cookie goes through all three in turn, in one trip.
 */
class PassTest {

    static final Address BOXED = Address.parse("pkg:outcome/boxed-cookies@1.0");
    static final Address TRAY = Address.parse("pkg:schema/tray@1.0");
    static final Address BUNDLE = Address.parse("pkg:bundle/glaze-to-box@1.0?hash=abc");
    static final InstanceRef APP = new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null);

    static Recipe.Step step(String name, Map<String, String> with, Address bundle) {
        return new Recipe.Step(name, Address.parse("pkg:amorphic/" + name), TRAY, null, null, with, null, bundle);
    }

    static final Recipe RECIPE = new Recipe(BOXED, TRAY, "A box of iced cookies.", List.of(
            step("glaze", Map.of("cookies", "input.tray"), BUNDLE),
            step("ice", Map.of("cookies", "glaze.cookies", "icing", "input.icing"), BUNDLE),
            step("box", Map.of("cookies", "ice.cookies"), BUNDLE)));

    final AtomicInteger trips = new AtomicInteger();
    final List<String> seen = Collections.synchronizedList(new ArrayList<>());

    /** What each step does to one cookie, and its name. */
    record Work(String name, Function<String, String> each) {}

    Work work(String step, JsonNode request) {
        return switch (step) {
            case "glaze" -> new Work(step, c -> c + "+glazed");
            case "ice" -> new Work(step, c -> {
                if (c.startsWith("burnt")) {
                    throw new IllegalStateException(c + " can't be iced");
                }
                return c + "+" + request.path("icing").asText();
            });
            default -> new Work(step, c -> c);
        };
    }

    Stream<String> tray(JsonNode cookies) {
        trips.incrementAndGet();
        return StreamSupport.stream(cookies.spliterator(), false).map(JsonNode::asText);
    }

    static JsonNode boxed(List<String> cookies) {
        return Envelope.body().put("text", cookies.size() + " cookies: " + String.join(", ", cookies));
    }

    /** Each step on its own: a trip over the tray it is sent, giving back a tray (or, for box, the box). */
    Invoker alone(String step) {
        return new LocalBinding(r -> {
            Work w = work(step, r.primary().body());
            List<String> out;
            try {
                out = tray(r.primary().body().path("cookies")).map(c -> {
                    seen.add(step + " " + c);
                    return w.each().apply(c);
                }).toList();
            } catch (IllegalStateException e) {
                return Envelope.error(r, e.getMessage());
            }
            if (step.equals("box")) {
                return Envelope.reply(r, new Aspect(TRAY, boxed(out)));
            }
            ArrayNode cookies = Envelope.body().putArray("cookies");
            out.forEach(cookies::add);
            return Envelope.reply(r, new Aspect(TRAY, (com.fasterxml.jackson.databind.node.ObjectNode) Envelope.body()
                    .set("cookies", cookies)));
        });
    }

    /** Each step inside a pass: cookie by cookie; box gathers them. */
    Fusible inPass(String step) {
        return request -> new Fusible.Part() {
            final Work w = work(step, request);
            JsonNode reply = Envelope.body().put("text", step + " done");

            @Override
            public Stream<?> read() {
                return tray(request.path("cookies"));
            }

            @Override
            public Stream<?> through(Stream<?> rows) {
                return rows.map(c -> {
                    seen.add(step + " " + c);
                    return w.each().apply((String) c);
                });
            }

            @Override
            public void end(Stream<?> rows) {
                reply = boxed(through(rows).map(String.class::cast).toList());
            }

            @Override
            public Aspect reply() {
                return new Aspect(TRAY, (com.fasterxml.jackson.databind.node.ObjectNode) reply);
            }
        };
    }

    Router router(boolean inProcess) {
        return () -> new Router.Routing() {
            public long generation() {
                return 1;
            }

            public Router.Route route(Recipe.Step step) {
                Address resolved = Address.parse("pkg:amorphic/" + step.name() + "@1.0");
                return Router.Route.of(new Router.Leg("champion", resolved, "local", null,
                        new InstanceRef(step.name() + "-1", resolved, null), false, alone(step.name())));
            }

            public Optional<Fusible> fusible(Router.Leg served) {
                return inProcess ? Optional.of(inPass(served.resolved().name())) : Optional.empty();
            }
        };
    }

    Run run(boolean inProcess, String... cookies) {
        Composer composer = new Composer(() -> List.of(RECIPE), router(inProcess), Runnable::run,
                TopologyLog.inMemory(), APP, Clock.systemUTC());
        ArrayNode tray = Envelope.body().putArray("tray");
        List.of(cookies).forEach(tray::add);
        return composer.run(BOXED, Envelope.request(new Aspect(TRAY, (com.fasterxml.jackson.databind.node.ObjectNode)
                Envelope.body().put("icing", "pink").set("tray", tray)), "caller-1"));
    }

    @Test
    void aBundlesPartsRunAsOnePassEachRowGoingThroughThemAllInTurn() {
        Run run = run(true, "c1", "c2");

        assertThat(run.failed()).as("%s", run.failure()).isFalse();
        assertThat(run.result().path("text").asText()).isEqualTo("2 cookies: c1+glazed+pink, c2+glazed+pink");
        assertThat(trips).hasValue(1);
        assertThat(seen).containsExactly("glaze c1", "ice c1+glazed", "box c1+glazed+pink", "glaze c2", "ice c2+glazed",
                "box c2+glazed+pink");
        // Each part is recorded as a call on its own leg, with what it said.
        assertThat(run.steps()).extracting(s -> s.step().name()).containsExactly("glaze", "ice", "box");
        assertThat(run.step("glaze").calls()).hasSize(1);
        assertThat(run.step("glaze").output().path("text").asText()).isEqualTo("glaze done");
        assertThat(run.completed().join().topology()).isNotNull();
    }

    @Test
    void partsThatCantShareAPassRunOneByOne() {
        Run run = run(false, "c1", "c2");

        assertThat(run.failed()).isFalse();
        assertThat(run.result().path("text").asText()).isEqualTo("2 cookies: c1+glazed+pink, c2+glazed+pink");
        assertThat(trips).hasValue(3);
        assertThat(seen).startsWith("glaze c1", "glaze c2");
    }

    @Test
    void aRowThatStopsThePassStopsTheRun() {
        Run run = run(true, "c1", "burnt-2");

        assertThat(run.failed()).isTrue();
        assertThat(run.failure().step()).isEqualTo("glaze + ice + box");
        assertThat(run.failure().reason()).isEqualTo("burnt-2+glazed can't be iced");
    }

    @Test
    void aBundlesPartsFormAChain() {
        assertThatThrownBy(() -> new Recipe(BOXED, TRAY, null, List.of(
                step("glaze", Map.of("cookies", "input.tray"), BUNDLE),
                step("ice", Map.of("cookies", "glaze.cookies"), BUNDLE),
                step("box", Map.of("cookies", "glaze.cookies"), BUNDLE))))
                .hasMessageContaining("'box' must take from 'ice'");
        assertThatThrownBy(() -> new Recipe(BOXED, TRAY, null, List.of(
                step("glaze", Map.of("cookies", "input.tray"), BUNDLE),
                step("ice", Map.of("cookies", "glaze.cookies"), BUNDLE),
                step("count", Map.of("cookies", "glaze.cookies"), null))))
                .hasMessageContaining("'glaze' is inside bundle");
    }
}

package dev.amorphic.agent.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.Policy;
import dev.amorphic.agent.data.DataSteps;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.composer.Run;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The prompts that answer tickets, from {@code instances.yaml}, each hosted by the app and reached by a local binding.
 * Beside them run the data team's two steps, which are code ({@link DataSteps}).
 * Also the composer's router: a step is served by the first instance whose address it matches. There is one routing
 * generation, since nothing moves yet.
 */
public final class SupportSteps implements Router {

    private record Declared(String identity, String realises, String prompt) {}

    private record Instances(List<Declared> instances) {}

    private record Serving(Address address, Router.Leg leg) {}

    private final List<Serving> serving;

    public SupportSteps(Instance self, Path env, Policy policy) {
        Map<String, Address> replies = Map.of(
                "classify", Address.parse("pkg:schema/ticket-category@1.0"),
                "extract", Address.parse("pkg:schema/ticket-facts@1.0"),
                "policy", Address.parse("pkg:schema/policy-clause@1.0"),
                "draft", Address.parse("pkg:schema/support-reply@1.0"));
        Set<String> seen = new HashSet<>();
        List<Serving> all = new ArrayList<>(read(env.resolve("instances.yaml")).stream().map(d -> {
            Address address = Address.parse(d.realises());
            Address reply = replies.get(address.name());
            if (reply == null) {
                throw new IllegalArgumentException("instances.yaml: " + d.identity() + " realises " + address
                        + ", which isn't a step of the support pipeline");
            }
            if (!seen.add(d.identity())) {
                throw new IllegalArgumentException("instances.yaml declares " + d.identity() + " twice");
            }
            if (!Files.exists(env.resolve(d.prompt()))) {
                throw new IllegalArgumentException("instances.yaml: " + d.identity() + " has no prompt at " + d.prompt());
            }
            UnaryOperator<ObjectNode> sent = address.name().equals("draft") ? body -> withWords(body, policy)
                    : UnaryOperator.identity();
            Prompt prompt = new Prompt(d.identity(),
                    new Recordings(env.resolve("recordings").resolve(d.identity() + ".jsonl")), reply, sent);
            InstanceRef who = InstanceRef.of(new Instance(d.identity(), address, self));
            return new Serving(address, new Router.Leg("serve", address, "local", null, who, false,
                    new LocalBinding(prompt)));
        }).toList());
        DataSteps.all().forEach((address, handler) -> all.add(new Serving(address, new Router.Leg("serve", address,
                "local", null, InstanceRef.of(Instance.part(self, address.name(), address)), false,
                new LocalBinding(handler)))));
        this.serving = List.copyOf(all);
    }

    private static List<Declared> read(Path file) {
        try {
            return new ObjectMapper(new YAMLFactory()).readValue(file.toFile(), Instances.class).instances();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the instances " + file, e);
        }
    }

    /** The draft is sent the clause's words, not its number. */
    private static ObjectNode withWords(ObjectNode body, Policy policy) {
        JsonNode clause = body.path("clause");
        body.put("clause", clause.isInt() ? policy.clause(clause.asInt()).orElse(null) : null);
        return body;
    }

    /** The addresses running here. */
    public List<Address> running() {
        return serving.stream().map(Serving::address).toList();
    }

    /** Who answers for {@code address}: the instance's identity. */
    public String instance(Address address) {
        return serving(address).leg().expected().identity();
    }

    private Serving serving(Address address) {
        return serving.stream().filter(s -> address.matches(s.address())).findFirst()
                .orElseThrow(() -> new CompositionException("nothing in the app serves " + address));
    }

    /** Whether {@code run} stopped because an answer it needed isn't recorded, rather than because something broke. */
    public static boolean notRecorded(Run run) {
        return run.failed() && run.failure().reason().startsWith(Prompt.NOT_RECORDED);
    }

    @Override
    public Routing begin() {
        return new Routing() {
            @Override
            public long generation() {
                return 1;
            }

            @Override
            public Route route(Recipe.Step step) {
                return Route.of(serving(step.capability()).leg());
            }
        };
    }
}

package dev.amorphic.agent.steps;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.access.Handler;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.Policy;
import dev.amorphic.agent.built.RefundRule;
import dev.amorphic.agent.data.DataSteps;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.composer.Run;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The prompts that answer tickets, from {@code instances.yaml}, each hosted by the app and reached by a local binding.
 * The judge is one too, though no recipe uses it: it reads replies ({@link #ask}).
 * Beside them run steps that are code: the policy step's rules ({@link PolicyRules}), the data team's ({@link DataSteps}), and the
 * check built to order ({@link RefundRule}).
 * Also the composer's router: a step is served by the first instance whose address it matches. There is one routing
 * generation, since nothing moves yet.
 */
public final class SupportSteps implements Router {

    /** A prompt declared by {@code address} (or {@code identity}, a plain name, as declared before). */
    private record Declared(String address, String identity, String realises, String prompt,
            @JsonProperty("tested-on") Integer testedOn) {

        /** {@code pkg:instance/<name>}: a prompt run on a model runs outside the app, so it has no host. */
        Address name() {
            if ((address == null) == (identity == null)) {
                throw new IllegalArgumentException("instances.yaml: each instance says its address once; got "
                        + (address == null ? "neither address nor identity" : address + " and " + identity));
            }
            Address name = Instance.name(address != null ? address : identity);
            if (name.qualifier(Instance.HOST).isPresent()) {
                throw new IllegalArgumentException("instances.yaml: " + name + " runs on a model, not inside the app,"
                        + " so it has no host");
            }
            return name;
        }
    }

    private record Instances(List<Declared> instances) {}

    private record Serving(Address address, Router.Leg leg, Integer testedOn) {}

    private static final Address FIRST_JUDGE = Address.parse("pkg:support/judge@1.0");

    private final List<Serving> serving;

    public SupportSteps(Instance self, Path env, Policy policy) {
        Map<String, Address> replies = Map.of(
                "classify", Address.parse("pkg:schema/ticket-category@1.0"),
                "extract", Address.parse("pkg:schema/ticket-facts@1.0"),
                "read", Address.parse("pkg:schema/ticket-read@1.0"),
                "policy", Address.parse("pkg:schema/policy-clause@1.0"),
                "draft", Address.parse("pkg:schema/support-reply@1.0"),
                "judge", Address.parse("pkg:schema/judge-verdict@1.0"));
        Set<String> seen = new HashSet<>();
        List<Serving> all = new ArrayList<>(read(env.resolve("instances.yaml")).stream().map(d -> {
            Address address = Address.parse(d.realises());
            Address reply = replies.get(address.name());
            Address name = d.name();
            if (reply == null) {
                throw new IllegalArgumentException("instances.yaml: " + name + " realises " + address
                        + ", which isn't a step of the support pipeline");
            }
            if (!seen.add(name.toString())) {
                throw new IllegalArgumentException("instances.yaml declares " + name + " twice");
            }
            if (!Files.exists(env.resolve(d.prompt()))) {
                throw new IllegalArgumentException("instances.yaml: " + name + " has no prompt at " + d.prompt());
            }
            UnaryOperator<ObjectNode> sent = switch (address.name()) {
                case "draft" -> body -> withWords(body, policy);
                // Judge 1.0 was left to count the days itself.
                case "judge" -> FIRST_JUDGE.matches(address) ? body -> body.without("days_since_delivery") : UnaryOperator.identity();
                default -> UnaryOperator.identity();
            };
            // A recording keeps the file name it has always had: the instance's name, without its kind.
            Prompt prompt = new Prompt(name.toString(),
                    new Recordings(env.resolve("recordings").resolve(name.name() + ".jsonl")), reply, sent);
            InstanceRef who = InstanceRef.of(new Instance(name.toString(), address, null));
            return new Serving(address, new Router.Leg("serve", address, "local", null, who, false,
                    new LocalBinding(prompt)), d.testedOn());
        }).toList());
        Map<Address, Handler> code = new LinkedHashMap<>(DataSteps.all());
        code.putAll(PolicyRules.all());
        code.putAll(RefundRule.all());
        // Two versions of one step may run here, so each part is named with its version.
        code.forEach((address, handler) -> all.add(new Serving(address, new Router.Leg("serve", address, "local", null,
                InstanceRef.of(Instance.part(self, Instance.partName(address), address)), false,
                new LocalBinding(handler)), null)));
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

    /** Who answers for {@code address}: the instance's address. */
    public String instance(Address address) {
        return serving(address).leg().expected().address().toString();
    }

    /** The full address {@code address} is served at. */
    public Address realises(Address address) {
        return serving(address).address();
    }

    /** The round of marked replies that a judge is tested on. */
    public int testedOn(Address judge) {
        Integer round = serving(judge).testedOn();
        if (round == null) {
            throw new IllegalStateException("instances.yaml doesn't say which replies " + instance(judge) + " is tested on");
        }
        return round;
    }

    /** Sends {@code request} to {@code address} directly, outside any recipe. */
    public Envelope send(Address address, Aspect request) {
        Router.Leg leg = serving(address).leg();
        return leg.invoker().invoke(leg.resolved(), Envelope.request(request)).envelope();
    }

    /** Asks {@code address} directly: its answer, or empty if it isn't recorded. */
    public Optional<JsonNode> ask(Address address, Aspect request) {
        Envelope reply = send(address, request);
        if (!reply.isError()) {
            return Optional.of(reply.primary().body());
        }
        String reason = reply.errorReason().orElse("");
        if (reason.startsWith(Prompt.NOT_RECORDED)) {
            return Optional.empty();
        }
        throw new IllegalStateException(address + ": " + reason);
    }

    private Serving serving(Address address) {
        return serving.stream().filter(s -> address.matches(s.address())).findFirst()
                .orElseThrow(() -> new CompositionException("nothing in the app serves " + address));
    }

    /** What the model took to give {@code step}'s answer, or null for code. */
    public static Recordings.Tokens tokens(Run.StepRun step) {
        return step.calls().stream().findFirst().flatMap(c -> c.reply().envelope().aspect(Prompt.TOKENS)).map(Aspect::body)
                .map(t -> new Recordings.Tokens(t.path("input").asLong(), t.path("output").asLong(), t.path("thinking").asLong()))
                .orElse(null);
    }

    /** Whether {@code run} stopped because an answer it needed isn't recorded, rather than because something broke. */
    public static boolean notRecorded(Run run) {
        return run.failed() && run.failure().reason().startsWith(Prompt.NOT_RECORDED);
    }

    /** The same of a run beside the one that serves, which only says in words what stopped it. */
    public static boolean notRecorded(Run.RecipeShadow beside) {
        return !beside.ok() && beside.error().contains("': " + Prompt.NOT_RECORDED);
    }

    /** What serves {@code step}: the version its plan chose, or for a recipe written by hand, the one it names. */
    public static Address chosen(Recipe.Step step) {
        return step.planned() != null ? step.planned() : step.capability();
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
                return Route.of(serving(chosen(step)).leg());
            }
        };
    }
}

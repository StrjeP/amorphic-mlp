package dev.amorphic.planner;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reads a test case: a problem, with its own small catalogue, plus what the planner should answer.
 * {@code available} defaults to every catalogued version that is built; {@code in-process} to none ({@code all}: every
 * available version).
 */
record ProblemYaml(String name, Problem problem, JsonNode expect) {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    static ProblemYaml load(String name) {
        try (InputStream in = ProblemYaml.class.getResourceAsStream("/problems/" + name)) {
            if (in == null) {
                throw new IllegalArgumentException("no test case " + name);
            }
            JsonNode tree = YAML.readTree(in);
            List<Action> actions = new ArrayList<>();
            for (JsonNode a : tree.path("actions")) {
                Map<String, Contract.Keep> keeps = new LinkedHashMap<>();
                a.path("keeps").properties().forEach(e -> keeps.put(e.getKey(),
                        Contract.Keep.of(texts(e.getValue().path("from")), texts(e.getValue().path("conditions")))));
                Contract contract = new Contract(Address.parse(a.path("request").asText()), named(a.path("requires")),
                        named(a.path("ensures")),
                        a.has("kind") ? Contract.Kind.of(a.path("kind").asText()) : Contract.Kind.TRANSFORM, keeps);
                Optional<String> withdrawn = a.has("withdrawn") ? Optional.of(a.path("withdrawn").asText()) : Optional.empty();
                Map<String, Long> cost = new LinkedHashMap<>();
                a.path("cost").properties().forEach(e -> cost.put(e.getKey(), e.getValue().asLong()));
                Fusion fusion = null;
                if (a.has("fusion")) {
                    Map<String, Long> fused = new LinkedHashMap<>();
                    a.path("fusion").path("cost").properties().forEach(e -> fused.put(e.getKey(), e.getValue().asLong()));
                    fusion = new Fusion(a.path("fusion").path("over").asText(),
                            Fusion.As.of(a.path("fusion").path("as").asText()), Cost.of(fused));
                }
                actions.add(new Action(Address.parse(a.path("address").asText()), contract, withdrawn,
                        a.path("planned").asBoolean(false), Cost.of(cost), fusion));
            }
            Set<Address> available = tree.has("available")
                    ? addresses(tree.path("available"))
                    : new LinkedHashSet<>(actions.stream().filter(a -> !a.isPlanned()).map(Action::address).toList());
            Problem problem = new Problem(name.replace(".yaml", ""), named(tree.path("have")), clauses(tree.path("want")), actions, available,
                    "test:" + name, texts(tree.path("weigh")), passed(tree.path("passed")),
                    tree.path("in-process").asText().equals("all") ? available : addresses(tree.path("in-process")));
            return new ProblemYaml(name, problem, tree.path("expect"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Set<Clause> clauses(JsonNode list) {
        Set<Clause> out = new LinkedHashSet<>();
        list.forEach(n -> out.add(Clause.parse(n.asText())));
        return out;
    }

    /** A mapping of field to clause. */
    static Map<String, Clause> named(JsonNode fields) {
        Map<String, Clause> out = new LinkedHashMap<>();
        fields.properties().forEach(e -> out.put(e.getKey(), Clause.parse(e.getValue().asText())));
        return out;
    }

    static Set<Address> addresses(JsonNode list) {
        Set<Address> out = new LinkedHashSet<>();
        list.forEach(n -> out.add(Address.parse(n.asText())));
        return out;
    }

    static List<String> texts(JsonNode list) {
        List<String> out = new ArrayList<>();
        list.forEach(n -> out.add(n.asText()));
        return out;
    }

    @Override
    public String toString() {
        return name;
    }

    private static List<Passed> passed(JsonNode node) {
        List<Passed> out = new ArrayList<>();
        node.forEach(p -> out.add(new Passed(Address.parse(p.path("check").asText()), Clause.parse(p.path("on").asText()))));
        return out;
    }
}

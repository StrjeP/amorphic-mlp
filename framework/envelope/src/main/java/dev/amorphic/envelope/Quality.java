package dev.amorphic.envelope;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Facts about data, carried with it: the body of the {@value #ASPECT} aspect. A step's reply says what it measured
 * on the data it was sent or made; the composer stamps each fact with the step and the instance that answered, and
 * carries the facts on, to each step about the data it is sent, and to the outcome's reply.
 *
 * <pre>{ "facts": [ { "dataset": "staging/cleaning/orders.csv", "condition": "deduplicated", "held": true,
 *     "measured": { "rows_checked": 2054, "rows_rejected": 60 }, "step": "dedupe", "instance": "app/dedupe" } ] }</pre>
 */
public record Quality(List<Fact> facts) {

    public static final Address SCHEMA = Address.parse("pkg:schema/quality@1.0");
    public static final String ASPECT = "quality";
    public static final Quality NONE = new Quality(List.of());

    /**
     * One fact: {@code condition} held, or didn't, on {@code dataset} (a reference to it), with what was measured to
     * find out. {@code step} and {@code instance} say who measured it; null until the composer stamps them.
     */
    public record Fact(String dataset, String condition, boolean held, Map<String, Long> measured, String step,
            String instance) {

        public Fact {
            if (dataset == null || dataset.isBlank() || condition == null || condition.isBlank()) {
                throw new EnvelopeException("a quality fact names the dataset it was measured on and its condition");
            }
            measured = measured == null ? Map.of() : java.util.Collections.unmodifiableMap(new TreeMap<>(measured));
        }

        public static Fact of(String dataset, String condition, boolean held, Map<String, Long> measured) {
            return new Fact(dataset, condition, held, measured, null, null);
        }

        /** This fact, as measured by {@code step}, answered by {@code instance}. */
        public Fact by(String step, String instance) {
            return new Fact(dataset, condition, held, measured, step, instance);
        }

        ObjectNode json() {
            ObjectNode o = JsonNodeFactory.instance.objectNode().put("dataset", dataset).put("condition", condition)
                    .put("held", held);
            if (!measured.isEmpty()) {
                ObjectNode m = o.putObject("measured");
                measured.forEach(m::put);
            }
            if (step != null) {
                o.put("step", step);
            }
            if (instance != null) {
                o.put("instance", instance);
            }
            return o;
        }

        static Fact read(JsonNode n) {
            Map<String, Long> measured = new LinkedHashMap<>();
            n.path("measured").properties().forEach(e -> measured.put(e.getKey(), e.getValue().asLong()));
            return new Fact(n.path("dataset").asText(null), n.path("condition").asText(null),
                    n.path("held").asBoolean(), measured, n.path("step").asText(null), n.path("instance").asText(null));
        }
    }

    public Quality {
        facts = facts == null ? List.of() : List.copyOf(facts);
    }

    public static Quality of(Fact... facts) {
        return new Quality(List.of(facts));
    }

    /** These facts, then {@code more}. */
    public Quality plus(Collection<Fact> more) {
        List<Fact> all = new ArrayList<>(facts);
        all.addAll(more);
        return new Quality(all);
    }

    /** The facts measured on any of {@code datasets}. */
    public Quality about(Collection<String> datasets) {
        return new Quality(facts.stream().filter(f -> datasets.contains(f.dataset())).toList());
    }

    /** The facts that didn't hold. */
    public List<Fact> failed() {
        return facts.stream().filter(f -> !f.held()).toList();
    }

    public boolean isEmpty() {
        return facts.isEmpty();
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        ArrayNode a = o.putArray("facts");
        facts.forEach(f -> a.add(f.json()));
        return o;
    }

    public static Quality read(JsonNode node) {
        if (node == null || !node.path("facts").isArray()) {
            throw new EnvelopeException("quality is a JSON object with a list of facts");
        }
        List<Fact> facts = new ArrayList<>();
        node.path("facts").forEach(f -> facts.add(Fact.read(f)));
        return new Quality(facts);
    }

    public Aspect aspect() {
        return new Aspect(SCHEMA, json());
    }

    /** The facts the envelope carries, if it says any. */
    public static Optional<Quality> from(Envelope envelope) {
        return envelope.aspect(ASPECT).map(a -> read(a.body()));
    }

    /** {@code envelope} carrying these facts, or as it is when there are none. */
    public Envelope on(Envelope envelope) {
        return isEmpty() ? envelope : envelope.with(ASPECT, aspect());
    }
}

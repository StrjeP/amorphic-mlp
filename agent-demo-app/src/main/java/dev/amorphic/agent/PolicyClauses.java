package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.agent.steps.PolicyRules;
import dev.amorphic.agent.steps.Recordings;
import dev.amorphic.envelope.Envelope;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes {@code tickets/clauses.jsonl}: the clause that {@link PolicyRules} names for each ticket, for every category and set of
 * facts recorded for it. {@code scripts/record.py} reads it, so that the draft is recorded on what the code would tell it, with no
 * second copy of the rules to keep in step. Run it with {@code ./gradlew :agent-demo-app:policyClauses}, after changing the rules
 * or recording {@code classify}, {@code extract} or {@code read}.
 */
public final class PolicyClauses {

    static final String FILE = "tickets/clauses.jsonl";

    private static final ObjectMapper JSON = new ObjectMapper();

    private PolicyClauses() {}

    public static void main(String[] args) throws IOException {
        Path env = Path.of(args[0]);
        Files.write(env.resolve(FILE), lines(env));
    }

    static List<String> lines(Path env) {
        Map<String, Set<JsonNode>> categories = answers(env, "classify-", a -> a.path("category"));
        Map<String, Set<JsonNode>> facts = answers(env, "extract-", a -> a);
        Map<String, Set<JsonNode>> read = answers(env, "read-", a -> a); // both at once, so the two belong together
        Set<String> lines = new LinkedHashSet<>();
        Stream.of("tickets/eval.yaml", "tickets/live.yaml").flatMap(f -> new Tickets(env.resolve(f)).all().stream()).forEach(t -> {
            for (JsonNode category : categories.getOrDefault(t.id(), Set.of())) {
                for (JsonNode f : facts.getOrDefault(t.id(), Set.of())) {
                    lines.add(line(t, category, f));
                }
            }
            read.getOrDefault(t.id(), Set.of()).forEach(a -> lines.add(line(t, a.path("category"), a.path("facts"))));
        });
        return new ArrayList<>(lines);
    }

    private static String line(Ticket t, JsonNode category, JsonNode facts) {
        ObjectNode asked = Envelope.body();
        asked.set("category", category);
        asked.set("facts", facts);
        asked.put("received", t.received());
        asked.set("order", t.seen().get("order"));
        OptionalInt clause = PolicyRules.clause(asked);
        ObjectNode line = Envelope.body().put("ticket", t.id()).put("input", Recordings.fingerprint(asked));
        line.put("clause", clause.isPresent() ? (Integer) clause.getAsInt() : null);
        return line.toString();
    }

    /** What the instances of a step were recorded answering, by ticket. */
    private static Map<String, Set<JsonNode>> answers(Path env, String step, Function<JsonNode, JsonNode> of) {
        try (Stream<Path> files = Files.list(env.resolve("recordings"))) {
            return files.filter(f -> f.getFileName().toString().startsWith(step)).sorted().flatMap(PolicyClauses::read)
                    .collect(Collectors.groupingBy(l -> l.path("ticket").asText(),
                            Collectors.mapping(l -> of.apply(l.path("answer")), Collectors.toCollection(LinkedHashSet::new))));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Stream<JsonNode> read(Path file) {
        try {
            List<JsonNode> out = new ArrayList<>();
            for (String line : Files.readAllLines(file)) {
                out.add(JSON.readTree(line));
            }
            return out.stream();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }
}

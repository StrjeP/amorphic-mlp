package dev.amorphic.agent.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.agent.Policy;
import dev.amorphic.agent.Ticket;
import dev.amorphic.agent.data.DataSteps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Recordings no model made, so a test can have every ticket answered. They are only ever written to a test's own folder. */
public final class MadeUp {

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private MadeUp() {}

    /**
     * Writes what each step says to every ticket.
     *
     * @param policies what each instance of the policy step names, or null for no clause
     * @param decision what the draft decides, given the ticket and the clause it was sent
     */
    public static void write(Path env, List<Ticket> tickets, String classify, String extract, String draft,
            Map<String, Function<Ticket, Integer>> policies, BiFunction<Ticket, Integer, String> decision) throws IOException {
        Policy policy = new Policy(env.resolve("policy.md"));
        Map<String, StringBuilder> files = new LinkedHashMap<>();
        for (Ticket t : tickets) {
            for (int run = 1; run <= t.runs(); run++) {
                ObjectNode seen = t.seen();
                String category = "refund";
                ObjectNode facts = F.objectNode().put("asks", "money-back");
                add(files, classify, t, run, F.objectNode().set("ticket", seen), F.objectNode().put("category", category));
                ObjectNode asked = F.objectNode();
                asked.set("ticket", seen);
                asked.put("category", category);
                add(files, extract, t, run, asked, facts);
                ObjectNode which = F.objectNode().put("category", category).put("received", t.received());
                which.set("facts", facts);
                which.set("order", seen.get("order"));
                for (var p : policies.entrySet()) {
                    Integer clause = p.getValue().apply(t);
                    add(files, p.getKey(), t, run, which, F.objectNode().put("clause", clause));
                    ObjectNode sent = F.objectNode();
                    sent.set("ticket", seen);
                    sent.set("facts", facts);
                    sent.put("clause", clause == null ? null : policy.clause(clause).orElseThrow());
                    String decided = decision.apply(t, clause);
                    add(files, draft, t, run, sent, F.objectNode().put("decision", decided).put("clause", clause)
                            .put("reply", "We decided: " + decided));
                }
            }
        }
        for (var f : files.entrySet()) {
            Files.writeString(env.resolve("recordings").resolve(f.getKey() + ".jsonl"), f.getValue());
        }
    }

    /**
     * Writes that {@code to}, sent only anonymised tickets, says of each what {@code from} was recorded saying of the ticket itself,
     * where it was. Both are instances of a step that is sent the ticket and nothing else.
     */
    public static void sameOfAnonymised(Path env, List<Ticket> tickets, String from, String to) throws IOException {
        Recordings held = new Recordings(env.resolve("recordings").resolve(from + ".jsonl"));
        Map<String, StringBuilder> files = new LinkedHashMap<>();
        for (Ticket t : tickets) {
            for (int run = 1; run <= t.runs(); run++) {
                var said = held.answer(t.id(), run, F.objectNode().set("ticket", t.seen()));
                if (said.isPresent()) {
                    ObjectNode seen = t.seen().put("message", DataSteps.sent(t.message()).message());
                    add(files, to, t, run, F.objectNode().set("ticket", seen), said.get().answer());
                }
            }
        }
        Files.writeString(env.resolve("recordings").resolve(to + ".jsonl"), files.get(to));
    }

    /** Writes that {@code to}, sent only anonymised tickets, reads each as {@code classify} and {@code extract} were recorded doing. */
    public static void readAsTwo(Path env, List<Ticket> tickets, String classify, String extract, String to) throws IOException {
        Recordings categories = new Recordings(env.resolve("recordings").resolve(classify + ".jsonl"));
        Recordings facts = new Recordings(env.resolve("recordings").resolve(extract + ".jsonl"));
        Map<String, StringBuilder> files = new LinkedHashMap<>();
        for (Ticket t : tickets) {
            for (int run = 1; run <= t.runs(); run++) {
                ObjectNode asked = F.objectNode();
                asked.set("ticket", t.seen());
                var about = categories.answer(t.id(), run, asked);
                if (about.isEmpty()) {
                    continue;
                }
                JsonNode category = about.get().answer().path("category");
                var said = facts.answer(t.id(), run, asked.deepCopy().set("category", category));
                if (said.isPresent()) {
                    ObjectNode answer = F.objectNode();
                    answer.set("category", category);
                    answer.set("facts", said.get().answer());
                    ObjectNode seen = t.seen().put("message", DataSteps.sent(t.message()).message());
                    add(files, to, t, run, F.objectNode().set("ticket", seen), answer);
                }
            }
        }
        Files.writeString(env.resolve("recordings").resolve(to + ".jsonl"), files.get(to));
    }

    private static void add(Map<String, StringBuilder> files, String instance, Ticket t, int run, JsonNode sent, JsonNode answer) {
        ObjectNode line = F.objectNode().put("ticket", t.id()).put("run", run).put("input", Recordings.fingerprint(sent));
        line.set("answer", answer);
        files.computeIfAbsent(instance, i -> new StringBuilder()).append(line).append('\n');
    }
}

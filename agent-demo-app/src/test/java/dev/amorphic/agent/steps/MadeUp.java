package dev.amorphic.agent.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.agent.Policy;
import dev.amorphic.agent.Ticket;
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

    private static void add(Map<String, StringBuilder> files, String instance, Ticket t, int run, JsonNode sent, JsonNode answer) {
        ObjectNode line = F.objectNode().put("ticket", t.id()).put("run", run).put("input", Recordings.fingerprint(sent));
        line.set("answer", answer);
        files.computeIfAbsent(instance, i -> new StringBuilder()).append(line).append('\n');
    }
}

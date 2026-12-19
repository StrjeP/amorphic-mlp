package dev.amorphic.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.agent.data.DataSteps;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Writes {@code tickets/anonymised.jsonl}: each ticket's message as the anonymiser leaves it, and whether the card check stops it.
 * {@code scripts/record.py} reads it, so that a model is recorded on what the demo would send it, with no second anonymiser to
 * keep in step. Run it with {@code ./gradlew :agent-demo-app:anonymiseTickets}; a test fails while the file is behind.
 */
public final class AnonymiseTickets {

    static final String FILE = "tickets/anonymised.jsonl";

    private AnonymiseTickets() {}

    public static void main(String[] args) throws IOException {
        Path env = Path.of(args[0]);
        Files.write(env.resolve(FILE), lines(env));
    }

    static List<String> lines(Path env) {
        return Stream.of("tickets/eval.yaml", "tickets/live.yaml").flatMap(f -> new Tickets(env.resolve(f)).all().stream())
                .map(AnonymiseTickets::line).toList();
    }

    private static String line(Ticket t) {
        DataSteps.Sent sent = DataSteps.sent(t.message());
        ObjectNode line = JsonNodeFactory.instance.objectNode().put("ticket", t.id()).put("message", sent.message()).put("stopped", sent.stopped());
        try {
            return new ObjectMapper().writeValueAsString(line);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

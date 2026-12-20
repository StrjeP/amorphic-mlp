package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Every eval run, kept as evidence: one JSON line each, appended and never changed, read back on start. */
public final class EvalRunLog {

    /** A run and when it was made. */
    public record Entry(Instant at, EvalRun run) {}

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final List<Entry> held = new ArrayList<>();

    public EvalRunLog(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        JsonNode n = JSON.readTree(line);
                        held.add(new Entry(Instant.parse(n.path("at").asText()), EvalRun.read(n)));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the eval runs back from " + file, e);
            }
        }
    }

    public synchronized void append(Instant at, EvalRun run) {
        ObjectNode line = JSON.createObjectNode().put("at", at.toString());
        line.setAll(run.json());
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("can't record the eval run in " + file, e);
        }
        held.add(new Entry(at, run));
    }

    /** Keeps {@code run}, unless it has no cases or the last one of its instance said the very same. */
    public synchronized void keep(Instant at, EvalRun run) {
        if (!run.cases().isEmpty() && latest(run.instance()).filter(e -> e.run().equals(run)).isEmpty()) {
            append(at, run);
        }
    }

    /** Every run, oldest first. */
    public synchronized List<Entry> entries() {
        return List.copyOf(held);
    }

    /** The latest run of {@code instance}. */
    public synchronized Optional<Entry> latest(String instance) {
        String name = EvalRun.who(instance);
        return held.stream().filter(e -> e.run().instance().equals(name)).reduce((a, b) -> b);
    }
}

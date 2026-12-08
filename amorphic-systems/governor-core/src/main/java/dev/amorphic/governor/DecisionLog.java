package dev.amorphic.governor;

import dev.amorphic.inventory.Json;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The record of decisions: append only, one JSON line each, in order. The app and the governor service write to the
 * same file, so whoever approves, the record is in one place.
 */
public final class DecisionLog {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = Json.MAPPER;

    private final Path file;

    public DecisionLog(Path file) {
        this.file = file;
    }

    public synchronized void record(Decision d) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, JSON.writeValueAsString(d) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot record a decision in " + file, e);
        }
    }

    /** Every decision recorded, oldest first; none if nothing has been recorded yet. */
    public List<Decision> read() {
        List<Decision> out = new ArrayList<>();
        if (!Files.exists(file)) {
            return out;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    out.add(JSON.readValue(line, Decision.class));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the decisions in " + file, e);
        }
        return out;
    }
}

package dev.amorphic.records;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * A record kept as JSON lines: each line one record, appended, never changed, and read back when it is opened.
 *
 * <p>Opening reads every line, so a line that can't be read stops it, naming the file and the line: nothing is
 * skipped silently. Empty lines hold no record and are passed over. Times and dates are written as text
 * ({@code 2026-12-21}), not as numbers.
 *
 * <p>This is the only writer of its file while it is open: what it holds is what it has read and added.
 */
public final class JsonLines<T> {

    private static final ObjectMapper JSON = JsonMapper.builder()
            .findAndAddModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private final Path file;
    private final List<T> held = new ArrayList<>();

    /** Opens {@code file}, reading each line as a {@code type}; a file that isn't there yet holds nothing. */
    public JsonLines(Path file, Class<T> type) {
        this.file = file;
        if (!Files.exists(file)) {
            return;
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            try {
                held.add(JSON.readValue(line, type));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("cannot read line " + (i + 1) + " of " + file + " as a "
                        + type.getSimpleName() + ": " + e.getOriginalMessage(), e);
            }
        }
    }

    /** Appends one record to the end of the file, making its folder if need be. */
    public synchronized void add(T line) {
        try {
            Path folder = file.toAbsolutePath().getParent();
            if (folder != null) {
                Files.createDirectories(folder);
            }
            Files.writeString(file, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
        held.add(line);
    }

    /** Every record, oldest first. */
    public synchronized List<T> all() {
        return List.copyOf(held);
    }

    /** The file the records are kept in. */
    public Path file() {
        return file;
    }
}

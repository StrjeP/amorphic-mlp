package dev.amorphic.agent.steps;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * What one instance answered when its model was really asked: {@code recordings/<identity>.jsonl}, one answer to a line.
 * An answer is found by its ticket, its run, and a fingerprint of exactly what the model was sent, so an answer given to
 * one question is never passed off as the answer to another. {@code scripts/record.py} writes them.
 */
public final class Recordings {

    /** @param input the fingerprint of what the model was sent ({@link #fingerprint}) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Recorded(String ticket, int run, String input, JsonNode answer, Tokens tokens, long ms) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tokens(long input, long output, long thinking) {}

    private record Key(String ticket, int run, String input) {}

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Map<Key, Recorded> held = new HashMap<>();

    /** Reads {@code file}; one that isn't there holds nothing yet. */
    public Recordings(Path file) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(file);
            for (int i = 0; i < lines.size(); i++) {
                Recorded r;
                try {
                    r = JSON.readValue(lines.get(i), Recorded.class);
                } catch (JsonProcessingException e) {
                    throw new IllegalArgumentException(file + ", line " + (i + 1) + ": " + e.getOriginalMessage(), e);
                }
                held.put(new Key(r.ticket(), r.run(), r.input()), r);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the recordings " + file, e);
        }
    }

    public Optional<Recorded> answer(String ticket, int run, JsonNode sent) {
        return Optional.ofNullable(held.get(new Key(ticket, run, fingerprint(sent))));
    }

    public int size() {
        return held.size();
    }

    /** The first 12 hex digits of the SHA-256 of {@code sent} as compact JSON with its keys sorted, as record.py has it. */
    public static String fingerprint(JsonNode sent) {
        try {
            byte[] plain = JSON.writeValueAsString(sorted(sent)).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(plain)).substring(0, 12);
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonNode sorted(JsonNode node) {
        if (node.isObject()) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            TreeSet<String> names = new TreeSet<>();
            node.fieldNames().forEachRemaining(names::add);
            names.forEach(n -> out.set(n, sorted(node.get(n))));
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            node.forEach(n -> out.add(sorted(n)));
            return out;
        }
        return node;
    }
}

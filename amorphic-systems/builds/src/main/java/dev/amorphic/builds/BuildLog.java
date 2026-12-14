package dev.amorphic.builds;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every build seen, appended and never changed: one JSON line each, read back on start. A build is recorded once, by its
 * hash, and its line stays when it no longer runs.
 */
public final class BuildLog {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final Map<String, Build> held = new LinkedHashMap<>();

    /** @param file where the lines are appended, or null to keep them in memory only */
    public BuildLog(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        Build build = read(JSON.readTree(line));
                        held.put(build.hash(), build);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the builds back from " + file, e);
            }
        }
    }

    /** Records {@code build}, unless it is already held. */
    public synchronized void record(Build build) {
        if (held.containsKey(build.hash())) {
            return;
        }
        if (file != null) {
            ObjectNode line = JSON.createObjectNode().put("hash", build.hash());
            line.set("code", json(build.code()));
            var contains = line.putArray("contains");
            build.contains().forEach(part -> contains.add(json(part)));
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the build in " + file, e);
            }
        }
        held.put(build.hash(), build);
    }

    public synchronized Optional<Build> of(String hash) {
        return Optional.ofNullable(held.get(hash));
    }

    public synchronized List<Build> all() {
        return List.copyOf(held.values());
    }

    private static ObjectNode json(Part part) {
        ObjectNode node = JSON.createObjectNode()
                .put("address", part.address().toString())
                .put("supplier", part.supplier())
                .put("hash", part.hash());
        var uses = node.putArray("uses");
        part.uses().forEach(use -> uses.add(use.toString()));
        return node;
    }

    private static Build read(JsonNode line) {
        List<Part> contains = new ArrayList<>();
        line.get("contains").forEach(node -> contains.add(part(node)));
        return new Build(line.get("hash").asText(), part(line.get("code")), contains);
    }

    private static Part part(JsonNode node) {
        List<Address> uses = new ArrayList<>();
        node.get("uses").forEach(use -> uses.add(Address.parse(use.asText())));
        return new Part(Address.parse(node.get("address").asText()), node.get("supplier").asText(),
                node.get("hash").asText(), uses);
    }
}

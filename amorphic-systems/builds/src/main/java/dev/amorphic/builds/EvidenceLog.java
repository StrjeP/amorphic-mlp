package dev.amorphic.builds;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Every run against a build, appended and never changed: one JSON line each, read back on start. A day's requests count
 * once: sending the same ones again shows nothing new, so a second run of one kind on one day is not recorded. The
 * recorded cases are run again when there are more of them.
 */
public final class EvidenceLog {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final List<Run> held = new ArrayList<>();

    /** @param file where the lines are appended, or null to keep them in memory only */
    public EvidenceLog(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        held.add(read(JSON.readTree(line)));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the evidence back from " + file, e);
            }
        }
    }

    /** Records {@code run}, and says whether it counted: not if that build already has one of its kind for that day. */
    public synchronized boolean record(Run run) {
        if (held.stream().anyMatch(other -> other.build().equals(run.build()) && other.kind() == run.kind()
                && java.util.Objects.equals(other.day(), run.day())
                && (run.kind() != Run.Kind.CASES || other.compared() >= run.compared()))) {
            return false;
        }
        if (file != null) {
            ObjectNode line = JSON.createObjectNode()
                    .put("build", run.build())
                    .put("kind", run.kind().name())
                    .put("day", run.day() == null ? null : run.day().toString())
                    .put("compared", run.compared());
            var differs = line.putArray("differs");
            for (Run.Difference difference : run.differs()) {
                ObjectNode node = differs.addObject().put("wanted", difference.wanted()).put("got", difference.got());
                var request = node.putArray("request");
                difference.request().forEach(request::add);
            }
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the run in " + file, e);
            }
        }
        held.add(run);
        return true;
    }

    /** The runs against one build, oldest first. */
    public synchronized List<Run> of(String build) {
        return held.stream().filter(run -> run.build().equals(build)).toList();
    }

    private static Run read(JsonNode line) {
        List<Run.Difference> differs = new ArrayList<>();
        for (JsonNode node : line.get("differs")) {
            List<String> request = new ArrayList<>();
            node.get("request").forEach(field -> request.add(field.asText()));
            differs.add(new Run.Difference(request, node.get("wanted").asText(), node.get("got").asText()));
        }
        return new Run(line.get("build").asText(), Run.Kind.valueOf(line.get("kind").asText()),
                line.get("day").isNull() ? null : LocalDate.parse(line.get("day").asText()),
                line.get("compared").asInt(), differs);
    }
}

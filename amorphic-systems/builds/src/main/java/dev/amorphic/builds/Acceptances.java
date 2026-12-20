package dev.amorphic.builds;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Every risk accepted, appended and never changed: one JSON line each, read back on start. */
public final class Acceptances {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final int atMostDays;
    private final List<Acceptance> held = new ArrayList<>();

    /**
     * @param file       where the lines are appended, or null to keep them in memory only
     * @param atMostDays how far ahead a risk may be accepted in one go
     */
    public Acceptances(Path file, int atMostDays) {
        this.file = file;
        this.atMostDays = atMostDays;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        held.add(read(JSON.readTree(line)));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the accepted risks back from " + file, e);
            }
        }
    }

    public synchronized Acceptance accept(Acceptance acceptance) {
        LocalDate last = acceptance.on().plusDays(atMostDays);
        if (acceptance.until().isAfter(last)) {
            throw new IllegalArgumentException("A risk is accepted for " + atMostDays + " days at most, so until "
                    + last + " at the latest");
        }
        if (file != null) {
            String line = JSON.createObjectNode().put("notice", acceptance.notice())
                    .put("service", acceptance.service()).put("build", acceptance.build())
                    .put("risk", acceptance.risk()).put("by", acceptance.by()).put("on", acceptance.on().toString())
                    .put("until", acceptance.until().toString()).toString();
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the accepted risk in " + file, e);
            }
        }
        held.add(acceptance);
        return acceptance;
    }

    /** What has been accepted about one running build, oldest first; whether it still holds is for the day to say. */
    public synchronized List<Acceptance> of(String notice, String service, String build) {
        return held.stream().filter(one -> one.notice().equals(notice) && one.service().equals(service)
                && one.build().equals(build)).toList();
    }

    /** The one accepted last for this build, if it still holds on {@code today}. */
    public synchronized Optional<Acceptance> holding(String notice, String service, String build, LocalDate today) {
        List<Acceptance> all = of(notice, service, build);
        return all.isEmpty() ? Optional.empty()
                : Optional.of(all.get(all.size() - 1)).filter(one -> one.holds(today));
    }

    private static Acceptance read(JsonNode line) {
        return new Acceptance(line.get("notice").asText(), line.get("service").asText(), line.get("build").asText(),
                line.get("risk").asText(), line.get("by").asText(), LocalDate.parse(line.get("on").asText()),
                LocalDate.parse(line.get("until").asText()));
    }
}

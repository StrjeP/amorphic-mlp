package dev.amorphic.builds;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Version;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rewrites there have been, and what has become of each: written, proved, approved, used, withdrawn. An append-only
 * log of JSON lines, read back on start. A rewrite may be used only once it is proved and a person has then approved it
 * by name, and never once withdrawn. An approval is for that version alone. Using one costs no tokens, and each use is
 * recorded so the saving can be counted.
 */
public final class Rewrites {

    public enum State {
        /** Written and not yet proved. */
        WRITTEN,
        /** Its examples hold, and a second run finds nothing to do. */
        PROVED,
        /** Proved, and a named person has said it may be used. */
        APPROVED,
        /** Put out of use; the reason is kept. */
        WITHDRAWN
    }

    /** One application of a rewrite to a service, giving the build it led to. */
    public record Use(String service, String build) {
    }

    /** Who said a rewrite may be used, and on what day. */
    public record Approval(String by, LocalDate on) {
    }

    /**
     * Where a rewrite stands. {@code changed} and {@code left} count the proof's examples; zero before it.
     *
     * @param approval kept after a withdrawal; null when nobody approved it
     */
    public record Standing(Rewrite rewrite, State state, int changed, int left, Approval approval, List<Use> uses,
            String reason) {
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path file;
    private final Map<Address, Standing> held = new LinkedHashMap<>();

    /** @param file where the lines are appended, or null to keep them in memory only */
    public Rewrites(Path file) {
        this.file = file;
        if (file != null && Files.exists(file)) {
            try {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.isBlank()) {
                        apply(JSON.readTree(line));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException("can't read the rewrites back from " + file, e);
            }
        }
    }

    public synchronized Standing write(Rewrite rewrite) {
        if (held.containsKey(rewrite.address())) {
            throw new IllegalArgumentException(rewrite.address() + " has already been written");
        }
        ObjectNode line = JSON.createObjectNode().put("event", "written").put("address", rewrite.address().toString())
                .put("from", rewrite.from().toString()).put("to", rewrite.to().toString())
                .put("text", rewrite.text()).put("by", rewrite.made().by())
                .put("in", rewrite.made().tokensIn()).put("out", rewrite.made().tokensOut());
        var examples = line.putArray("examples");
        for (Rewrite.Example example : rewrite.examples()) {
            examples.addObject().put("before", example.before()).put("after", example.after());
        }
        return append(line);
    }

    public synchronized Standing prove(Address address, int changed, int left) {
        usable(address, State.WRITTEN);
        return append(JSON.createObjectNode().put("event", "proved").put("address", address.toString())
                .put("changed", changed).put("left", left));
    }

    /** A person says this version may be used. Refused unless it is proved, so nobody is asked before there is a proof. */
    public synchronized Standing approve(Address address, String by, LocalDate on) {
        if (by == null || by.isBlank()) {
            throw new IllegalArgumentException("An approval needs the name of whoever gives it");
        }
        usable(address, State.PROVED);
        return append(JSON.createObjectNode().put("event", "approved").put("address", address.toString())
                .put("by", by.strip()).put("on", on.toString()));
    }

    /** Records a use. Refused unless the rewrite is approved. */
    public synchronized Standing use(Address address, String service, String build) {
        usable(address, State.APPROVED);
        return append(JSON.createObjectNode().put("event", "used").put("address", address.toString())
                .put("service", service).put("build", build));
    }

    public synchronized Standing withdraw(Address address, String reason) {
        standing(address);
        return append(JSON.createObjectNode().put("event", "withdrawn").put("address", address.toString())
                .put("reason", reason));
    }

    public synchronized Standing standing(Address address) {
        Standing standing = held.get(address);
        if (standing == null) {
            throw new IllegalArgumentException("No rewrite " + address + " has been written");
        }
        return standing;
    }

    public synchronized List<Standing> all() {
        return List.copyOf(held.values());
    }

    /**
     * The examples this rewrite must also satisfy: those of every earlier version in the same major, except the ones
     * withdrawn. A later version promises no less, and withdrawing a version is how a wrong promise is put right.
     */
    public synchronized List<Rewrite.Example> owed(Address address) {
        Address asked = standing(address).rewrite().address();
        Version version = asked.version().orElseThrow();
        List<Rewrite.Example> owed = new ArrayList<>();
        for (Standing standing : held.values()) {
            Address other = standing.rewrite().address();
            if (standing.state() != State.WITHDRAWN && other.kind().equals(asked.kind())
                    && other.name().equals(asked.name())
                    && other.version().orElseThrow().part(0) == version.part(0)
                    && other.version().orElseThrow().compareTo(version) < 0) {
                owed.addAll(standing.rewrite().examples());
            }
        }
        return owed;
    }

    private void usable(Address address, State needed) {
        Standing standing = standing(address);
        if (standing.state() == State.WITHDRAWN) {
            throw new IllegalArgumentException(address + " is withdrawn (" + standing.reason()
                    + "), and can't be used again: write a new version");
        }
        if (standing.state() != needed) {
            throw new IllegalArgumentException(address + " is " + standing.state().name().toLowerCase() + ", and must be "
                    + needed.name().toLowerCase() + " first");
        }
    }

    private Standing append(ObjectNode line) {
        if (file != null) {
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, JSON.writeValueAsString(line) + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException("can't record the rewrite in " + file, e);
            }
        }
        return apply(line);
    }

    private Standing apply(JsonNode line) {
        Address address = Address.parse(line.get("address").asText());
        switch (line.get("event").asText()) {
            case "written" -> {
                List<Rewrite.Example> examples = new ArrayList<>();
                for (JsonNode example : line.get("examples")) {
                    examples.add(new Rewrite.Example(example.get("before").asText(),
                            example.get("after").isNull() ? null : example.get("after").asText()));
                }
                held.put(address, new Standing(new Rewrite(address, Address.parse(line.get("from").asText()),
                        Address.parse(line.get("to").asText()), line.get("text").asText(),
                        new Rewrite.Made(line.get("by").asText(), line.get("in").asInt(), line.get("out").asInt()),
                        examples), State.WRITTEN, 0, 0, null, List.of(), null));
            }
            case "proved" -> {
                Standing was = held.get(address);
                held.put(address, new Standing(was.rewrite(), State.PROVED, line.get("changed").asInt(),
                        line.get("left").asInt(), null, was.uses(), null));
            }
            case "approved" -> {
                Standing was = held.get(address);
                held.put(address, new Standing(was.rewrite(), State.APPROVED, was.changed(), was.left(),
                        new Approval(line.get("by").asText(), LocalDate.parse(line.get("on").asText())), was.uses(), null));
            }
            case "used" -> {
                Standing was = held.get(address);
                List<Use> uses = new ArrayList<>(was.uses());
                uses.add(new Use(line.get("service").asText(), line.get("build").asText()));
                held.put(address, new Standing(was.rewrite(), was.state(), was.changed(), was.left(),
                        was.approval(), uses, null));
            }
            case "withdrawn" -> {
                Standing was = held.get(address);
                held.put(address, new Standing(was.rewrite(), State.WITHDRAWN, was.changed(), was.left(),
                        was.approval(), was.uses(), line.get("reason").asText()));
            }
            default -> throw new IllegalStateException("Unknown event " + line.get("event"));
        }
        return held.get(address);
    }
}

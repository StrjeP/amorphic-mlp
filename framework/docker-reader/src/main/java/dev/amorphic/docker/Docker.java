package dev.amorphic.docker;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Asks Docker what is on this computer. It only asks: every command it can give is in {@link #ask}, and none of them
 * changes anything.
 */
final class Docker {

    /**
     * What Docker said, passwords and all. It is held in memory, never written down, and prints as nothing. The only way out
     * is through {@link Reader}.
     */
    record Answers(JsonNode computer, List<JsonNode> networks, List<JsonNode> containers, List<JsonNode> images,
            List<JsonNode> uses) {
        @Override
        public String toString() {
            return "what Docker said";
        }
    }

    /** Docker couldn't be asked, or gave no answer that can be read. */
    static final class Unavailable extends RuntimeException {
        Unavailable(String why) {
            super(why);
        }
    }

    /** What came of one command. */
    record Said(int exit, String out, String err) {}

    /** Gives Docker one command, and waits for the answer. */
    @FunctionalInterface
    interface Command {
        Said give(List<String> words);
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long SECONDS = 30;

    private final Command command;

    Docker(Command command) {
        this.command = command;
    }

    /** The {@code docker} command, as whoever runs this would use it themselves. */
    static Docker here() {
        return new Docker(Docker::run);
    }

    Answers ask() {
        JsonNode computer = lines(give("info", "--format", "json")).stream().findFirst()
                .orElseThrow(() -> new Unavailable("Docker said nothing about this computer"));
        // The command succeeds even if Docker itself isn't running, and says so inside its answer.
        if (!computer.path("ServerErrors").isEmpty()) {
            throw new Unavailable("Docker isn't answering: " + computer.path("ServerErrors").get(0).asText());
        }
        List<JsonNode> networks = lines(give("network", "ls", "--no-trunc", "--format", "json"));
        List<String> ids = give("ps", "--all", "--quiet", "--no-trunc").lines().filter(l -> !l.isBlank()).toList();
        List<JsonNode> containers = described(List.of("container", "inspect"), ids);
        List<JsonNode> images = described(List.of("image", "inspect"),
                containers.stream().map(c -> c.path("Image").asText()).filter(i -> !i.isBlank()).distinct().toList());
        // Takes about two seconds, because Docker measures for a while. Nothing to measure if nothing runs.
        List<JsonNode> uses = containers.stream().noneMatch(c -> c.path("State").path("Running").asBoolean()) ? List.of()
                : lines(give("stats", "--no-stream", "--no-trunc", "--format", "json"));
        return new Answers(computer, networks, containers, images, uses);
    }

    private String give(String... words) {
        Said said = command.give(List.of(words));
        if (said.exit() != 0) {
            throw new Unavailable("Docker wouldn't answer '" + String.join(" ", words) + "': " + first(said.err()));
        }
        return said.out();
    }

    /** Everything Docker knows of each. One that has gone since it was listed is left out, and Docker says it isn't there. */
    private List<JsonNode> described(List<String> words, List<String> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<String> all = new ArrayList<>(words);
        all.addAll(ids);
        Said said = command.give(all);
        if (said.exit() != 0 && !said.err().lines().filter(l -> !l.isBlank())
                .allMatch(l -> l.toLowerCase(java.util.Locale.ROOT).contains("no such "))) {
            throw new Unavailable("Docker wouldn't answer '" + String.join(" ", words) + "': " + first(said.err()));
        }
        List<JsonNode> found = new ArrayList<>();
        read(said.out()).forEach(found::add);
        return found;
    }

    /** Several answers, one on each line. */
    private static List<JsonNode> lines(String text) {
        return text.lines().filter(l -> !l.isBlank()).map(Docker::read).toList();
    }

    /** One answer. What can't be read isn't repeated, since anything may be in it. */
    private static JsonNode read(String text) {
        try {
            return JSON.readTree(text);
        } catch (JsonProcessingException e) {
            throw new Unavailable("Docker gave an answer that can't be read");
        }
    }

    private static String first(String text) {
        return text.lines().filter(l -> !l.isBlank()).findFirst().orElse("it gave no reason");
    }

    private static Said run(List<String> words) {
        List<String> all = new ArrayList<>(List.of("docker"));
        all.addAll(words);
        Process p;
        try {
            p = new ProcessBuilder(all).start();
            p.getOutputStream().close();
        } catch (IOException e) {
            throw new Unavailable("the docker command can't be run here: " + e.getMessage());
        }
        try {
            CompletableFuture<String> out = all(p.getInputStream());
            CompletableFuture<String> err = all(p.getErrorStream());
            if (!p.waitFor(SECONDS, TimeUnit.SECONDS)) {
                throw new Unavailable("Docker didn't answer '" + words.getFirst() + "' within " + SECONDS + " seconds");
            }
            return new Said(p.exitValue(), out.join(), err.join());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable("stopped while waiting for Docker");
        } finally {
            p.destroyForcibly();
        }
    }

    private static CompletableFuture<String> all(InputStream in) {
        return CompletableFuture.supplyAsync(() -> {
            try (in) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}

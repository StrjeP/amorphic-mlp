package dev.amorphic.pipeline;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * The post between us and the people outside (act 2): a folder to each, and one from each. That is all the app sees of
 * them. They are played by a program of their own ({@code pipeline-demo-outsiders}), which the demo runs once a morning in
 * place of the world outside.
 */
final class Outsiders {

    private static final int SECONDS = 30;

    private final Path program;
    private final Path desks;
    private final Path post;

    Outsiders(Path program, Path desks, Path post) {
        this.program = program;
        this.desks = desks;
        this.post = post;
    }

    /** Something that came: what it is called, when it came, and what it says. */
    record Came(String name, Instant at, String text) {}

    /** Lets the people outside have their morning. */
    void morning(LocalDate day) {
        if (!Files.exists(program)) {
            throw new IllegalStateException("the program that plays the people outside isn't at " + program
                    + "; build :pipeline-demo-outsiders");
        }
        Path said = null;
        try {
            said = Files.createTempFile("outsiders", ".txt");
            Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-cp", program.toString(),
                    "dev.amorphic.pipeline.outsiders.Outsiders", desks.toString(), post.toString(), day.toString())
                    .redirectErrorStream(true).redirectOutput(said.toFile()).start();
            try {
                if (!p.waitFor(SECONDS, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("the people outside hadn't finished after " + SECONDS + " seconds");
                }
            } finally {
                p.destroyForcibly();
            }
            if (p.exitValue() != 0) {
                throw new IllegalStateException("the program that plays the people outside failed: "
                        + Files.readString(said).lines().findFirst().orElse("it didn't say why"));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't run the program that plays the people outside", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("stopped while the people outside had their morning", e);
        } finally {
            if (said != null) {
                said.toFile().delete();
            }
        }
    }

    /** Everything that has come from {@code who}, in the order it came. */
    List<Came> from(String who) {
        Path folder = post.resolve(slug(who)).resolve("from");
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.toString().endsWith(".csv")).map(f -> {
                try {
                    return new Came(f.getFileName().toString(), Files.getLastModifiedTime(f).toInstant(),
                            Files.readString(f, StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new UncheckedIOException("can't read what " + who + " sent, " + f, e);
                }
            }).sorted(java.util.Comparator.comparing(Came::at).thenComparing(Came::name)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("can't read what " + who + " sent", e);
        }
    }

    /** Posts a message to {@code who}, unless one of that name has gone already. Returns whether it went now. */
    boolean to(String who, String name, String text) {
        Path message = post.resolve(slug(who)).resolve("to").resolve(name);
        if (Files.exists(message)) {
            return false;
        }
        try {
            Files.createDirectories(message.getParent());
            Path part = Files.writeString(message.resolveSibling(name + ".part"), text, StandardCharsets.UTF_8);
            Files.move(part, message, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("can't post to " + who, e);
        }
    }

    static String slug(String who) {
        return who.toLowerCase(Locale.ROOT).replace(' ', '-');
    }
}

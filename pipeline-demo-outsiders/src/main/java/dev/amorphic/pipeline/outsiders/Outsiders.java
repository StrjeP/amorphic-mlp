package dev.amorphic.pipeline.outsiders;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Plays the people outside for one morning: {@code Outsiders <desks> <post> <day>}.
 *
 * <p>It knows what is on each one's desk ({@code <desks>/<who>/}) and what has been posted to them
 * ({@code <post>/<who>/to/}), and answers by posting back ({@code <post>/<who>/from/}). It keeps nothing of its own, so
 * the same day played again posts nothing new, and a run played again goes the same way.
 */
public final class Outsiders {

    /** When the morning's post comes. */
    private static final LocalTime POST = LocalTime.of(5, 0);
    private static final Pattern AFTER_A_CHASE = Pattern.compile("(\\d+) days? after a chase");

    private Outsiders() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("usage: Outsiders <desks> <post> <day>");
            System.exit(2);
        }
        Path desks = Path.of(args[0]);
        Path post = Path.of(args[1]);
        LocalDate day = LocalDate.parse(args[2]);
        try (Stream<Path> all = Files.list(desks)) {
            for (Path desk : all.filter(d -> Files.exists(d.resolve("sends.csv"))).sorted().toList()) {
                supplier(desk, post.resolve(desk.getFileName()), day);
            }
        }
    }

    /** A supplier posts each of its lists on the day it says, or so many days after it is chased for it. */
    private static void supplier(Path desk, Path post, LocalDate day) throws IOException {
        List<String> sends = Files.readAllLines(desk.resolve("sends.csv"));
        for (String line : sends.subList(1, sends.size())) {
            String list = line.substring(0, line.indexOf(','));
            String when = line.substring(line.indexOf(',') + 1).strip();
            Matcher chased = AFTER_A_CHASE.matcher(when);
            Optional<LocalDate> on = chased.matches()
                    ? chase(post.resolve("to"), list).map(d -> d.plusDays(Integer.parseInt(chased.group(1))))
                    : Optional.of(LocalDate.parse(when));
            if (on.isPresent() && !on.get().isAfter(day)) {
                post(desk.resolve(list + ".csv"), post.resolve("from"), on.get());
            }
        }
    }

    /** When we were first chased for {@code list}: the day a message is named with, {@code <day>-chase-<list>.txt}. */
    private static Optional<LocalDate> chase(Path to, String list) throws IOException {
        if (!Files.isDirectory(to)) {
            return Optional.empty();
        }
        try (Stream<Path> messages = Files.list(to)) {
            return messages.map(m -> m.getFileName().toString()).filter(n -> n.endsWith("-chase-" + list + ".txt"))
                    .map(n -> LocalDate.parse(n.substring(0, 10))).min(LocalDate::compareTo);
        }
    }

    /** Posts {@code file}, whole or not at all, with the time it came on it. */
    private static void post(Path file, Path from, LocalDate day) throws IOException {
        Path to = from.resolve(file.getFileName());
        if (Files.exists(to)) {
            return;
        }
        Files.createDirectories(from);
        Path part = from.resolve(file.getFileName() + ".part");
        Files.copy(file, part, StandardCopyOption.REPLACE_EXISTING);
        Files.setLastModifiedTime(part, FileTime.from(day.atTime(POST).toInstant(ZoneOffset.UTC)));
        Files.move(part, to, StandardCopyOption.ATOMIC_MOVE);
    }
}

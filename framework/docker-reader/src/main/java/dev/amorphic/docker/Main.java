package dev.amorphic.docker;

import dev.amorphic.approval.Approvals.Answer;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.lens.Lens;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The command: {@code help} says what it can do. */
public final class Main {

    static final String HELP = """
            Asks Docker what runs on this computer, and passes on only what two lenses show.

              lenses                                       the two lenses: what is shown, and what is left out
              agree <computer> --as owner|computer --by <name>
                                                           agree to both. The lenses' owner has to, and whoever runs
                                                           the computer, and they can't be the same person
              take-back <computer> --as owner|computer --by <name> --why <reason>
              look <computer> [--every <seconds>]          ask Docker, show what the lenses let through, and write it
                                                           for the inventory

            <computer> is what you call this computer. Give each computer a name of its own.
            --records <folder> says where agreements, looks and reports are kept. Without it, .run/docker-reader.

            It only asks. It never starts, stops or changes anything.""";

    private static final Map<String, Set<String>> OPTIONS = Map.of("lenses", Set.of(), "agree", Set.of("as", "by", "records"),
            "take-back", Set.of("as", "by", "why", "records"), "look", Set.of("every", "records"));
    /** Looking takes about two seconds, so much less than this would be looking all the time. */
    private static final int OFTEN = 10;

    private final Docker docker;
    private final Clock clock;
    private final PrintStream out;

    Main(Docker docker, Clock clock, PrintStream out) {
        this.docker = docker;
        this.clock = clock;
        this.out = out;
    }

    public static void main(String[] args) throws InterruptedException {
        System.exit(new Main(Docker.here(), Clock.systemUTC(), System.out).run(args));
    }

    /** @return 0 if it was done, 1 if it couldn't be, and 2 if it wasn't asked for properly */
    int run(String... args) throws InterruptedException {
        if (args.length == 0 || Set.of("help", "--help", "-h").contains(args[0])) {
            out.println(HELP);
            return 0;
        }
        try {
            if (!OPTIONS.containsKey(args[0])) {
                throw new IllegalArgumentException("there is no command called '" + args[0] + "'");
            }
            if (args[0].equals("lenses")) {
                out.println(Reader.page("docker-computer") + "\n" + Reader.page("docker-container").stripTrailing());
                return 0;
            }
            if (args.length < 2 || args[1].startsWith("--")) {
                throw new IllegalArgumentException("say what this computer is called: " + args[0] + " <computer>");
            }
            Map<String, String> options = options(args);
            Path records = Path.of(options.getOrDefault("records", ".run/docker-reader"));
            Reader reader = new Reader(args[1], new FileDecisions(records.resolve("agreements.jsonl")),
                    records.resolve("looks.jsonl"), clock);
            return switch (args[0]) {
                case "agree" -> said(reader.agree(needed(options, "by"), as(options, reader)), false);
                case "take-back" -> said(reader.takeBack(needed(options, "by"), as(options, reader), needed(options, "why")), true);
                default -> look(args[1], reader, records.resolve("reports"), options.get("every"));
            };
        } catch (IllegalArgumentException e) {
            out.println(e.getMessage() + "\nTry: help");
            return 2;
        } catch (IllegalStateException | UncheckedIOException e) {
            // The agreements can't be read or written, so nobody can be taken to have agreed.
            out.println(e.getMessage());
            return 1;
        }
    }

    private int look(String computer, Reader reader, Path reports, String every) throws InterruptedException {
        int seconds = every == null ? 0 : seconds(every);
        while (true) {
            int came = 0;
            try {
                PlatformReport report = reader.report(docker.ask());
                Path file = write(report, reports, computer);
                out.println(Listing.of(report) + "\n\nWritten for the inventory: " + file);
            } catch (Docker.Unavailable | UncheckedIOException e) {
                out.println(e.getMessage());
                came = 1;
            } catch (Reader.NotSeen e) {
                out.println(e.getMessage() + "\nNothing was written. If nobody has agreed to the lenses yet: agree " + computer
                        + " --as owner --by <name>, and then --as computer --by <somebody else>");
                came = 1;
            }
            if (seconds == 0) {
                return came;
            }
            Thread.sleep(seconds * 1000L);
        }
    }

    /** Written beside, and then put in place, so that the inventory never finds half a report. */
    private static Path write(PlatformReport report, Path reports, String computer) {
        try {
            Files.createDirectories(reports);
            Path half = reports.resolve(computer + ".json.part");
            Files.writeString(half, report.json());
            return Files.move(half, reports.resolve(computer + ".json"), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("the report can't be written: " + e.getMessage(), e);
        }
    }

    private int said(Map<Lens, Answer> answers, boolean takenBack) {
        int came = 0;
        for (Map.Entry<Lens, Answer> one : answers.entrySet()) {
            String what = switch (one.getValue()) {
                case Answer.Refused r -> r.why();
                case Answer a when takenBack -> "taken back, so nothing is shown through it";
                case Answer.Waiting w -> "agreed, and still waiting for " + String.join(" and ", w.left());
                case Answer.Complete c -> "agreed, so it can be used";
                case Answer.Declined d -> "turned down";
            };
            came = one.getValue() instanceof Answer.Refused ? 1 : came;
            out.println(one.getKey() + ": " + what);
        }
        return came;
    }

    private static String as(Map<String, String> options, Reader reader) {
        return switch (needed(options, "as")) {
            case "owner" -> reader.owner();
            case "computer" -> reader.speaker();
            default -> throw new IllegalArgumentException("--as is owner, for the lenses' owner, or computer, for whoever runs it");
        };
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 2; i < args.length; i += 2) {
            String name = args[i].startsWith("--") ? args[i].substring(2) : "";
            if (!OPTIONS.get(args[0]).contains(name)) {
                throw new IllegalArgumentException(args[0] + " doesn't take '" + args[i] + "'");
            }
            if (i + 1 == args.length || options.put(name, args[i + 1]) != null) {
                throw new IllegalArgumentException(args[i] + " needs one value");
            }
        }
        return options;
    }

    private static String needed(Map<String, String> options, String name) {
        String value = options.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("it needs --" + name);
        }
        return value;
    }

    private static int seconds(String every) {
        if (!every.matches("\\d{1,6}") || Integer.parseInt(every) < OFTEN) {
            throw new IllegalArgumentException("--every is a number of seconds, " + OFTEN + " or more");
        }
        return Integer.parseInt(every);
    }
}

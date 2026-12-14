package dev.amorphic.capacity;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The customers' report's programs, started afresh for each run with a limit on its memory. The limit is real: Java
 * gives the program no more, and ends it if it needs more.
 */
final class Job {

    /** What Java exits with when told to end a program that has run out of memory. */
    private static final int OUT_OF_MEMORY = 3;
    private static final Pattern SUMMARY = Pattern.compile("orders=(\\d+) twice=(\\d+) held=(\\d+)");
    private static final int MINUTES = 2;

    /** Reads every order into memory at once. */
    static final String ALL_AT_ONCE = "dev.amorphic.capacity.job.CustomerSpend";
    /** Reads one order at a time. */
    static final String BY_ROW = "dev.amorphic.capacity.job.CustomerSpendByRow";

    private final Path jar;

    Job(Path jar) {
        this.jar = jar;
    }

    /** The program needed more memory than it may use, so it made no report. */
    static final class OutOfMemory extends RuntimeException {
        /** How its message starts, wherever it is quoted. */
        static final String SAYS = "the program ran out of memory";

        OutOfMemory(long limit) {
            super(SAYS + ": it may use " + limit / 1_000_000 + " MB, and needed more");
        }
    }

    /** One run: the report, the orders it counts, how many were sent twice, and the most memory it held, in bytes. */
    record Made(String report, long orders, long twice, long held) {}

    /** Makes the report from {@code files} with {@code program}, using at most {@code limit} bytes of memory. */
    Made run(String program, List<Path> files, long limit) {
        if (!Files.exists(jar)) {
            throw new IllegalStateException("the customers' report's program isn't at " + jar + "; build :capacity-demo-job");
        }
        Path work = null;
        try {
            work = Files.createTempDirectory("capacity-job");
            Path list = Files.write(work.resolve("files"), files.stream().map(f -> f.toAbsolutePath().toString()).toList());
            File out = work.resolve("report").toFile();
            File said = work.resolve("said").toFile();
            Process running = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-Xmx" + limit, "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", "-cp",
                    jar.toString(), program, list.toString())
                    .redirectOutput(out).redirectError(said).start();
            try {
                if (!running.waitFor(MINUTES, TimeUnit.MINUTES)) {
                    throw new IllegalStateException("the program hadn't finished after " + MINUTES + " minutes");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("stopped while the program was running", e);
            } finally {
                running.destroyForcibly();
            }
            if (running.exitValue() == OUT_OF_MEMORY) {
                throw new OutOfMemory(limit);
            }
            String summary = Files.readString(said.toPath()).strip();
            Matcher m = SUMMARY.matcher(summary);
            if (running.exitValue() != 0 || !m.find()) {
                throw new IllegalStateException("the program failed: " + summary.lines().findFirst().orElse("it didn't say why"));
            }
            return new Made(Files.readString(out.toPath()), Long.parseLong(m.group(1)), Long.parseLong(m.group(2)),
                    Long.parseLong(m.group(3)));
        } catch (IOException e) {
            throw new UncheckedIOException("can't run the customers' report's program", e);
        } finally {
            clear(work);
        }
    }

    private static void clear(Path work) {
        if (work != null) {
            for (String f : List.of("files", "report", "said", "")) {
                try {
                    Files.deleteIfExists(work.resolve(f));
                } catch (IOException e) {
                    // It is in the system's temporary folder, which is cleared in time.
                }
            }
        }
    }
}

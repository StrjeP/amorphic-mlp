package dev.amorphic.making;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FilledRecipe;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.front.Front;
import dev.amorphic.front.RestForm;
import dev.amorphic.front.Serve;
import dev.amorphic.inventory.HttpHealthProbe;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.MetaCheck;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.RoundingMode;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Runs a front as a program of its own, with a module inside it. What is only being tried is run in just the same way as what
 * will be used, or the test would say little about it.
 */
final class Programs {

    /** Used if the recipe names no template, so nobody has said how long it may take. */
    static final Duration LONGEST = Duration.ofMinutes(3);
    static final Duration ASK = Duration.ofSeconds(2);

    private Programs() {}

    /** {@code port} if nobody has it, or any that is free if it is 0. */
    static int free(int port) throws IOException {
        try (ServerSocket free = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
            return free.getLocalPort();
        }
    }

    static String where(int port) {
        return "http://localhost:" + port;
    }

    /**
     * Starts one, and waits until it answers as {@code host}. If it doesn't, it is stopped again.
     *
     * @param module what the module is made of
     * @param schema the text of the schema of the module's request
     * @throws IOException if it doesn't answer, and why
     */
    static Process start(Running.Program front, List<Path> module, FilledRecipe filled, Instance host, Map<String, String> settings,
            String schema, int port, Duration longest, Path log) throws IOException {
        FilledRecipe.Module inside = filled.filled().get(filled.recipe().front().work());
        Instance part = Instance.part(host, Instance.partName(inside.address()), inside.address());
        Serve.What what = new Serve.What(InstanceRef.of(host), InstanceRef.of(part), inside.starts(), settings, inside.answers(),
                schema, RestForm.path(inside.address()), port);
        Process process = launch(front, module, filled, what, log);
        try {
            waitFor(process, host, where(port), longest, log);
            return process;
        } catch (IOException | RuntimeException e) {
            finish(process.toHandle());
            throw e;
        }
    }

    /** A front to be tried: it is stopped when the test is over, and nobody else is told that it is there. */
    static FrontTests.Layer tried(Running.Program front, Function<Address, List<Path>> builds,
            Function<FilledRecipe, Duration> longest) {
        return setup -> {
            Address recipe = setup.recipe().recipe().address();
            Instance host = new Instance("pkg:instance/trying-" + Instance.partName(recipe), recipe, null);
            int port = free(0);
            Process process = start(front, builds.apply(setup.module().address()), setup.recipe(), host, setup.samples(),
                    setup.schema(), port, longest.apply(setup.recipe()), setup.dir().resolve(".log"));
            // If the test is interrupted, nobody else would know to stop it.
            Thread last = new Thread(process::destroy);
            Runtime.getRuntime().addShutdownHook(last);
            return new Front() {
                @Override
                public URI url() {
                    return URI.create(where(port) + setup.path());
                }

                @Override
                public void close() {
                    finish(process.toHandle());
                    Runtime.getRuntime().removeShutdownHook(last);
                }
            };
        };
    }

    private static Process launch(Running.Program front, List<Path> module, FilledRecipe filled, Serve.What what, Path log)
            throws IOException {
        Files.createDirectories(log.getParent());
        List<Path> files = new ArrayList<>(front.files());
        module.stream().filter(f -> !files.contains(f)).forEach(files::add);
        ProcessBuilder command = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                // Java needs room for itself too, so what the module and the front can fill is half of what was agreed.
                "-Xmx" + Math.max(8, filled.room().memory() / 2 / (1 << 20)) + "m",
                "-XX:ActiveProcessorCount=" + filled.room().processors().setScale(0, RoundingMode.CEILING),
                "-cp", files.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)), front.main())
                .redirectErrorStream(true).redirectOutput(log.toFile());
        // Whoever starts it may have passwords in their own settings, and it was only approved for what it was given.
        command.environment().clear();
        Process process = command.start();
        try (OutputStream in = process.getOutputStream()) {
            in.write(what.json());
        } catch (IOException e) {
            // It has gone already. What it printed says why.
        }
        return process;
    }

    private static void waitFor(Process process, Instance host, String where, Duration longest, Path log) throws IOException {
        HttpMetaProbe meta = new HttpMetaProbe();
        long until = System.nanoTime() + longest.toNanos();
        try {
            while (System.nanoTime() < until) {
                MetaCheck who = meta.ask(where, ASK);
                if (who.answered() && Instance.same(who.identity(), host.identity())
                        && host.realises().toString().equals(who.realises()) && new HttpHealthProbe().check(where, ASK).healthy()) {
                    return;
                }
                if (process.waitFor(50, TimeUnit.MILLISECONDS)) {
                    throw new IOException(last(log));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("it was interrupted");
        }
        throw new IOException("it didn't answer as " + host.address() + " in time. What it printed is in " + log);
    }

    private static String last(Path log) throws IOException {
        return Files.readAllLines(log).stream().filter(l -> !l.isBlank()).reduce((a, b) -> b)
                .orElse("it stopped, and said nothing");
    }

    static void finish(ProcessHandle process) {
        process.destroy();
        try {
            process.onExit().get(10, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            process.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }
}

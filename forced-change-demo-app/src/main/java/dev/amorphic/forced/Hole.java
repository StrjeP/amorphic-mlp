package dev.amorphic.forced;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Tries the hole itself: asks a build for a very long date and sees whether it comes back. A build that contains the old
 * library doesn't, so each is asked in a program of its own ({@link Asked}), which is stopped after a few seconds. The
 * services that are running are never asked.
 */
final class Hole {

    /** At this length the old library would take hundreds of years. Each digit more doubles it. */
    static final int DIGITS = 60;
    private static final int SECONDS = 3;
    /** How long a program may take to start, however busy the computer is. */
    private static final int STARTING = 60;

    /**
     * What one build did.
     *
     * @param which   which of the service's builds it is
     * @param stuck   it hadn't come back, and was stopped
     * @param said    what it said if it came back, or null
     */
    record Tried(String service, String which, String build, boolean stuck, String said) {
    }

    /** @param seconds how long each was given */
    record Tries(int digits, int seconds, List<Tried> tried) {
    }

    private final Services services;
    private final Notices notices;
    private final Trials trials;
    private final Cases cases;

    Hole(Services services, Notices notices, Trials trials, Cases cases) {
        this.services = services;
        this.notices = notices;
        this.trials = trials;
        this.cases = cases;
    }

    /** One service: its build from before the notice, the one serving now, and the one on trial, each once. */
    Tries service(String notice, String name) throws IOException {
        Services.Service serving = services.service(name);
        if (!contained(notice, name)) {
            throw new IllegalArgumentException(name + " never contained the library, so it has no date to be asked for");
        }
        Map<String, Services.Service> builds = new LinkedHashMap<>();
        Map<String, String> which = new LinkedHashMap<>();
        add(builds, which, services.original(name), "before the notice");
        add(builds, which, serving, "serving now");
        Services.Service onTrial = trials.waiting(name);
        if (onTrial != null) {
            add(builds, which, onTrial, "on trial");
        }
        List<Tried> tried = new ArrayList<>();
        for (var build : builds.entrySet()) {
            tried.add(attempt(build.getValue(), which.get(build.getKey())));
        }
        return new Tries(DIGITS, SECONDS, tried);
    }

    /** Whatever serves now, for every service that contained the library when the notice came. */
    Tries serving(String notice) throws IOException {
        List<Tried> tried = new ArrayList<>();
        for (Services.Service service : services.all()) {
            if (contained(notice, service.name())) {
                tried.add(attempt(service, "serving now"));
            }
        }
        return new Tries(DIGITS, SECONDS, tried);
    }

    private static void add(Map<String, Services.Service> builds, Map<String, String> which, Services.Service build,
            String as) {
        String hash = build.build().hash();
        builds.putIfAbsent(hash, build);
        which.merge(hash, as, (one, other) -> one + ", " + other);
    }

    /** Whether this service's build from before the notice holds the library it is about. */
    private boolean contained(String notice, String name) throws IOException {
        return !notices.find(notice, List.of(services.original(name))).contain().isEmpty();
    }

    private Tried attempt(Services.Service service, String which) throws IOException {
        List<String> request = new ArrayList<>(cases.of(service.name()).get(0).request());
        request.set(0, "1".repeat(DIGITS));
        Path folder = Files.createTempDirectory("asked");
        Process process = null;
        try {
            List<String> command = new ArrayList<>(List.of(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx64m",
                    "-cp", classpath(service, folder), Asked.class.getName(),
                    service.answering().getDeclaringClass().getName()));
            command.addAll(request);
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            var out = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            String first = line(out, STARTING);
            if (!"asked".equals(first)) {
                throw new IllegalStateException(service.name() + " could not be asked: " + first);
            }
            String said;
            try {
                said = line(out, SECONDS);
            } catch (TimeoutException stuck) {
                return new Tried(service.name(), which, shortly(service), true, null);
            }
            if (said == null) {
                throw new IllegalStateException(service.name() + " stopped without a word");
            }
            return new Tried(service.name(), which, shortly(service), false, said);
        } catch (TimeoutException slow) {
            throw new IllegalStateException("The program that asks " + service.name() + " didn't start", slow);
        } finally {
            if (process != null) {
                process.destroyForcibly().onExit().join();
            }
            delete(folder);
        }
    }

    /** The build's own jars, and the one class that asks, which is copied out because the app's jar holds it within. */
    private static String classpath(Services.Service service, Path folder) throws IOException {
        String asked = Asked.class.getName().replace('.', '/') + ".class";
        Path copy = folder.resolve(asked);
        Files.createDirectories(copy.getParent());
        try (InputStream in = Asked.class.getClassLoader().getResourceAsStream(asked)) {
            Files.copy(in, copy);
        }
        List<String> path = new ArrayList<>(List.of(folder.toString()));
        for (URL jar : ((URLClassLoader) service.answering().getDeclaringClass().getClassLoader()).getURLs()) {
            try {
                path.add(Path.of(jar.toURI()).toString());
            } catch (URISyntaxException odd) {
                throw new IllegalStateException(odd);
            }
        }
        return String.join(java.io.File.pathSeparator, path);
    }

    private static String line(BufferedReader out, int seconds) throws IOException, TimeoutException {
        CompletableFuture<String> line = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            try {
                line.complete(out.readLine());
            } catch (IOException | UncheckedIOException closed) {
                line.completeExceptionally(closed);
            }
        });
        try {
            return line.get(seconds, TimeUnit.SECONDS);
        } catch (ExecutionException failed) {
            throw new IOException(failed.getCause());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException(interrupted);
        }
    }

    private static void delete(Path folder) throws IOException {
        try (var found = Files.walk(folder)) {
            for (Path file : found.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    private static String shortly(Services.Service service) {
        return service.build().hash().substring(0, 8);
    }
}

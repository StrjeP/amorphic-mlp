package dev.amorphic.forced;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.builds.Stamp;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * Turns source into builds. A build is what runs: a folder holding a service's jar and the jar of every library it
 * contains, its own and those they use in turn. Each is loaded apart from the others, so two builds may hold different
 * versions of one library. Every jar says in its manifest what it is and what it uses ({@link Stamp}).
 */
final class Builds {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    /** A library as catalogued beside its source: who supplies it and what it uses, each as name@version. */
    record Library(String supplier, List<String> uses) {
    }

    private final Path env;
    private final Path out;
    private final Map<String, Path> libraries = new LinkedHashMap<>();

    Builds(Path env, Path out) {
        this.env = env;
        this.out = out;
    }

    /**
     * Builds a service and returns the jars of the build, the service's own first.
     *
     * @param sources where its code is
     * @param into    the folder the build is put in, so a patched build sits beside the one serving
     */
    List<Path> build(String service, String version, List<String> uses, Path sources, String into) throws IOException {
        List<Path> contents = new ArrayList<>();
        for (String use : uses) {
            add(use, contents);
        }
        Path folder = out.resolve(into);
        Path jar = folder.resolve(service + ".jar");
        compile(sources, contents, jar,
                Stamp.manifest(Address.parse("pkg:service/" + service + "@" + version), "", addresses(uses)));
        List<Path> build = new ArrayList<>(List.of(jar));
        for (Path library : contents) {
            Path copy = folder.resolve(library.getFileName());
            Files.write(copy, Files.readAllBytes(library));
            build.add(copy);
        }
        return build;
    }

    /** The jar of a library, built if it hasn't been: name@version. */
    Path library(String use) throws IOException {
        add(use, new ArrayList<>());
        return libraries.get(use);
    }

    /** A loader that sees the build and the JDK, and nothing of the app or of any other build. */
    static ClassLoader load(List<Path> build) throws IOException {
        List<URL> urls = new ArrayList<>();
        for (Path jar : build) {
            urls.add(jar.toUri().toURL());
        }
        return new URLClassLoader(urls.toArray(URL[]::new), ClassLoader.getPlatformClassLoader());
    }

    /** Adds a library's jar, and those it uses, to what a build contains. */
    private void add(String use, List<Path> contents) throws IOException {
        String[] parts = use.split("@");
        Path source = env.resolve("libraries").resolve(parts[0]).resolve(parts[1]);
        Library library = YAML.readValue(source.resolve("library.yaml").toFile(), Library.class);
        List<Path> needs = new ArrayList<>();
        for (String used : library.uses()) {
            add(used, needs);
        }
        Path jar = libraries.get(use);
        if (jar == null) {
            jar = out.resolve("libraries").resolve(parts[0] + "-" + parts[1] + ".jar");
            compile(source.resolve("src"), needs, jar, Stamp.manifest(
                    Address.parse("pkg:library/" + use), library.supplier(), addresses(library.uses())));
            libraries.put(use, jar);
        }
        for (Path one : Stream.concat(Stream.of(jar), needs.stream()).toList()) {
            if (!contents.contains(one)) {
                contents.add(one);
            }
        }
    }

    private static List<Address> addresses(List<String> libraries) {
        return libraries.stream().map(use -> Address.parse("pkg:library/" + use)).toList();
    }

    private static void compile(Path sources, List<Path> classpath, Path jar, Manifest manifest) throws IOException {
        Path classes = Files.createTempDirectory("build");
        List<String> arguments = new ArrayList<>(List.of("-proc:none", "--release", "21", "-d", classes.toString()));
        if (!classpath.isEmpty()) {
            arguments.add("-classpath");
            arguments.add(String.join(java.io.File.pathSeparator, classpath.stream().map(Path::toString).toList()));
        }
        try (Stream<Path> found = Files.walk(sources)) {
            found.filter(p -> p.toString().endsWith(".java")).sorted().forEach(p -> arguments.add(p.toString()));
        }
        var said = new java.io.ByteArrayOutputStream();
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("The demo builds its services as it starts, so it needs a JDK, not a JRE");
        }
        if (compiler.run(null, said, said, arguments.toArray(String[]::new)) != 0) {
            throw new IllegalStateException(sources + " does not compile:\n" + said);
        }
        Files.createDirectories(jar.getParent());
        // Entries in order and without the time of day, so the same source always gives the same bytes.
        try (var into = new JarOutputStream(Files.newOutputStream(jar));
                Stream<Path> found = Files.walk(classes)) {
            into.putNextEntry(entry("META-INF/MANIFEST.MF"));
            manifest.write(into);
            into.closeEntry();
            for (Path file : found.filter(Files::isRegularFile).sorted().toList()) {
                into.putNextEntry(entry(classes.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, into);
                into.closeEntry();
            }
        }
    }

    private static JarEntry entry(String name) {
        var entry = new JarEntry(name);
        entry.setTimeLocal(java.time.LocalDateTime.of(2027, 1, 1, 0, 0));
        return entry;
    }
}

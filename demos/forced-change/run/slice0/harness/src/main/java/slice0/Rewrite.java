package slice0;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Result;
import org.openrewrite.SourceFile;
import org.openrewrite.config.Environment;
import org.openrewrite.config.YamlResourceLoader;
import org.openrewrite.internal.InMemoryLargeSourceSet;
import org.openrewrite.java.JavaParser;
import org.openrewrite.tree.ParseError;

/**
 * Runs a rewrite (OpenRewrite calls it a recipe) over a copy of some source, or proves it against examples.
 *
 * <pre>
 *   apply REWRITE OLD_JAR SOURCES OUT          writes every source file to OUT, changed or not
 *   prove REWRITE OLD_JAR NEW_JAR EXAMPLES     each EXAMPLES/n holds before.java and, if it should change, after.java
 * </pre>
 *
 * A rewrite is a .yml file (settings only) or a .java file (a program, which a person reads before it is run).
 */
public final class Rewrite {

    public static void main(String[] args) throws Exception {
        try {
            Recipe recipe = load(Path.of(args[1]));
            switch (args[0]) {
                case "apply" -> apply(recipe, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
                case "prove" -> prove(recipe, Path.of(args[2]), Path.of(args[3]), Path.of(args[4]));
                default -> throw new Failed("Unknown command " + args[0]);
            }
        } catch (Failed failed) {
            System.out.println(failed.getMessage());
            System.exit(1);
        }
    }

    private static final class Failed extends RuntimeException {
        Failed(String message) {
            super(message);
        }
    }

    private static void apply(Recipe recipe, Path oldJar, Path sources, Path out) throws IOException {
        Map<Path, String> before = read(sources);
        Map<Path, String> after = run(recipe, oldJar, before);
        for (var file : after.entrySet()) {
            Path to = out.resolve(file.getKey());
            Files.createDirectories(to.getParent());
            Files.writeString(to, file.getValue());
        }
        long changed = after.entrySet().stream().filter(f -> !f.getValue().equals(before.get(f.getKey()))).count();
        System.out.println(changed + " of " + after.size() + " files changed");
    }

    private static void prove(Recipe recipe, Path oldJar, Path newJar, Path examples) throws IOException {
        List<String> faults = new ArrayList<>();
        int changing = 0;
        int unchanged = 0;
        List<Path> folders;
        try (Stream<Path> found = Files.list(examples)) {
            folders = found.sorted().toList();
        }
        for (Path folder : folders) {
            String before = Files.readString(folder.resolve("before.java"));
            boolean changes = Files.exists(folder.resolve("after.java"));
            String wanted = changes ? Files.readString(folder.resolve("after.java")) : before;
            if (changes) {
                changing++;
            } else {
                unchanged++;
            }
            Path file = fileFor(before);
            String got = run(recipe, oldJar, Map.of(file, before)).get(file);
            String name = "example " + folder.getFileName();
            if (!sameCode(got, wanted)) {
                faults.add(name + ": expected\n" + wanted + "\nbut the rewrite gave\n" + got);
                continue;
            }
            // Read with the new library, as the code now stands: a second run must find nothing to do.
            if (!sameCode(run(recipe, newJar, Map.of(file, got)).get(file), got)) {
                faults.add(name + ": running the rewrite a second time changed it again");
            }
        }
        if (changing == 0 || unchanged == 0) {
            faults.add("There must be at least one example that changes and one that must be left alone");
        }
        if (!faults.isEmpty()) {
            throw new Failed(String.join("\n\n", faults));
        }
        System.out.println("proved: " + changing + " examples changed as expected, " + unchanged + " left alone");
    }

    private static boolean sameCode(String one, String other) {
        return one.replaceAll("\\s+", " ").strip().equals(other.replaceAll("\\s+", " ").strip());
    }

    /** Where the compiler expects a source file: its package, then its first type's name. */
    private static Path fileFor(String source) {
        var type = Pattern.compile("\\b(?:class|record|interface|enum)\\s+(\\w+)").matcher(source);
        var in = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;").matcher(source);
        String folder = in.find() ? in.group(1).replace('.', '/') + "/" : "";
        return Path.of(folder + (type.find() ? type.group(1) : "Example") + ".java");
    }

    private static Map<Path, String> read(Path root) throws IOException {
        Map<Path, String> files = new LinkedHashMap<>();
        try (Stream<Path> found = Files.walk(root)) {
            for (Path file : found.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                files.put(root.relativize(file), Files.readString(file));
            }
        }
        return files;
    }

    private static Map<Path, String> run(Recipe recipe, Path jar, Map<Path, String> files) throws IOException {
        Path root = Files.createTempDirectory("rewrite");
        List<Path> paths = new ArrayList<>();
        for (var file : files.entrySet()) {
            Path path = root.resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
            paths.add(path);
        }
        var context = new InMemoryExecutionContext(error -> {
            throw new Failed("The rewrite failed: " + error);
        });
        List<SourceFile> sources = JavaParser.fromJavaVersion()
                .classpath(List.of(jar))
                .logCompilationWarningsAndErrors(false)
                .build()
                .parse(paths, root, context)
                .toList();
        for (SourceFile source : sources) {
            if (source instanceof ParseError) {
                throw new Failed("Could not read " + source.getSourcePath());
            }
        }
        Map<Path, String> out = new LinkedHashMap<>(files);
        for (Result result : recipe.run(new InMemoryLargeSourceSet(sources), context).getChangeset().getAllResults()) {
            if (result.getBefore() == null || result.getAfter() == null
                    || !result.getBefore().getSourcePath().equals(result.getAfter().getSourcePath())) {
                throw new Failed("Refused: a rewrite may only edit the files it is given");
            }
            out.put(result.getAfter().getSourcePath(), result.getAfter().printAll());
        }
        return out;
    }

    private static Recipe load(Path file) throws Exception {
        Recipe recipe = file.toString().endsWith(".java") ? compiled(file) : declared(file);
        var validated = recipe.validate();
        if (validated.isInvalid()) {
            throw new Failed("The rewrite is not valid: " + validated.failures());
        }
        return recipe;
    }

    /** A rewrite made only of settings. It names itself with "name:". */
    private static Recipe declared(Path file) throws IOException {
        String yaml = Files.readString(file, StandardCharsets.UTF_8);
        var name = Pattern.compile("(?m)^name:\\s*(\\S+)\\s*$").matcher(yaml);
        if (!name.find()) {
            throw new Failed("The rewrite has no name:");
        }
        try (var in = Files.newInputStream(file)) {
            return Environment.builder()
                    .scanRuntimeClasspath()
                    .load(new YamlResourceLoader(in, file.toUri(), new Properties()))
                    .build()
                    .activateRecipes(name.group(1));
        }
    }

    private static Recipe compiled(Path file) throws Exception {
        Path classes = Files.createTempDirectory("rewrite-classes");
        int failed = ToolProvider.getSystemJavaCompiler().run(null, System.out, System.out,
                "-proc:none", "-classpath", System.getProperty("java.class.path"), "-d", classes.toString(), file.toString());
        if (failed != 0) {
            throw new Failed("The rewrite does not compile");
        }
        var loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, Rewrite.class.getClassLoader());
        try (Stream<Path> found = Files.walk(classes)) {
            for (Path compiled : found.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                String name = classes.relativize(compiled).toString().replace(File.separatorChar, '.');
                Class<?> type = loader.loadClass(name.substring(0, name.length() - ".class".length()));
                if (Recipe.class.isAssignableFrom(type) && java.lang.reflect.Modifier.isPublic(type.getModifiers())) {
                    return (Recipe) type.getDeclaredConstructor().newInstance();
                }
            }
        }
        throw new Failed("The rewrite has no public class that extends Recipe");
    }
}

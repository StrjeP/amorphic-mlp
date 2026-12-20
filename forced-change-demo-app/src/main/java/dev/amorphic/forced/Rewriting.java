package dev.amorphic.forced;

import dev.amorphic.builds.Rewrite;
import java.io.IOException;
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
import org.openrewrite.ExecutionContext;
import org.openrewrite.HttpSenderExecutionContextView;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Result;
import org.openrewrite.SourceFile;
import org.openrewrite.config.Environment;
import org.openrewrite.config.YamlResourceLoader;
import org.openrewrite.internal.InMemoryLargeSourceSet;
import org.openrewrite.ipc.http.HttpSender;
import org.openrewrite.java.JavaParser;
import org.openrewrite.tree.ParseError;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Runs a rewrite (OpenRewrite calls it a recipe) over source, or proves it against examples. Shut in by what it will do:
 * a rewrite is settings only, so nothing the AI wrote is run as a program; it may edit only the files it is given; it may
 * download nothing through OpenRewrite; and a second run over its own output must find nothing to do.
 */
final class Rewriting {

    /** The rewrite was refused or failed; the message says why, in plain words. */
    static final class Refused extends IllegalArgumentException {
        Refused(String message) {
            super(message);
        }
    }

    /** What a proof found: how many examples changed as expected and how many were left alone. */
    record Proved(int changed, int left) {
    }

    /** Code that must come through unchanged, because it uses a method of the same name from elsewhere. */
    static final Rewrite.Example LEAVE_ALONE = new Rewrite.Example("""
            package other;

            import java.time.LocalDate;

            public final class Other {
                static LocalDate when(String text) {
                    return LocalDate.parse(text);
                }
            }
            """, null);

    /**
     * Proves a rewrite: each of its examples comes out as said, one more that must be left alone is, and running it again
     * over what it wrote changes nothing. The code is read with the old library, as it stands before, and again with the
     * new one after.
     */
    Proved prove(Rewrite rewrite, Path oldJar, Path newJar) throws IOException {
        Recipe recipe = load(rewrite.text());
        List<Rewrite.Example> examples = new ArrayList<>(rewrite.examples());
        examples.add(LEAVE_ALONE);
        int changed = 0;
        int left = 0;
        List<String> faults = new ArrayList<>();
        for (int n = 0; n < examples.size(); n++) {
            Rewrite.Example example = examples.get(n);
            String wanted = example.after() == null ? example.before() : example.after();
            Path file = fileFor(example.before());
            String got = run(recipe, oldJar, Map.of(file, example.before())).get(file);
            if (!same(got, wanted)) {
                faults.add("Example " + (n + 1) + " should come out as\n" + wanted + "\nbut came out as\n" + got);
            } else if (!same(run(recipe, newJar, Map.of(file, got)).get(file), got)) {
                faults.add("Example " + (n + 1) + " changed again when the rewrite was run a second time");
            }
            if (example.after() == null) {
                left++;
            } else {
                changed++;
            }
        }
        if (!faults.isEmpty()) {
            throw new Refused(String.join("\n\n", faults));
        }
        return new Proved(changed, left);
    }

    /** Applies a rewrite to every Java file under {@code sources}, writing each to {@code out}. Returns how many changed. */
    int apply(Rewrite rewrite, Path oldJar, Path sources, Path out) throws IOException {
        Map<Path, String> before = read(sources);
        Map<Path, String> after = run(load(rewrite.text()), oldJar, before);
        int changed = 0;
        for (var file : after.entrySet()) {
            Path to = out.resolve(file.getKey());
            Files.createDirectories(to.getParent());
            Files.writeString(to, file.getValue(), StandardCharsets.UTF_8);
            if (!file.getValue().equals(before.get(file.getKey()))) {
                changed++;
            }
        }
        return changed;
    }

    private static boolean same(String one, String other) {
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
                files.put(root.relativize(file), Files.readString(file, StandardCharsets.UTF_8));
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
            Files.writeString(path, file.getValue(), StandardCharsets.UTF_8);
            paths.add(path);
        }
        ExecutionContext context = context();
        List<SourceFile> sources = JavaParser.fromJavaVersion()
                .classpath(List.of(jar))
                .logCompilationWarningsAndErrors(false)
                .build()
                .parse(paths, root, context)
                .toList();
        for (SourceFile source : sources) {
            if (source instanceof ParseError) {
                throw new Refused("Could not read " + source.getSourcePath());
            }
        }
        Map<Path, String> out = new LinkedHashMap<>(files);
        for (Result result : recipe.run(new InMemoryLargeSourceSet(sources), context).getChangeset().getAllResults()) {
            if (result.getBefore() == null || result.getAfter() == null
                    || !result.getBefore().getSourcePath().equals(result.getAfter().getSourcePath())) {
                throw new Refused("Refused: a rewrite may only edit the files it is given");
            }
            out.put(result.getAfter().getSourcePath(), result.getAfter().printAll());
        }
        return out;
    }

    /** What a rewrite runs in: any failure stops it, and anything it asks OpenRewrite to download is refused. */
    static ExecutionContext context() {
        HttpSender nothing = request -> {
            throw new Refused("Refused: a rewrite may not use the network (" + request.getUrl() + ")");
        };
        var context = new InMemoryExecutionContext(error -> {
            throw error instanceof Refused refused ? refused : new Refused("The rewrite failed: " + error);
        });
        HttpSenderExecutionContextView.view(context).setHttpSender(nothing).setLargeFileHttpSender(nothing);
        return context;
    }

    /** A rewrite made only of settings, which names itself with "name:". Anything else is refused. */
    private static Recipe load(String yaml) throws IOException {
        var name = Pattern.compile("(?m)^name:\\s*(\\S+)\\s*$").matcher(yaml);
        if (!name.find()) {
            throw new Refused("The rewrite has no name:");
        }
        Path file = Files.createTempFile("rewrite", ".yml");
        Files.writeString(file, yaml, StandardCharsets.UTF_8);
        Recipe recipe;
        try (var in = Files.newInputStream(file)) {
            recipe = Environment.builder()
                    .scanRuntimeClasspath()
                    .load(new YamlResourceLoader(in, file.toUri(), new Properties()))
                    .build()
                    .activateRecipes(name.group(1));
        } catch (YAMLException notSettings) {
            throw new Refused("Refused: a rewrite is settings only, and this is something else");
        }
        var validated = recipe.validate();
        if (validated.isInvalid()) {
            throw new Refused("The rewrite is not valid: " + validated.failures());
        }
        return recipe;
    }
}

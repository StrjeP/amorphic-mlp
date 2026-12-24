package dev.amorphic.making;

import dev.amorphic.access.Handler;
import dev.amorphic.access.Starter;
import dev.amorphic.access.Starters;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FilledRecipe;
import dev.amorphic.catalogue.RecipeOfParts;
import dev.amorphic.front.Front;
import dev.amorphic.front.FrontCheck;
import dev.amorphic.front.Questions;
import dev.amorphic.front.RestForm;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Tries a recipe that puts something in front of a module. The module is started twice: once by itself, and once behind the
 * front. Both are asked the questions that the module's owner chose, with the samples kept beside them.
 *
 * <p>It runs the module's code here, in this program, even if the front is another program. So it is only for modules that the catalogue has, and that somebody
 * answers for.
 */
public final class FrontTests implements Tests {

    /** How one version of a front is started. */
    @FunctionalInterface
    public interface Layer {
        /** Starts it for this computer only, with the module behind it. */
        Front start(Setup setup) throws IOException;
    }

    /**
     * What to put behind a front, to try it.
     *
     * @param starts  the class that starts the module
     * @param samples the settings that the module's owner keeps for a test
     * @param schema  the text of the schema of the module's request
     * @param form    how that request is asked
     * @param path    where it is asked
     * @param dir     a folder that is deleted after the test
     */
    public record Setup(FilledRecipe recipe, FilledRecipe.Module module, Class<? extends Starter> starts, Map<String, String> samples,
            String schema, RestForm form, String path, Path dir) {
        /** The module, started in this program. */
        public Handler handler() {
            return Starters.start(starts, samples);
        }
    }

    private final Map<Address, Layer> layers;
    private final Function<Address, ClassLoader> builds;
    private final Function<Address, String> schemas;

    /**
     * @param layers  the fronts that can be tried here, each by its exact version
     * @param builds  finds a version's build, which its classes are read from
     * @param schemas the text of a schema in the catalogue
     */
    public FrontTests(Map<Address, Layer> layers, Function<Address, ClassLoader> builds, Function<Address, String> schemas) {
        this.layers = Map.copyOf(layers);
        this.builds = Objects.requireNonNull(builds);
        this.schemas = Objects.requireNonNull(schemas);
    }

    @Override
    public Tested run(FilledRecipe recipe) {
        RecipeOfParts.Front front = recipe.recipe().front();
        if (front == null) {
            return Tested.failed(recipe.recipe().address() + " puts nothing in front of anything, and this can only test one that does");
        }
        Address version = recipe.parts().get(front.part());
        Layer layer = layers.get(version);
        if (layer == null) {
            return Tested.failed(version + " can't be started here, so it can't be tested");
        }
        Path dir = null;
        try {
            dir = Files.createTempDirectory("making");
            return run(recipe, front.work(), layer, dir);
        } catch (IOException | RuntimeException | LinkageError e) {
            return Tested.failed("it couldn't be tested: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        } finally {
            delete(dir);
        }
    }

    private Tested run(FilledRecipe recipe, String part, Layer layer, Path dir) throws IOException {
        FilledRecipe.Module module = recipe.filled().get(part);
        Class<? extends Starter> starts = Starters.find(module.address().toString(), module.starts(),
                builds.apply(module.address()));
        Questions questions = Questions.beside(starts);
        Map<String, String> samples = questions.settings(dir);
        recipe.check(Map.of(part, samples));
        String schema = schemas.apply(module.answers());
        RestForm form = RestForm.of(module.answers(), schema);
        Setup setup = new Setup(recipe, module, starts, samples, schema, form, RestForm.path(module.address()), dir);
        FrontCheck.Result result;
        try (Front running = layer.start(setup)) {
            result = FrontCheck.run(setup.handler(), form, running.url(), questions);
        }
        return new Tested(result.passed(), result.inWords(), result.untold());
    }

    /** Only what was made for this test. */
    private static void delete(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> all = Files.walk(dir)) {
            List<Path> deepestFirst = all.sorted(Comparator.reverseOrder()).toList();
            for (Path p : deepestFirst) {
                Files.delete(p);
            }
        } catch (IOException e) {
            // They are only samples, in the computer's own folder for temporary files.
        }
    }
}

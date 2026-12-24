package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.access.Handler;
import dev.amorphic.access.Starter;
import dev.amorphic.catalogue.FilledRecipe;
import dev.amorphic.front.RestFront;
import dev.amorphic.making.larder.Larder;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The larder is started twice, with the samples its owner chose, and whatever goes wrong means that it didn't pass. */
class FrontTestsTest {

    /** Has no questions beside it, since they are the larder's and in a package of its own. */
    public static final class NoQuestions implements Starter {
        @Override
        public Handler start(Map<String, String> settings) {
            return r -> r;
        }
    }

    @TempDir
    Path dir;

    private FilledRecipe filled(String... changes) throws IOException {
        String larder = Kitchen.larder("1.0");
        String front = Kitchen.FRONT;
        for (int i = 0; i < changes.length; i += 2) {
            assertThat(larder + front).contains(changes[i]);
            larder = larder.replace(changes[i], changes[i + 1]);
            front = front.replace(changes[i], changes[i + 1]);
        }
        return new Kitchen(dir, larder, front).now().recipesOfParts().fill(Kitchen.OVER_REST, Map.of("module", Kitchen.LARDER_1));
    }

    private Tests.Tested tested(FilledRecipe recipe) {
        return new FrontTests(Map.of(Kitchen.REST_LAYER, setup -> RestFront.start(setup.handler(), setup.form(), setup.path(),
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0))), v -> getClass().getClassLoader(),
                s -> "{ \"type\": \"object\", \"properties\": { \"shelf\": { \"type\": \"string\" } } }").run(recipe);
    }

    @Test
    void theLarderPassesAndNothingIsLeftBehind() throws IOException {
        assertThat(tested(filled())).isEqualTo(new Tests.Tested(true, "3 of 3 the same", java.util.Set.of()));
        assertThat(Larder.stockList).hasFileName("stock.json").doesNotExist();
        assertThat(Larder.stockList.getParent()).doesNotExist();
    }

    private void fails(FilledRecipe recipe, String why) {
        Tests.Tested tested = tested(recipe);
        assertThat(tested.passed()).isFalse();
        assertThat(tested.words()).startsWith(why);
    }

    @Test
    void whatCantBeStartedDoesntPass() throws IOException {
        String starts = "dev.amorphic.making.larder.Larder";
        fails(filled(starts, "kitchen.Gone"), "it couldn't be tested: pkg:kitchen/larder@1.0?lang=java starts with kitchen.Gone,"
                + " which isn't in its build");
        fails(filled(starts, "java.lang.String"), "it couldn't be tested: java.lang.String isn't a Starter");
        fails(filled(starts, "dev.amorphic.making.FrontTestsTest$NoQuestions"), "it couldn't be tested:"
                + " dev.amorphic.making.FrontTestsTest$NoQuestions has no questions.yaml beside it");
        fails(filled(starts, "dev.amorphic.access.Starter"), "it couldn't be tested: dev.amorphic.access.Starter has no questions");
    }

    @Test
    void theSamplesHaveToBeWhatTheCatalogueAsksFor() throws IOException {
        fails(filled("stock: The path", "shelves: How many there are., stock: The path"), "it couldn't be tested:"
                + " pkg:kitchen/larder@1.0?lang=java has to be given its shelves (How many there are.)");
        fails(filled("      settings: { stock: The path of the stock list. }\n", ""), "it couldn't be tested: pkg:kitchen/larder@1.0?lang=java has no"
                + " setting called stock");
    }

    @Test
    void aFrontThatNobodyHereCanStartDoesntPass() throws IOException {
        fails(filled("rest-layer@1.0", "rest-layer@2.0"), "pkg:kitchen/rest-layer@2.0?lang=java can't be started here, so it can't be"
                + " tested");
        fails(filled("    front: { part: rest-layer, for: module, asked: rest }\n", ""), "pkg:recipe/over-rest@1.0 puts nothing in"
                + " front of anything");
    }
}

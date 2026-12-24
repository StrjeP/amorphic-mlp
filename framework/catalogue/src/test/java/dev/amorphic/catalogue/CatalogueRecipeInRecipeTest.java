package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** A recipe may need another one, but never itself, however far down (spec 10, section 5). */
class CatalogueRecipeInRecipeTest {

    static String recipe(String version, String... needs) {
        StringBuilder steps = new StringBuilder();
        for (String n : needs) {
            steps.append("""
                            - { name: step%d, capability: "%s", schema: pkg:schema/food@1.0, with: { food: input.food } }
                    """.formatted(steps.length(), n));
        }
        return """
                  - entry: pkg:outcome/%s
                    recipe:
                      input: pkg:schema/food@1.0
                      steps:
                """.formatted(version) + steps;
    }

    static String withdrawn(String version) {
        return """
                  - entry: pkg:outcome/%s
                    lifecycle: { withdrawn: It curdled. }
                """.formatted(version);
    }

    static final String LASAGNE = recipe("lasagne@1.0", "pkg:outcome/bechamel@1.*");

    static Catalogue read(String... changes) {
        return CatalogueLog.parse("changes:\n" + String.join("", changes), Path.of("."), "the kitchen's")
                .fold(Address.parse("pkg:catalogue/kitchen")).catalogue();
    }

    @Test
    void aRecipeSaysWhatItNeedsAndTheCatalogueKeepsIt() {
        assertThat(read(LASAGNE, recipe("bechamel@1.0", "pkg:kitchen/boil")).outcomes().getFirst().steps().getFirst())
                .satisfies(s -> assertThat(s.needsRecipe()).isTrue())
                .satisfies(s -> assertThat(s.capability()).hasToString("pkg:outcome/bechamel@1.*"));
    }

    @Test
    void theOneItNeedsMayBeInAnotherCatalogue() {
        assertThat(read(LASAGNE).outcomes()).hasSize(1);
    }

    @Test
    void aRecipeThatNeedsItselfIsRefusedHoweverFarDown() {
        assertThatThrownBy(() -> read(LASAGNE, recipe("bechamel@1.0", "pkg:outcome/roux"), recipe("roux@1.0", "pkg:outcome/lasagne")))
                .hasMessage("catalogue the kitchen's: a recipe can't need itself, but pkg:outcome/lasagne@1.0 needs"
                        + " pkg:outcome/bechamel@1.0, which needs pkg:outcome/roux@1.0, which needs pkg:outcome/lasagne@1.0");
        assertThatThrownBy(() -> read(recipe("roux@1.0", "pkg:outcome/roux")))
                .hasMessageContaining("pkg:outcome/roux@1.0 needs pkg:outcome/roux@1.0");
    }

    @Test
    void anyVersionThatCouldBeChosenCounts() {
        assertThatThrownBy(() -> read(LASAGNE, recipe("bechamel@1.0", "pkg:kitchen/boil"), recipe("bechamel@1.1", "pkg:outcome/lasagne")))
                .hasMessageContaining("pkg:outcome/bechamel@1.1");
        assertThat(read(LASAGNE, recipe("bechamel@2.0", "pkg:outcome/lasagne")).outcomes()).as("it asks for a 1").hasSize(2);
        assertThat(read(recipe("roux@1.0", "pkg:kitchen/boil"), recipe("roux@1.1", "pkg:outcome/roux@1.0")).outcomes())
                .as("a newer one may start from the older").hasSize(2);
    }

    @Test
    void aWithdrawnOneCountsOnlyIfItIsAskedForExactly() {
        String cheat = recipe("bechamel@1.1", "pkg:outcome/lasagne");
        assertThat(read(cheat, withdrawn("bechamel@1.1"), LASAGNE).outcomes()).hasSize(2);
        assertThatThrownBy(() -> read(cheat, withdrawn("bechamel@1.1"), recipe("lasagne@1.0", "pkg:outcome/bechamel@1.1")))
                .hasMessageContaining("a recipe can't need itself");
    }

    @Test
    void twoDishesMayShareAnIngredient() {
        assertThat(read(recipe("dinner@1.0", "pkg:outcome/lasagne", "pkg:outcome/gratin", "pkg:outcome/bechamel"), LASAGNE,
                recipe("gratin@1.0", "pkg:outcome/bechamel"), recipe("bechamel@1.0", "pkg:kitchen/boil")).outcomes()).hasSize(4);
    }
}

package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A template says how long things of one technology may take to start and to come back (spec 07, section 5). */
class CatalogueTemplateTest {

    static final Address BAKE = Address.parse("pkg:kitchen/bake@1.0");
    static final String OVEN = """
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                placement: { locations: [remote, local] }
            """;
    /** A catalogue whose versions may name their template. */
    static final String MAY_NAME = """
              - entry: pkg:definition/version@1.1
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  template: { schema: pkg:schema/catalogue-template@1.0 }
            """;
    static final String WOOD_OVEN = """
              - entry: pkg:template/wood-oven
                about: { description: An oven that burns wood. }
                starting:
                  quality: [healthy]
                  deadline: { chase: PT1H, give-up: PT2H }
                  unhappy: [hand-to-person]
                coming-back:
                  quality: [healthy]
                  deadline: { chase: PT30M, give-up: PT1H }
                  unhappy: [hand-to-person]
            """;

    @TempDir
    Path dir;

    private CatalogueCopy read(String changes) throws IOException {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, "changes:\n" + changes);
        return CatalogueLog.read(file).fold(Address.parse("pkg:catalogue/kitchen"));
    }

    private static String template(Catalogue catalogue, String runs) {
        return catalogue.template(BAKE, runs).address().toString();
    }

    @Test
    void aVersionGetsTheBuiltInTemplateForWhereItRunsAndTheyDontCountAsChanges() throws IOException {
        CatalogueCopy kitchen = read(OVEN);

        assertThat(kitchen.changeNumber()).isEqualTo("2");
        assertThat(template(kitchen.catalogue(), "remote")).isEqualTo("pkg:template/container-service");
        assertThat(template(kitchen.catalogue(), "local")).isEqualTo("pkg:template/app-module");
        assertThatThrownBy(() -> template(kitchen.catalogue(), "file")).hasMessageContaining("no template for what runs file");
    }

    @Test
    void aVersionMayNameAnotherWhicheverWayItRuns() throws IOException {
        Catalogue kitchen = read(MAY_NAME + WOOD_OVEN + OVEN + "    template: { name: pkg:template/wood-oven }\n").catalogue();

        assertThat(template(kitchen, "remote")).isEqualTo("pkg:template/wood-oven");
        assertThat(template(kitchen, "local")).isEqualTo("pkg:template/wood-oven");
    }

    @Test
    void namingOneThatIsntThereSaysSoWhenItIsWanted() throws IOException {
        Catalogue kitchen = read(MAY_NAME + OVEN + "    template: { name: pkg:template/gas-oven }\n").catalogue();

        assertThatThrownBy(() -> template(kitchen, "remote")).hasMessageContaining("pkg:template/gas-oven, which isn't");
    }

    @Test
    void aCatalogueMayChangeABuiltInTemplate() throws IOException {
        Catalogue kitchen = read(OVEN + """
                  - entry: pkg:template/container-service
                    coming-back: { quality: [healthy], deadline: { chase: PT5M, give-up: PT9M }, unhappy: [tell-owners] }
                """).catalogue();

        Catalogue.Template t = kitchen.template(BAKE, "remote");
        assertThat(t.comingBack().path("deadline").path("give-up").asText()).isEqualTo("PT9M");
        assertThat(t.starting().path("deadline").path("give-up").asText()).isEqualTo("PT3M");
    }

    @Test
    void theListingCarriesThemThereAndBack() throws IOException {
        CatalogueCopy sent = read(OVEN).listing();
        CatalogueCopy got = CatalogueJson.readListing(CatalogueJson.listing(sent).toString());

        assertThat(sent.catalogue().templates()).hasSize(2);
        assertThat(got.catalogue().templates()).isEqualTo(sent.catalogue().templates());
    }

    @Test
    void whatCantBeATemplateIsRefused() {
        assertThatThrownBy(() -> read(WOOD_OVEN.replace("burns wood. }", "burns wood., runs: remote }")))
                .hasMessageContaining("are both for what runs remote");
        assertThatThrownBy(() -> read(WOOD_OVEN.replace("PT2H", "\"19:30\""))).hasMessageContaining("give-up");
        assertThatThrownBy(() -> read(WOOD_OVEN.replaceFirst("hand-to-person", "try-again"))).hasMessageContaining("again");
        assertThatThrownBy(() -> read(WOOD_OVEN.replaceFirst("hand-to-person", "withdraw"))).hasMessageContaining("unhappy");
        assertThatThrownBy(() -> read(WOOD_OVEN.replace("wood-oven", "wood-oven@1.0"))).hasMessageContaining("pkg:template/<name>");
    }
}

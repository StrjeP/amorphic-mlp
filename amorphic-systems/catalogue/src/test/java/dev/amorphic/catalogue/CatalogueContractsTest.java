package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.planner.Action;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Contracts on catalogued versions: any version with one is an action the planner can use. Neutral examples only. */
class CatalogueContractsTest {

    static final Address CATALOGUE = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");

    static final String KITCHEN = """
            capabilities:
              prove:
                kind: capability
                description: Leaves dough to rise.
                versions:
                  - address: pkg:amorphic/prove@1.0?lang=java
                    locations: [local]
                    contract:
                      request: pkg:schema/prove-request@1.0
                      requires: { dough: pkg:schema/dough@1.0 }
                      ensures: { dough: pkg:schema/dough@1.0 is proved }
              greeter:
                kind: capability
                description: Says hello, with no contract written yet.
                versions:
                  - address: pkg:amorphic/greeter@1.0?lang=java
                    locations: [local]
            """;

    /** The kitchen as a store: a log of changes. */
    static final String KITCHEN_LOG = """
            changes:
              - entry: pkg:amorphic/prove
                about: { kind: capability, description: Leaves dough to rise. }
              - entry: pkg:amorphic/prove@1.0?lang=java
                placement: { locations: [local] }
                contract:
                  request: pkg:schema/prove-request@1.0
                  requires: { dough: pkg:schema/dough@1.0 }
                  ensures: { dough: pkg:schema/dough@1.0 is proved }
            """;

    /** A change adding prove 1.1, ensuring {@code ensures}. */
    static String addProve11(String ensures) {
        return "  - entry: pkg:amorphic/prove@1.1?lang=java\n"
                + "    placement: { locations: [local] }\n"
                + "    contract:\n"
                + "      request: pkg:schema/prove-request@1.0\n"
                + "      requires: { dough: pkg:schema/dough@1.0 }\n"
                + "      ensures: { " + ensures + " }\n";
    }

    /** prove 1.1, ensuring {@code ensures} (fields to clauses); an optional extra line (planned, withdrawn) goes after its locations. */
    static String withProve11(String ensures, String extra) {
        String version = "      - address: pkg:amorphic/prove@1.1?lang=java\n"
                + "        locations: [local]\n"
                + extra
                + "        contract:\n"
                + "          request: pkg:schema/prove-request@1.0\n"
                + "          requires: { dough: pkg:schema/dough@1.0 }\n"
                + "          ensures: { " + ensures + " }\n";
        return KITCHEN.replace("  greeter:\n", version + "  greeter:\n");
    }

    static String withProve11(String ensures) {
        return withProve11(ensures, "");
    }

    @TempDir
    Path dir;

    static Catalogue read(String yaml) throws IOException {
        return Catalogue.fromTree(new ObjectMapper(new YAMLFactory()).readTree(yaml), "test");
    }

    @Test
    void aVersionWithAContractIsAnAction() throws IOException {
        Catalogue c = read(KITCHEN);
        assertThat(c.actions()).singleElement().satisfies(a -> {
            assertThat(a.address()).hasToString("pkg:amorphic/prove@1.0?lang=java");
            assertThat(a.contract().request()).hasToString("pkg:schema/prove-request@1.0");
            assertThat(a.contract().ensures()).containsOnlyKeys("dough");
            assertThat(a.contract().ensures().get("dough")).hasToString("pkg:schema/dough@1.0 is proved");
        });
        assertThat(c.find("greeter", Address.parse("pkg:amorphic/greeter@1.0?lang=java")).orElseThrow().action()).isEmpty();
    }

    @Test
    void withdrawnAndPlannedCarryThrough() throws IOException {
        Catalogue c = read(withProve11("dough: pkg:schema/dough@1.0 is proved", "        planned: next week\n"));
        Action planned = c.actions().stream().filter(a -> a.address().toString().contains("1.1")).findFirst().orElseThrow();
        assertThat(planned.isPlanned()).isTrue();
        assertThat(planned.isWithdrawn()).isFalse();
    }

    @Test
    void aFieldNamedTwiceFailsTheLoad() {
        assertThatThrownBy(() -> Catalogue.load(write(KITCHEN_LOG.replace("ensures: { dough: pkg:schema/dough@1.0 is proved }",
                "ensures: { dough: pkg:schema/dough@1.0 is proved, dough: pkg:schema/dough@1.0 is risen }"))))
                .hasMessageContaining("dough");
    }

    Path write(String yaml) throws IOException {
        Path store = dir.resolve("catalogue.yaml");
        Files.writeString(store, yaml);
        return store;
    }

    @Test
    void aBadClauseFailsTheLoad() {
        assertThatThrownBy(() -> read(KITCHEN.replace("requires: { dough: pkg:schema/dough@1.0 }", "requires: { dough: pkg:schema/dough@1.* }")))
                .hasMessageContaining("pkg:schema/dough@1.*");
    }

    @Test
    void aLaterVersionThatEnsuresLessIsRefusedUnlessWithdrawn() throws IOException {
        assertThatThrownBy(() -> read(withProve11("dough: pkg:schema/dough@1.0")))
                .hasMessageContaining("pkg:amorphic/prove@1.1?lang=java cannot stand in for pkg:amorphic/prove@1.0?lang=java")
                .hasMessageContaining("ensures less: dough (pkg:schema/dough@1.0 is proved)");

        String withdrawn = withProve11("dough: pkg:schema/dough@1.0", "        withdrawn: dropped a promise\n");
        assertThat(read(withdrawn).actions()).hasSize(2);
    }

    @Test
    void theWireFormCarriesContracts() throws IOException {
        Files.writeString(dir.resolve("catalogue.yaml"), KITCHEN_LOG);
        try (FileCatalogue served = new FileCatalogue(dir.resolve("catalogue.yaml"), CATALOGUE, Clock.systemUTC(), Runnable::run)) {
            CatalogueCopy listing = served.listing();
            CatalogueCopy back = CatalogueJson.readListing(CatalogueJson.listing(listing).toString());
            assertThat(back.catalogue().contracts()).isEqualTo(listing.catalogue().contracts()).hasSize(1);
            Answer prove = served.lookup(Lookup.tooling(Address.parse("pkg:amorphic/prove@1.*")));
            assertThat(CatalogueJson.readAnswer(CatalogueJson.answer(prove).toString()).entries().contracts())
                    .hasSize(1);
        }
    }

    @Test
    void anEditThatChangesAPublishedContractIsRefused() throws IOException {
        Path store = dir.resolve("catalogue.yaml");
        Files.writeString(store, KITCHEN_LOG);
        try (FileCatalogue served = new FileCatalogue(store, CATALOGUE, Clock.systemUTC(), Runnable::run)) {
            String before = served.current().changeNumber();

            // Neither by a later change...
            Files.writeString(store, KITCHEN_LOG + """
                      - entry: pkg:amorphic/prove@1.0?lang=java
                        contract:
                          request: pkg:schema/prove-request@1.0
                          requires: { dough: pkg:schema/dough@1.0 }
                          ensures: { dough: pkg:schema/dough@1.0 is proved, cloth: pkg:schema/cloth@1.0 }
                    """);
            assertThat(served.check()).isFalse();
            assertThat(served.current().changeNumber()).isEqualTo(before);
            assertThat(served.health().problem()).contains("changes the contract of pkg:amorphic/prove@1.0?lang=java")
                    .contains("publish a new version");

            // ...nor by editing the change that published it.
            Files.writeString(store, KITCHEN_LOG.replace("is proved }", "is proved, cloth: pkg:schema/cloth@1.0 }"));
            assertThat(served.check()).isFalse();
            assertThat(served.health().problem()).contains("change 2 is not as it was");

            // A new version that keeps the contract is how it grows.
            Files.writeString(store, KITCHEN_LOG + addProve11("dough: pkg:schema/dough@1.0 is proved, cloth: pkg:schema/cloth@1.0"));
            assertThat(served.check()).isTrue();
            assertThat(served.current().catalogue().actions()).hasSize(2);
        }
    }
}

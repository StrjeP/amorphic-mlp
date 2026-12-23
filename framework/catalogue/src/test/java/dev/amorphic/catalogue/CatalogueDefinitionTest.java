package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The definition in the catalogue (spec 05, pass 4): definitions and aspect schemas are entries. Neutral examples only. */
class CatalogueDefinitionTest {

    static final Address CATALOGUE = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");
    static final Address GREETER_1_0 = Address.parse("pkg:amorphic/greeter@1.0?lang=java");
    static final Address VERSION_DEFINITION = Address.parse("pkg:definition/version@1.0");

    static final String BASE = """
            changes:
              - entry: pkg:amorphic/greeter
                about: { kind: capability, description: Says hello. }
              - entry: pkg:amorphic/greeter@1.0?lang=java
                placement: { locations: [local] }
            """;

    /** The schema for a new aspect, and the version definition at 1.1 naming it beside the root's aspects. */
    static final String OWNER = """
              - entry: pkg:schema/catalogue-owner@1.0
                content: { file: schemas/owner-1.0.json }
              - entry: pkg:definition/version@1.1
                note: versions may say who looks after them
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  owner: { schema: pkg:schema/catalogue-owner@1.0 }
            """;

    static final String SET_OWNER = """
              - entry: pkg:amorphic/greeter@1.0?lang=java
                owner: { team: front-door }
            """;

    @TempDir
    Path dir;
    Path store;
    FileCatalogue catalogue;

    @BeforeEach
    void store() throws IOException {
        Files.createDirectories(dir.resolve("schemas"));
        Files.writeString(dir.resolve("schemas/owner-1.0.json"), """
                { "$schema": "https://json-schema.org/draft/2020-12/schema", "$id": "pkg:schema/catalogue-owner@1.0",
                  "type": "object", "additionalProperties": false, "required": ["team"],
                  "properties": { "team": { "type": "string" } } }
                """);
        store = dir.resolve("catalogue.yaml");
        Files.writeString(store, BASE);
        catalogue = new FileCatalogue(store, CATALOGUE, Clock.systemUTC(), Runnable::run);
    }

    @AfterEach
    void close() {
        catalogue.close();
    }

    boolean edit(String text) throws IOException {
        Files.writeString(store, text);
        return catalogue.check();
    }

    @Test
    void theRootDescribesItself() {
        assertThatCode(CatalogueLog::checkRoot).doesNotThrowAnyException();
    }

    @Test
    void definitionsAndAspectSchemasAreEntriesLikeAnyOther() {
        Answer definitions = catalogue.lookup(Lookup.tooling(Address.parse("pkg:definition/version")));
        assertThat(definitions.wire()).extracting(Entry::address).containsExactly(VERSION_DEFINITION);
        assertThat(definitions.aspect(VERSION_DEFINITION, Aspects.ASPECTS).orElseThrow().fieldNames())
                .toIterable().containsExactly("placement", "access", "contract", "visibility", "lifecycle");
        assertThat(catalogue.schema(Address.parse("pkg:schema/catalogue-placement@1.*")).chosen().orElseThrow().text())
                .contains("Where a version may run");
        // The root comes before the log: it has no change number, and the version counts only the log.
        assertThat(catalogue.current().changeNumber()).isEqualTo("2");
    }

    @Test
    void aBodyItsSchemaRefusesIsRefused() throws IOException {
        assertThat(edit(BASE + """
                  - entry: pkg:amorphic/greeter@1.0?lang=java
                    placement: { locations: [moon] }
                """)).isFalse();
        assertThat(catalogue.health().problem()).contains("change 3")
                .contains("its placement doesn't follow pkg:schema/catalogue-placement@1.0");

        assertThat(edit(BASE + """
                  - entry: pkg:amorphic/greeter
                    about: { kind: gadget }
                """)).isFalse();
        assertThat(catalogue.health().problem()).contains("its about doesn't follow");
    }

    @Test
    void anAspectTheDefinitionDoesNotNameIsRefusedUntilADefinitionNamesIt() throws IOException {
        assertThat(edit(BASE + SET_OWNER)).isFalse();
        assertThat(catalogue.health().problem()).contains("a version has no aspect 'owner'")
                .contains("its definition, " + VERSION_DEFINITION);

        // Adding the aspect is a change to the catalogue, not to code: a schema, and a new version of the definition.
        assertThat(edit(BASE + OWNER + SET_OWNER)).isTrue();
        assertThat(catalogue.current().changeNumber()).isEqualTo("5");
        Answer a = catalogue.lookup(Lookup.tooling(GREETER_1_0, "owner"));
        assertThat(a.aspect(GREETER_1_0, "owner").orElseThrow().get("team").asText()).isEqualTo("front-door");
        assertThat(a.wire().get(1).aspects().get("owner").schema()).hasToString("pkg:schema/catalogue-owner@1.0");
        // Readers that don't know the aspect pass over it.
        assertThat(catalogue.entry(GREETER_1_0).orElseThrow().allows("local")).isTrue();

        // And the new aspect's body is checked against its schema like any other.
        assertThat(edit(BASE + OWNER + SET_OWNER + """
                  - entry: pkg:amorphic/greeter@1.0?lang=java
                    owner: { name: someone }
                """)).isFalse();
        assertThat(catalogue.health().problem()).contains("its owner doesn't follow pkg:schema/catalogue-owner@1.0");
    }

    @Test
    void aLaterDefinitionKeepsEveryAspectOfTheEarlierOnes() throws IOException {
        assertThat(edit(BASE + OWNER.replace("      contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }\n",
                ""))).isFalse();
        assertThat(catalogue.health().problem()).contains("pkg:definition/version@1.1 drops or changes the aspect 'contract'");

        assertThat(edit(BASE + OWNER.replace("pkg:definition/version@1.1", "pkg:definition/version@2.0"))).isFalse();
        assertThat(catalogue.health().problem()).contains("a new major of the version definition").contains("lenses");

        assertThat(edit(BASE + OWNER.replace("""
                  - entry: pkg:schema/catalogue-owner@1.0
                    content: { file: schemas/owner-1.0.json }
                """, ""))).isFalse();
        assertThat(catalogue.health().problem()).contains("schema pkg:schema/catalogue-owner@1.0 is not in the catalogue");
    }

    @Test
    void aDefinitionIsFixedOnceGiven() throws IOException {
        assertThat(edit(BASE + """
                  - entry: pkg:definition/version@1.0
                    aspects:
                      placement: { schema: pkg:schema/catalogue-placement@1.0 }
                """)).isFalse();
        assertThat(catalogue.health().problem()).contains("changes the aspects of pkg:definition/version@1.0");

        assertThat(edit(BASE + """
                  - entry: pkg:definition/gadget@1.0
                    aspects:
                      about: { schema: pkg:schema/catalogue-capability-about@1.0 }
                """)).isFalse();
        assertThat(catalogue.health().problem()).contains("'gadget', which is not a kind of entry");
    }
}

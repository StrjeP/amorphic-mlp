package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Outcomes that deliver: the root's outcome definition at 1.2 has {@code expectation} and {@code delivers}, and a location
 * is an entry of its own. Neutral examples: dinner, on the table.
 */
class CatalogueDeliversTest {

    static final Address CATALOGUE = Address.parse("pkg:catalogue/kitchen");
    static final Address TABLE = Address.parse("pkg:location/table");
    static final Address DINNER = Address.parse("pkg:outcome/dinner@1.0");

    @TempDir
    Path dir;

    CatalogueCopy read(String changes) throws IOException {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, "changes:\n" + changes);
        return CatalogueLog.read(file).fold(CATALOGUE);
    }

    static final String TABLE_ENTRY = """
              - entry: pkg:location/table
                about: { description: Where dinner is served., owner: kitchen, environments: [live, shadow] }
            """;

    @Test
    void anOutcomeSaysWhereItLandsAndWhatItIsExpectedToBe() throws IOException {
        CatalogueCopy copy = read(TABLE_ENTRY + """
                  - entry: pkg:outcome/dinner@1.0
                    about: { description: Dinner. }
                    delivers: { location: pkg:location/table }
                    expectation:
                      quality: [cooked]
                      deadline: { chase: "18:45", give-up: "19:30" }
                      happy: [deliver]
                      unhappy: [tell-owners, fall-back]
                """);

        Entry table = copy.entries().stream().filter(e -> e.address().equals(TABLE)).findFirst().orElseThrow();
        assertThat(table.sort()).isEqualTo(Aspects.Sort.LOCATION);
        Entry dinner = copy.entries().stream().filter(e -> e.address().equals(DINNER)).findFirst().orElseThrow();
        assertThat(dinner.aspects().get("delivers").body().path("location").asText()).isEqualTo(TABLE.toString());
        assertThat(dinner.aspects().get("expectation").body().path("deadline").path("give-up").asText())
                .isEqualTo("19:30");
    }

    @Test
    void anOutcomeVersionCanBeWithdrawnWithItsReason() throws IOException {
        CatalogueCopy copy = read("""
                  - entry: pkg:outcome/dinner@1.0
                    recipe:
                      input: pkg:schema/order@1.0
                      steps: [ { name: cook, capability: pkg:amorphic/cook, schema: pkg:schema/order@1.0 } ]
                  - entry: pkg:outcome/dinner@1.0
                    lifecycle: { withdrawn: "Late on two evenings running." }
                """);

        assertThat(copy.catalogue().outcomes()).singleElement().satisfies(r -> {
            assertThat(r.isWithdrawn()).isTrue();
            assertThat(r.withdrawn()).isEqualTo("Late on two evenings running.");
        });
    }

    @Test
    void aLocationCanBeRetiredWithItsReason() throws IOException {
        CatalogueCopy copy = read(TABLE_ENTRY + """
                  - entry: pkg:location/table
                    lifecycle: { withdrawn: "Retired: dinner is served in the garden now." }
                """);

        Entry table = copy.entries().stream().filter(e -> e.address().equals(TABLE)).findFirst().orElseThrow();
        assertThat(table.aspects().get("lifecycle").body().path("withdrawn").asText()).startsWith("Retired");
    }

    @Test
    void anExpectationSaysHowLongItsRecipeIsHeldAsTheFallback() throws IOException {
        CatalogueCopy copy = read(TABLE_ENTRY + """
                  - entry: pkg:outcome/dinner@1.0
                    expectation:
                      deadline: { chase: "18:45", give-up: "19:30" }
                      fallback: { daily: { clean: 3, ceiling: 10 }, weekly: { clean: 1, ceiling: 2 } }
                """);

        Entry dinner = copy.entries().stream().filter(e -> e.address().equals(DINNER)).findFirst().orElseThrow();
        assertThat(dinner.aspects().get("expectation").body().path("fallback").path("weekly").path("clean").asInt())
                .isEqualTo(1);
        assertThatThrownBy(() -> read(TABLE_ENTRY + """
                  - entry: pkg:outcome/dinner@1.0
                    expectation: { fallback: { fortnightly: { clean: 1, ceiling: 2 } } }
                """)).hasMessageContaining("expectation");
    }

    @Test
    void aVersionSaysWhereItIsMeantToDiffer() throws IOException {
        CatalogueCopy copy = read(TABLE_ENTRY + """
                  - entry: pkg:outcome/dinner@1.1
                    differs: { description: "Tap water is free.", columns: [total], rule: "drink = tap" }
                """);

        Entry dinner = copy.entries().stream().filter(e -> e.address().toString().equals("pkg:outcome/dinner@1.1"))
                .findFirst().orElseThrow();
        assertThat(dinner.aspects().get("differs").body().path("rule").asText()).isEqualTo("drink = tap");
        assertThatThrownBy(() -> read("""
                  - entry: pkg:outcome/dinner@1.1
                    differs: { columns: [total] }
                """)).hasMessageContaining("differs");
    }

    @Test
    void anExpectationKeepsToItsSchema() {
        assertThatThrownBy(() -> read(TABLE_ENTRY + """
                  - entry: pkg:outcome/dinner@1.0
                    expectation: { deadline: { chase: "6pm", give-up: "19:30" }, unhappy: [panic] }
                """)).hasMessageContaining("expectation");
        assertThatThrownBy(() -> read("""
                  - entry: pkg:location/table@1.0
                    about: { environments: [live] }
                """)).hasMessageContaining("pkg:location/<name>");
    }
}

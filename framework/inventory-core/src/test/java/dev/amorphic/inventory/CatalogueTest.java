package dev.amorphic.inventory;

import dev.amorphic.catalogue.Catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

/** The real catalogue in demos/pricing/run must load and say what the demo relies on. */
class CatalogueTest {

    final Catalogue catalogue = later();

    /** As it is from step 1b on, with what the story adds to it as it goes. */
    static Catalogue later() {
        Path run = Path.of("../../demos/pricing/run");
        try {
            return dev.amorphic.catalogue.CatalogueLog.parse(String.join("\n",
                    java.nio.file.Files.readString(run.resolve("catalogue.yaml")),
                    java.nio.file.Files.readString(run.resolve("changes/spec-1.1.yaml")),
                    java.nio.file.Files.readString(run.resolve("changes/java-1.1.yaml"))), run, "the demo's, later")
                    .fold(Address.parse("pkg:catalogue/published")).catalogue();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void listsEveryPricingCalcVersion() {
        assertThat(catalogue.versions("pricing-calc")).extracting(v -> v.address().toString()).containsExactly(
                "pkg:amorphic/pricing-calc@1.0?lang=python",
                "pkg:amorphic/pricing-calc@1.0?lang=java",
                "pkg:amorphic/pricing-calc@1.1?lang=java");
    }

    @Test
    void listsTheToolingAndWhereItMayRun() {
        assertThat(catalogue.kind("pricing-calc")).isEqualTo("capability");
        for (String tool : new String[] {"catalogue", "inventory", "governor"}) {
            assertThat(catalogue.kind(tool)).as(tool).isEqualTo("tooling");
        }
        // The catalogue's old address, from when it was only a file, is withdrawn, not removed: append only.
        assertThat(catalogue.versions("catalogue")).extracting(v -> v.address().toString(), v -> v.isWithdrawn())
                .containsExactly(org.assertj.core.groups.Tuple.tuple("pkg:amorphic/catalogue@1.0?lang=yaml", true),
                        org.assertj.core.groups.Tuple.tuple(Tooling.CATALOGUE_ADDRESS.toString(), false));
        // All three may run in-process in the app or as their own service, at the service URL the table uses.
        for (String tool : new String[] {"catalogue", "inventory", "governor"}) {
            var v = catalogue.find(tool, tool.equals("catalogue") ? Tooling.CATALOGUE_ADDRESS
                    : catalogue.versions(tool).get(0).address()).orElseThrow();
            assertThat(v.isPlanned()).as(tool).isFalse();
            assertThat(v.allows("local")).as(tool).isTrue();
            assertThat(v.allows("remote")).as(tool).isTrue();
            assertThat(v.service().url()).as(tool).isEqualTo("http://" + tool + ":8080");
        }
    }

    @Test
    void twoPointZeroIsWithdrawnAndOnlyTwoPointOneMayRunLocally() {
        var java10 = catalogue.find("pricing-calc", Address.parse("pkg:amorphic/pricing-calc@1.0?lang=java")).orElseThrow();
        var java11 = catalogue.find("pricing-calc", Address.parse("pkg:amorphic/pricing-calc@1.1?lang=java")).orElseThrow();
        var py10 = catalogue.find("pricing-calc", Address.parse("pkg:amorphic/pricing-calc@1.0?lang=python")).orElseThrow();
        assertThat(java10.isWithdrawn()).isTrue();
        assertThat(java11.isWithdrawn()).isFalse();
        assertThat(java11.allows("local")).isTrue();
        assertThat(py10.allows("local")).isFalse();
    }

    @Test
    void resolvesTheNewestVersionThatIsNotWithdrawn() {
        assertThat(catalogue.resolve(Address.parse("pkg:amorphic/pricing-calc@*")).chosen().orElseThrow().address())
                .hasToString("pkg:amorphic/pricing-calc@1.1?lang=java");
        // Java 1.0 is withdrawn: a pinned request still finds it, with a warning.
        var pinned = (Resolution.Resolved<Catalogue.Version>) catalogue.resolve(
                Address.parse("pkg:amorphic/pricing-calc@1.0?lang=java"));
        assertThat(pinned.warnings()).singleElement().asString().contains("withdrawn");
        assertThat(catalogue.resolve(Address.parse("pkg:amorphic/pricing-calc@3.*")))
                .isInstanceOfSatisfying(Resolution.NoMatch.class, n -> assertThat(n.reason())
                        .startsWith("nothing matches pkg:amorphic/pricing-calc@3.*; available: "));
    }

    @Test
    void askedForOnePointZeroTheOneThatMayBeUsedIsChosenWithAWarning() {
        var r = (Resolution.Resolved<Catalogue.Version>) catalogue.resolve(Address.parse("pkg:amorphic/pricing-calc@1.0"));
        assertThat(r.candidate().address()).hasToString("pkg:amorphic/pricing-calc@1.0?lang=python");
        assertThat(r.warnings()).singleElement().asString().contains("deprecated").contains("Use version 1.1 instead.");
    }

    @Test
    void aBadAddressFailsTheLoad(@TempDir Path dir) throws Exception {
        Path bad = dir.resolve("catalogue.yaml");
        Files.writeString(bad, """
                changes:
                  - entry: pkg:amorphic/thing
                    about: { kind: capability }
                  - entry: pkg:amorphic/thing@one?lang=java
                    placement: { locations: [remote] }
                """);
        assertThatThrownBy(() -> Catalogue.load(bad)).hasMessageContaining("catalogue " + bad + ", change 2")
                .hasMessageContaining("'pkg:amorphic/thing@one?lang=java' is not a valid address");
    }
}

package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A version may be callable in more ways than one: its access is the usual way, and the others are beside it. */
class CatalogueOtherWaysTest {

    static final Address BAKE = Address.parse("pkg:kitchen/bake@1.0");
    /** A catalogue whose versions may say their other ways. */
    static final String MAY_SAY = """
            changes:
              - entry: pkg:definition/version@1.1
                aspects:
                  placement: { schema: pkg:schema/catalogue-placement@1.0 }
                  access: { schema: pkg:schema/catalogue-access@1.0 }
                  contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                  visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                  lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                  other-ways: { schema: pkg:schema/catalogue-other-ways@1.0 }
            """;
    static final String OVEN = """
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                placement: { locations: [remote] }
            """;
    static final String ENVELOPE = "    access: { via: envelope }\n";
    static final String HATCH = "{ via: adapter, adapter: { method: GET, path: /bake, query: { minutes: for },"
            + " reply: { loaf: loaf }, schema: pkg:schema/bake-reply@1.0 } }";
    static final String BY_HATCH = "    other-ways: { ways: [ " + HATCH + " ] }\n";

    private static CatalogueCopy read(String log) {
        return CatalogueLog.parse(log, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen"));
    }

    private static Catalogue.Version bake(Catalogue catalogue) {
        return catalogue.versions("bake").stream().filter(v -> v.address().equals(BAKE)).findFirst().orElseThrow();
    }

    private static List<String> speaks(Catalogue.Version version) {
        return version.everyWay().stream().map(Catalogue.Access::speaks).toList();
    }

    @Test
    void everyWayIsKnownWithTheUsualOneFirst() {
        Catalogue.Version bake = bake(read(MAY_SAY + OVEN + ENVELOPE + BY_HATCH).catalogue());

        assertThat(speaks(bake)).containsExactly("envelope", "rest");
        assertThat(bake.access().via()).isEqualTo("envelope");
        assertThat(bake.otherWays().getFirst().adapter().path()).isEqualTo("/bake");
    }

    @Test
    void aVersionWithOnlyItsAccessHasOneWayAndOneThatSaysNothingHasNone() {
        assertThat(speaks(bake(read("changes:\n" + OVEN + ENVELOPE).catalogue()))).containsExactly("envelope");
        assertThat(speaks(bake(read("changes:\n" + OVEN + "    access: " + HATCH + "\n").catalogue())))
                .containsExactly("rest");
        assertThat(speaks(bake(read("changes:\n" + OVEN).catalogue()))).isEmpty();
    }

    @Test
    void theyTravelInAnAnswerAndInTheListing() {
        CatalogueCopy sent = read(MAY_SAY + OVEN + ENVELOPE + BY_HATCH);

        Catalogue listed = CatalogueJson.readListing(CatalogueJson.listing(sent.listing()).toString()).catalogue();
        assertThat(bake(listed)).isEqualTo(bake(sent.catalogue()));
    }

    @Test
    void askingForOneAspectLeavesTheOthersOut() {
        CatalogueCopy sent = read(MAY_SAY + OVEN + ENVELOPE + BY_HATCH);
        Entry whole = sent.entries().stream().filter(e -> e.address().equals(BAKE)).findFirst().orElseThrow();

        for (String only : Set.of(Aspects.ACCESS, Aspects.OTHER_WAYS)) {
            Entry cut = new Entry(BAKE, java.util.Map.of(only, whole.aspects().get(only)));
            assertThat(speaks(bake(Entries.catalogue(List.of(cut), null, "an answer"))))
                    .containsExactly(only.equals(Aspects.ACCESS) ? "envelope" : "rest");
        }
    }

    @Test
    void whatMakesNoSenseIsRefused() {
        assertThatThrownBy(() -> read("changes:\n" + OVEN + ENVELOPE + BY_HATCH)).hasMessageContaining("has no aspect 'other-ways'");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + BY_HATCH)).hasMessageContaining("no access saying the usual one");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + "    access: " + HATCH + "\n" + BY_HATCH))
                .hasMessageContaining("gives its access again");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + ENVELOPE + "    other-ways: { ways: [] }\n"))
                .hasMessageContaining("doesn't follow pkg:schema/catalogue-other-ways@1.0");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + ENVELOPE + "    other-ways: { ways: [ " + HATCH + ", " + HATCH + " ] }\n"))
                .hasMessageContaining("doesn't follow pkg:schema/catalogue-other-ways@1.0");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + ENVELOPE + "    other-ways: { ways: [ { via: pigeon } ] }\n"))
                .hasMessageContaining("doesn't follow pkg:schema/catalogue-other-ways@1.0");
        assertThatThrownBy(() -> read(MAY_SAY + OVEN + ENVELOPE + "    other-ways: { ways: [ { via: adapter } ] }\n"))
                .hasMessageContaining("doesn't follow pkg:schema/catalogue-other-ways@1.0");
    }

    @Test
    void anotherWayCanBeAddedLater() {
        String later = MAY_SAY + OVEN + ENVELOPE + "  - entry: pkg:kitchen/bake@1.0\n    note: The hatch is open.\n" + BY_HATCH;
        assertThat(speaks(bake(read(later).catalogue()))).containsExactly("envelope", "rest");
    }
}

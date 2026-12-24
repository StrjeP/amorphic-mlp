package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Places are specified in the catalogue, and each kind of place says how its address is read (spec 10, section 8). */
class CataloguePlaceTest {

    /** A restaurant's kinds of place: a kitchen is in a region, and a station is a part of a kitchen kept for one job. */
    static final String KINDS = """
              - entry: pkg:definition/place.country@1.0
                place: { description: A country., close: false }
              - entry: pkg:definition/place.restaurant.kitchen@1.0
                place: { description: One kitchen., inside: { region: place.region }, close: true }
              - entry: pkg:definition/place.restaurant.station@1.0
                place:
                  description: "A part of a kitchen, kept for one job."
                  inside: { region: place.region, kitchen: place.restaurant.kitchen }
                  close: false
            """;
    /** Both cities have a kitchen called main, and each of those has a pastry station. */
    static final String RESTAURANT = KINDS + """
              - entry: pkg:place.country/france
                about: { description: France. }
              - entry: pkg:place.region/paris
                about: { description: Our region in France., owner: head-office }
                inside: { places: [pkg:place.country/france] }
              - entry: pkg:place.region/london
                about: { description: Our region in England. }
              - entry: pkg:place.restaurant.kitchen/main?region=paris
                about: { description: The first kitchen., owner: chef-paris, platform: head-chef }
              - entry: pkg:place.restaurant.kitchen/main?region=london
                about: { description: The second kitchen., owner: chef-london }
              - entry: pkg:place.restaurant.station/pastry?kitchen=main&region=paris
                about: { description: Where the tarts are made. }
              - entry: pkg:place.restaurant.station/pastry?kitchen=main&region=london
                about: { description: Where the scones are made. }
              - entry: pkg:place.computer/till
                about: { description: The till at the front of the Paris restaurant. }
                inside: { places: [pkg:place.region/paris] }
            """;
    static final Address PARIS = Address.parse("pkg:place.region/paris");
    static final Address PASTRY_PARIS = Address.parse("pkg:place.restaurant.station/pastry?kitchen=main&region=paris");
    static final Address PASTRY_LONDON = Address.parse("pkg:place.restaurant.station/pastry?kitchen=main&region=london");

    @TempDir
    Path dir;

    private CatalogueCopy read(String changes) throws IOException {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, "changes:\n" + changes);
        return CatalogueLog.read(file).fold(Address.parse("pkg:catalogue/kitchen"));
    }

    private Places restaurant() throws IOException {
        return Places.of(read(RESTAURANT).entries());
    }

    private void refused(String changes, String... why) {
        assertThatThrownBy(() -> read(changes)).hasMessageContainingAll(why);
    }

    private static List<String> names(List<Entry> places) {
        return places.stream().map(e -> e.address().toString()).toList();
    }

    @Test
    void twoStationsOfTheSameNameAreNeverMixedUp() throws IOException {
        Places places = restaurant();

        assertThat(places.around(PASTRY_PARIS)).extracting(Address::toString).containsExactlyInAnyOrder(
                "pkg:place.restaurant.kitchen/main?region=paris", "pkg:place.region/paris", "pkg:place.country/france");
        assertThat(places.around(PASTRY_LONDON)).extracting(Address::toString).containsExactlyInAnyOrder(
                "pkg:place.restaurant.kitchen/main?region=london", "pkg:place.region/london");
        assertThat(names(places.in(Address.parse("pkg:place.restaurant.kitchen/main?region=paris"))))
                .containsExactly(PASTRY_PARIS.toString());
    }

    @Test
    void theOrderOfAnAddresssPartsMakesNoDifference() throws IOException {
        assertThat(restaurant().around(Address.parse("pkg:place.restaurant.station/pastry?region=paris&kitchen=main")))
                .isEqualTo(restaurant().around(PASTRY_PARIS));
    }

    @Test
    void everythingInParisIsFoundWhetherItsAddressSaysSoOrNot() throws IOException {
        List<String> inParis = List.of("pkg:place.restaurant.kitchen/main?region=paris", PASTRY_PARIS.toString(),
                "pkg:place.computer/till");

        assertThat(names(restaurant().in(PARIS))).isEqualTo(inParis);
        assertThat(names(restaurant().matching(Address.parse("pkg:place/*?region=paris")))).isEqualTo(inParis);
    }

    @Test
    void whatIsInFranceIsWorkedOutFromParisSayingSoOnce() throws IOException {
        assertThat(names(restaurant().in(Address.parse("pkg:place.country/france")))).containsExactly(PARIS.toString(),
                "pkg:place.restaurant.kitchen/main?region=paris", PASTRY_PARIS.toString(), "pkg:place.computer/till");
    }

    @Test
    void aKitchenCalledParisIsntInParis() throws IOException {
        Places places = Places.of(read(RESTAURANT + place("pkg:place.restaurant.kitchen/paris?region=london")
                + place("pkg:place.restaurant.station/grill?kitchen=paris&region=london")).entries());

        assertThat(names(places.matching(Address.parse("pkg:place/*?region=paris")))).hasSize(3)
                .noneMatch(p -> p.contains("london"));
        assertThat(names(places.matching(Address.parse("pkg:place/*?kitchen=paris"))))
                .containsExactly("pkg:place.restaurant.station/grill?kitchen=paris&region=london");
    }

    @Test
    void aSearchCanLeaveOutAnyPartOfTheAddress() throws IOException {
        Places places = restaurant();

        assertThat(names(places.matching(Address.parse("pkg:place.restaurant.station/pastry"))))
                .containsExactly(PASTRY_PARIS.toString(), PASTRY_LONDON.toString());
        assertThat(names(places.matching(Address.parse("pkg:place.restaurant/*?region=london")))).containsExactly(
                "pkg:place.restaurant.kitchen/main?region=london", PASTRY_LONDON.toString());
        assertThat(places.matching(Address.parse("pkg:place/*"))).hasSize(8);
        assertThat(places.matching(Address.parse("pkg:place.zone/*"))).isEmpty();
        assertThat(places.matching(Address.parse("pkg:place/*?region=rome"))).isEmpty();
    }

    @Test
    void aSearchForSomethingNobodyHasDescribedIsRefusedAndNotAnsweredWithNothing() throws IOException {
        Places places = restaurant();

        assertThatThrownBy(() -> places.matching(Address.parse("pkg:place/*?county=kent")))
                .hasMessage("no kind of place is known by its county; they are known by kitchen, region");
        assertThatThrownBy(() -> places.matching(Address.parse("pkg:place.rest/*")))
                .hasMessageStartingWith("nobody has said what a place.rest is; the kinds of place are place.computer, ");
        assertThatThrownBy(() -> places.matching(Address.parse("pkg:kitchen/*"))).hasMessageContaining("isn't a search for places");
        assertThatThrownBy(() -> places.matching(Address.parse("pkg:place.region/paris@1.0")))
                .hasMessageContaining("isn't a search for places");
        assertThatThrownBy(() -> places.in(Address.parse("pkg:place.region/*"))).hasMessageContaining("is a search for places");
        assertThatThrownBy(() -> places.in(Address.parse("pkg:kitchen/oven"))).hasMessage("pkg:kitchen/oven isn't a place");
    }

    @Test
    void aPlaceNobodySpecifiedCanStillBeRead() throws IOException {
        Places places = restaurant();
        Address grill = Address.parse("pkg:place.restaurant.station/grill?kitchen=roof&region=paris");

        assertThat(places.around(grill)).extracting(Address::toString).containsExactlyInAnyOrder(
                "pkg:place.restaurant.kitchen/roof?region=paris", "pkg:place.region/paris", "pkg:place.country/france");
        assertThat(places.specified()).extracting(Entry::address).doesNotContain(grill);
    }

    @Test
    void anAddressSaysExactlyWhatItsKindNeeds() {
        refused(KINDS + place("pkg:place.restaurant.station/pastry?kitchen=main"),
                "could be more than one place", "it doesn't say its region");
        refused(KINDS + place("pkg:place.restaurant.station/pastry"), "it doesn't say its kitchen or region");
        refused(KINDS + place("pkg:place.region/paris?country=france"),
                "says its country, which isn't part of the address of a place.region", "names nothing", "'inside' instead");
        refused(KINDS + place("pkg:place.restaurant.kitchen/main?country=france&region=paris"),
                "says its country, ", "names region");
        refused(KINDS + place("pkg:place.region/*"), "is a search for places");
        refused(KINDS + place("pkg:place.region/paris@1.0"), "a place has no version");
        refused(place("pkg:place/paris"), "doesn't say what kind of place it is");
        refused(place("pkg:place.restaurant.kitchen/main?region=paris"),
                "nobody has said what a place.restaurant.kitchen is", "pkg:definition/place.restaurant.kitchen@1.0 first");
    }

    @Test
    void whatAnEntrySaysItIsInsideHasToBeAPlaceToo() {
        String till = place("pkg:place.computer/till");
        refused(till + "    inside: { places: [pkg:place.zone/paris-1] }\n", "change 1 (pkg:place.computer/till)",
                "pkg:place.zone/paris-1 could be more than one place");
        refused(till + "    inside: { places: [pkg:place.city/paris] }\n", "nobody has said what a place.city is");
        refused(till + "    inside: { places: [pkg:kitchen/oven] }\n", "its inside doesn't follow");
    }

    @Test
    void aPlaceCantBeInsideItselfHoweverFarRound() {
        refused(place("pkg:place.region/paris") + "    inside: { places: [pkg:place.region/paris] }\n",
                "a place can't be inside itself, but pkg:place.region/paris is");
        refused(place("pkg:place.region/paris") + "    inside: { places: [pkg:place.region/france] }\n"
                + place("pkg:place.region/france") + "    inside: { places: [pkg:place.region/paris] }\n",
                "a place can't be inside itself");
        refused(place("pkg:place.region/paris") + "    inside: { places: [\"pkg:place.zone/a?region=paris\"] }\n",
                "a place can't be inside itself");
    }

    @Test
    void aClusterMayBeInsideSeveralZones() throws IOException {
        Places places = Places.of(read("""
                  - entry: pkg:definition/place.kubernetes.cluster@1.0
                    place: { description: Computers run as one., inside: { region: place.region }, close: false }
                  - entry: pkg:definition/place.kubernetes.namespace@1.0
                    place:
                      description: "A part of a cluster, kept for one team or purpose."
                      inside: { region: place.region, cluster: place.kubernetes.cluster }
                      close: false
                  - entry: pkg:place.kubernetes.cluster/main?region=paris
                    about: { description: Our cluster in Paris., owner: platform-team, platform: kubernetes }
                    inside: { places: ["pkg:place.zone/paris-1?region=paris", "pkg:place.zone/paris-2?region=paris"] }
                """).entries());

        assertThat(places.around(Address.parse("pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris")))
                .extracting(Address::toString).containsExactlyInAnyOrder("pkg:place.kubernetes.cluster/main?region=paris",
                        "pkg:place.region/paris", "pkg:place.zone/paris-1?region=paris", "pkg:place.zone/paris-2?region=paris");
        assertThat(names(places.matching(Address.parse("pkg:place/*?region=paris"))))
                .containsExactly("pkg:place.kubernetes.cluster/main?region=paris");
    }

    /** Something in a cluster is in one of its zones, and the cluster doesn't say which. */
    @Test
    void whatIsInAPlaceThatCoversTwoOthersIsSurelyInNeither() throws IOException {
        Places places = Places.of(read(RESTAURANT + """
                  - entry: pkg:place.region/europe
                    about: { description: All of it. }
                  - entry: pkg:definition/place.row@1.0
                    place: { description: Kitchens run as one., close: false }
                  - entry: pkg:place.zone/left?region=paris
                    about: { description: One side of the river. }
                  - entry: pkg:place.zone/right?region=paris
                    about: { description: The other. }
                  - entry: pkg:place.row/long
                    about: { description: On both sides. }
                    inside: { places: ["pkg:place.zone/left?region=paris", "pkg:place.zone/right?region=paris"] }
                  - entry: pkg:place.row/wide
                    about: { description: In two cities. }
                    inside: { places: [pkg:place.region/paris, pkg:place.region/london] }
                  - entry: pkg:place.row/short
                    about: { description: "In Paris. That is in Europe, and it says so as well." }
                    inside: { places: [pkg:place.region/paris, pkg:place.region/europe] }
                  - entry: pkg:place.region/paris
                    inside: { places: [pkg:place.country/france, pkg:place.region/europe] }
                """).entries());

        assertThat(sure(places, "pkg:place.row/long")).containsExactlyInAnyOrder("pkg:place.row/long", "pkg:place.region/paris",
                "pkg:place.country/france", "pkg:place.region/europe");
        // What was worked out before is in the list as well, as an inventory has it.
        assertThat(sure(places, "pkg:place.row/long", "pkg:place.zone/left?region=paris", "pkg:place.zone/right?region=paris"))
                .hasSize(4).doesNotContain("pkg:place.zone/left?region=paris");
        assertThat(sure(places, "pkg:place.row/wide")).containsExactly("pkg:place.row/wide");
        assertThat(sure(places, "pkg:place.row/short")).contains("pkg:place.region/paris", "pkg:place.region/europe",
                "pkg:place.country/france");
        // It can be in two at once if somebody says so of the thing itself.
        assertThat(sure(places, "pkg:place.row/short", "pkg:place.row/wide")).contains("pkg:place.row/short", "pkg:place.row/wide");
        assertThat(sure(places, "pkg:place.nobody.said/what", "pkg:place.computer/till")).contains("pkg:place.region/paris")
                .doesNotContain("pkg:place.nobody.said/what");
    }

    /** One catalogue refuses a place that is inside itself. Two that are read together may still make one between them. */
    @Test
    void twoCataloguesThatPutEachPlaceInTheOtherDontGoRoundForEver() throws IOException {
        List<Entry> both = new java.util.ArrayList<>(read("""
                  - entry: pkg:place.computer/a
                    about: { description: One. }
                    inside: { places: [pkg:place.computer/b] }
                """).entries());
        both.addAll(read("""
                  - entry: pkg:place.computer/b
                    about: { description: The other. }
                    inside: { places: [pkg:place.computer/a] }
                """).entries());
        both.addAll(CatalogueLog.ROOT.values());

        assertThat(sure(Places.of(both), "pkg:place.computer/a")).contains("pkg:place.computer/a");
    }

    private static List<String> sure(Places places, String... in) {
        return places.sure(java.util.Arrays.stream(in).map(Address::parse).toList()).stream().map(Address::toString).toList();
    }

    @Test
    void aKindSaysWhetherSharingOneMeansBeingClose() throws IOException {
        Places places = restaurant();

        assertThat(places.check(PARIS).close()).isTrue();
        assertThat(places.check(PASTRY_PARIS).close()).isFalse();
        assertThat(places.kind("place.zone")).get().matches(PlaceKind::close);
        assertThat(places.kind("place.computer")).get().matches(PlaceKind::close);
        assertThat(places.kind("place.city")).isEmpty();
        refused("""
                  - entry: pkg:definition/place.city@1.0
                    place: { description: A city. }
                """, "its place doesn't follow", "close");
    }

    @Test
    void aKindIsKnownByEverythingThatWhatItIsInsideIsKnownBy() {
        refused(KINDS + kind("place.restaurant.shelf@1.0", "{ kitchen: place.restaurant.kitchen }"),
                "a place.restaurant.kitchen is known by its region (place.region), so a place.restaurant.shelf");
        refused(KINDS + kind("place.restaurant.shelf@1.0", "{ kitchen: place.restaurant.kitchen, region: place.country }"),
                "a place.restaurant.kitchen is known by its region (place.region)");
        refused(kind("place.shelf@1.0", "{ oven: place.oven }"), "a place.shelf is inside a place.oven, which has no definition yet");
        refused(kind("place.shelf@1.0", "{ shelf: place.shelf }"), "which has no definition yet");
    }

    @Test
    void whatIdentifiesAPlaceNeverChangesButTheRestMay() throws IOException {
        refused(KINDS + kind("place.restaurant.kitchen@1.1", "{ region: place.region, country: place.country }"),
                "a place.restaurant.kitchen is already known by {region=place.region}", "would change what addresses mean");
        refused(KINDS + kind("place.country@2.0", null), "a place.country is already known by its name alone");
        refused(KINDS + kind("place.country@1.0", "{ region: place.region }"), "changes the place of");

        Places places = Places.of(read(RESTAURANT + kind("place.restaurant.kitchen@1.1", "{ region: place.region }")).entries());
        assertThat(places.kind("place.restaurant.kitchen")).get().matches(k -> !k.close());
        assertThat(places.in(PARIS)).hasSize(3);
    }

    @Test
    void aDefinitionIsForAKindOfPlaceOrAKindOfEntryAndNotBoth() {
        refused("""
                  - entry: pkg:definition/place.city@1.0
                    aspects: { about: { schema: pkg:schema/catalogue-place-about@1.0 } }
                """, "is for a kind of place, so it has the aspect 'place'");
        refused("""
                  - entry: pkg:definition/place.city@1.0
                    place: { description: A city., close: true }
                    aspects: { about: { schema: pkg:schema/catalogue-place-about@1.0 } }
                """, "and no 'aspects'");
        refused("""
                  - entry: pkg:definition/capability@1.1
                    aspects: { about: { schema: pkg:schema/catalogue-capability-about@1.0 } }
                    place: { description: A city., close: true }
                """, "is for a kind of entry, so it has no 'place'");
        refused(kind("place.City@1.0", null), "'place.City' can't be a kind of place");
    }

    @Test
    void placesChangeNothingForWhoeverReadsTheRest() throws IOException {
        CatalogueCopy with = read(RESTAURANT);

        assertThat(with.catalogue()).isEqualTo(read(KINDS).catalogue());
        assertThat(with.listing().catalogue()).isEqualTo(read(KINDS).listing().catalogue());
    }

    @Test
    void theListingCarriesThePlacesAndTheKindsThisCatalogueAdds() throws IOException {
        CatalogueCopy whole = read(RESTAURANT);
        CatalogueCopy listing = CatalogueJson.readListing(CatalogueJson.listing(whole.listing()).toString());

        // Not the root's kinds, such as a region: whoever reads this has them.
        assertThat(names(listing.entries())).filteredOn(a -> !a.startsWith("pkg:template/")).hasSize(11)
                .noneMatch(a -> a.contains("definition/place.region"));
        assertThat(names(listing.places().specified())).containsExactlyInAnyOrderElementsOf(
                names(whole.places().specified())).hasSize(8);
        assertThat(listing.places().around(PASTRY_PARIS)).isEqualTo(restaurant().around(PASTRY_PARIS));
        assertThat(Places.none().specified()).isEmpty();
        assertThat(Places.none().kind("place.region")).isPresent();
    }

    @Test
    void ofTwoCataloguesTheOneReadFirstSaysWhatAPlaceIs() throws IOException {
        CatalogueCopy own = read(place("pkg:place.region/paris").replace("Somewhere.", "Ours."));
        CatalogueCopy second = read(place("pkg:place.region/paris") + place("pkg:place.region/rome").replace("Somewhere.", "Second."));
        CatalogueCopy third = read(place("pkg:place.region/rome").replace("Somewhere.", "Third."));
        Places places = own.joined(List.of(second, third)).places();

        assertThat(places.specified()).extracting(e -> e.aspects().get("about").body().get("description").asText())
                .containsExactlyInAnyOrder("Ours.", "Second.");
    }

    private static String place(String address) {
        return "  - entry: " + address + "\n    about: { description: Somewhere. }\n";
    }

    private static String kind(String definition, String inside) {
        return "  - entry: pkg:definition/" + definition + "\n    place: { description: Somewhere., close: false"
                + (inside == null ? "" : ", inside: " + inside) + " }\n";
    }
}

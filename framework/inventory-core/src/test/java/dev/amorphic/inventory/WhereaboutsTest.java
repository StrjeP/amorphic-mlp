package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.inventory.PlatformReport.Amounts;
import dev.amorphic.inventory.PlatformReport.Found;
import dev.amorphic.inventory.PlatformReport.Image;
import dev.amorphic.inventory.PlatformReport.Place;
import dev.amorphic.inventory.Whereabouts.State;
import dev.amorphic.inventory.Whereabouts.Thing;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What a platform says is there, joined to what we know (spec 10, section 8). The platform is invented: a head office that
 * runs restaurants. Each has a kitchen in Paris or in London, and each kitchen has benches where the ovens stand.
 */
class WhereaboutsTest {

    static final String BOOK = """
            changes:
              - entry: pkg:definition/place.kitchen@1.0
                place: { description: Where food is made., inside: { region: place.region }, close: true }
              - entry: pkg:definition/place.bench@1.0
                place: { description: Part of a kitchen., inside: { region: place.region, kitchen: place.kitchen }, close: false }
              - entry: pkg:place.region/paris
                about: { description: Paris. }
              - entry: pkg:place.region/london
                about: { description: London. }
              - entry: pkg:place.kitchen/main?region=paris
                about: { description: The one in Paris. }
              - entry: pkg:place.kitchen/main?region=london
                about: { description: The one in London. }
              - entry: pkg:place.bench/window?kitchen=main&region=paris
                about: { description: Under the window. }
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                placement: { locations: [remote] }
            """;
    static final String PARIS = "pkg:place.kitchen/main?region=paris";
    static final String LONDON = "pkg:place.kitchen/main?region=london";
    static final String WINDOW = "pkg:place.bench/window?kitchen=main&region=paris";
    static final String DOOR = "pkg:place.bench/door?kitchen=main&region=paris";
    static final String BAKE = "pkg:kitchen/bake@1.0";
    static final String OVEN_P = "pkg:instance/oven-paris";
    static final String OVEN_L = "pkg:instance/oven-london";
    static final Image DRAWING = new Image(List.of("sha256:d4a"), "ovens:latest");
    static final Instant NOON = Instant.parse("2026-12-24T12:00:00Z");

    @TempDir
    Path dir;
    String book = BOOK;
    Instant now = NOON;
    final Map<String, PlatformReport> latest = new TreeMap<>(Comparator.reverseOrder());
    /** Who answers at each web address, when anybody does. */
    final Map<String, String> answering = new HashMap<>();
    ObservedInventory inventory;

    @BeforeEach
    void open() {
        inventory = inventory(new Platforms(() -> new Sources.Reports(List.copyOf(latest.values()), List.of()),
                dir.resolve("platforms.jsonl"), Whereabouts.FRESH));
    }

    ObservedInventory inventory(Platforms platforms) {
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now; }
        };
        var table = new RoutingView(1, "restaurant.yaml", new ArrayList<>());
        var declared = new Instances(List.of(
                new Instances.Declared(OVEN_P, Address.parse(BAKE), "http://paris"),
                new Instances.Declared(OVEN_L, Address.parse(BAKE), "http://london")));
        return new ObservedInventory(() -> table, () -> new EvidenceView(1, List.of(), List.of()),
                (url, t) -> answering.containsKey(url) ? new HealthCheck(HealthCheck.Status.UP, url, 1L, "200")
                        : new HealthCheck(HealthCheck.Status.DOWN, url, null, "no answer"),
                (url, t) -> answering.containsKey(url) ? MetaCheck.answered(answering.get(url), BAKE) : MetaCheck.noAnswer("no answer"),
                () -> {
                    // As the inventory gets it: only the catalogue's listing.
                    CatalogueCopy listing = CatalogueLog.parse(book, Path.of("."), "the restaurant's")
                            .fold(Address.parse("pkg:catalogue/restaurant")).listing();
                    return new CatalogueView(listing.catalogue(), null, Map.of(), listing.places());
                }, () -> declared, 0, clock, Map.of(), dir.resolve("bindings.jsonl"), platforms);
    }

    static Found oven(String name, String label, String... places) {
        return new Found(name, "id-" + name, label, DRAWING, Arrays.asList(places), true,
                Map.of(PlatformReport.MEMORY, new Amounts(0.0, 512.0, null, 90.0)));
    }

    PlatformReport report(String covers, List<String> places, Found... found) {
        return new PlatformReport(PlatformReport.SCHEMA, "head-office", now, covers, "deed-of-" + covers,
                Map.of(PlatformReport.MEMORY, 4096.0), List.of("place.bench"),
                places.stream().map(p -> new Place(p, null)).toList(), Arrays.asList(found));
    }

    void paris(Found... found) {
        latest.put("paris", report(PARIS, List.of(WINDOW), found));
    }

    void london(Found... found) {
        latest.put("london", report(LONDON, List.of(), found));
    }

    static InventorySnapshot seen(ObservedInventory inventory) {
        return ((Inventory.Observed) inventory.observe(Duration.ofSeconds(3))).snapshot();
    }

    Whereabouts look() {
        return seen(inventory).whereabouts();
    }

    static Address a(String address) {
        return Address.parse(address);
    }

    static State state(Whereabouts w, String place) {
        return w.places().stream().filter(s -> s.address().equals(a(place).toString())).findFirst().orElseThrow().state();
    }

    @Test
    void anInstanceIsFoundInEachKitchenWithAllThatIsKnownOfIt() {
        paris(oven("first", OVEN_P, WINDOW));
        london(oven("second", OVEN_L));
        Whereabouts w = look();

        assertThat(w.problems()).isEmpty();
        assertThat(w.of(a(OVEN_P))).singleElement().satisfies(t -> {
            assertThat(t.places()).containsExactlyInAnyOrder(WINDOW, PARIS, "pkg:place.region/paris");
            assertThat(t.version()).isEqualTo(BAKE);
            assertThat(t.state()).isEqualTo(State.THERE);
            assertThat(t.image()).isEqualTo(DRAWING);
            assertThat(t.amounts().get("memory")).isEqualTo(new Amounts(0.0, 512.0, null, 90.0));
        });
        // The same version, in two places. And what would stop, if Paris closed?
        assertThat(w.madeFrom("sha256:d4a")).extracting(Thing::who).containsExactlyInAnyOrder(OVEN_P, OVEN_L);
        assertThat(w.in(a("pkg:place.region/paris"))).extracting(Thing::who).containsExactly(OVEN_P);
        assertThat(w.in(a(LONDON))).extracting(Thing::who).containsExactly(OVEN_L);
        assertThat(w.places()).filteredOn(s -> s.address().equals(PARIS)).singleElement()
                .satisfies(s -> assertThat(s.has()).containsEntry("memory", 4096.0));
    }

    /** Keeps the second example in README.md true. */
    @Test
    void thePageShowsWhereThingsAre() throws Exception {
        paris(oven("oven-7", OVEN_P, WINDOW), oven("old-oven", null, WINDOW));
        london(oven("oven-9", OVEN_L));
        Whereabouts w = look();
        StringBuilder out = new StringBuilder("In Paris");
        w.in(a("pkg:place.region/paris")).forEach(t -> out.append("\n    ").append(t.name()).append(": ")
                .append(t.who() == null ? "nobody we know" : t.who()));
        out.append("\n\nMade from the same drawing as oven-7");
        w.madeFrom("sha256:d4a").stream().filter(t -> t.who() != null)
                .forEach(t -> out.append("\n    ").append(t.who()).append(", in ").append(t.places().getFirst()));
        out.append("\n\nWorth a look");
        w.problems().forEach(p -> out.append("\n    ").append(p));

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + out + "\n```");
    }

    @Test
    void whatNobodyToldUsAboutIsReported() {
        paris(oven("first", OVEN_P), oven("stray", null), oven("other", "pkg:instance/nobody"), oven("odd", BAKE));
        latest.put("paris", report(PARIS, List.of(WINDOW, DOOR), latest.get("paris").found().toArray(Found[]::new)));

        assertThat(look().problems()).containsExactlyInAnyOrder(
                "odd, which head-office on " + PARIS + " runs, is labelled '" + BAKE + "', which isn't the address of an instance",
                a(DOOR) + " is there, and isn't in the catalogue",
                "stray, which head-office runs, doesn't say which instance it is",
                "other, which head-office runs, says that it is pkg:instance/nobody, which nobody declared");
    }

    @Test
    void aCatalogueMayAllowWhatNobodyDeclared() {
        book = BOOK + "  - policy: { accept-undeclared: true }\n";
        latest.put("paris", report(PARIS, List.of(WINDOW, DOOR), oven("stray", null)));

        assertThat(look().problems()).isEmpty();
        assertThat(look().things()).extracting(Thing::name).containsExactly("stray");
        assertThat(look().places()).filteredOn(s -> !s.specified()).extracting(Whereabouts.Spot::address)
                .containsExactly(a(DOOR).toString());
    }

    @Test
    void aPlaceThatShouldBeThereAndIsntIsReported() {
        latest.put("paris", report(PARIS, List.of()));
        Whereabouts w = look();

        assertThat(state(w, WINDOW)).isEqualTo(State.NOT_THERE);
        assertThat(w.problems()).containsExactly(a(WINDOW) + " should be there, and isn't");
        // Nobody has said anything about London, so it isn't said to be missing.
        assertThat(state(w, LONDON)).isEqualTo(State.NOT_KNOWN);
    }

    @Test
    void aReaderThatDoesntLookForAKindOfPlaceSaysNothingAboutIt() {
        paris(oven("first", OVEN_P, WINDOW));
        look();
        now = now.plusSeconds(60);
        latest.put("paris", new PlatformReport(PlatformReport.SCHEMA, "head-office", now, PARIS, "deed-of-" + PARIS, null,
                List.of(), List.of(), List.of()));

        assertThat(state(look(), WINDOW)).isEqualTo(State.NOT_KNOWN);
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void aReportFromOneKitchenSaysNothingAboutABenchInAnother() {
        book = BOOK + """
              - entry: pkg:place.bench/window?kitchen=main&region=london
                about: { description: Under the window in London. }
            """;
        paris();
        assertThat(state(look(), "pkg:place.bench/window?kitchen=main&region=london")).isEqualTo(State.NOT_KNOWN);
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void aPlaceMayBeInsideMoreThanItsAddressSays() {
        book = BOOK.replace("about: { description: Under the window. }",
                "about: { description: Under the window. }\n    inside: { places: [\"pkg:place.zone/quiet?region=paris\"] }");
        paris(oven("first", OVEN_P, WINDOW), oven("second", OVEN_L));

        assertThat(look().in(a("pkg:place.zone/quiet?region=paris"))).extracting(Thing::who).containsExactly(OVEN_P);
    }

    @Test
    void anAddressMeansTheSameInWhateverOrderItIsWritten() throws Exception {
        paris();
        look();
        now = now.plusSeconds(60);
        latest.put("paris", report("pkg:place.kitchen/main?region=paris",
                List.of("pkg:place.bench/window?region=paris&kitchen=main")));
        Whereabouts w = look();

        assertThat(state(w, WINDOW)).isEqualTo(State.THERE);
        assertThat(w.problems()).isEmpty();
        assertThat(Files.readAllLines(dir.resolve("platforms.jsonl"))).hasSize(1);
    }

    @Test
    void aMissingPlaceIsMissingSinceItWasFirstMissed() {
        paris();
        look();
        now = now.plusSeconds(60);
        Instant missed = now;
        latest.put("paris", report(PARIS, List.of()));
        look();
        now = now.plusSeconds(60);
        latest.put("paris", report(PARIS, List.of(), oven("first", OVEN_P)));

        assertThat(look().places()).filteredOn(s -> s.address().equals(a(WINDOW).toString())).singleElement()
                .satisfies(s -> assertThat(s.asOf()).isEqualTo(missed));
    }

    /** The platform was set up afresh, so it knows the kitchen as another one. What it said before is only old. */
    @Test
    void whatIsKnownNowCountsBeforeWhatWasKnownThen() {
        paris();
        PlatformReport first = latest.get("paris");
        look();
        now = now.plus(Duration.ofDays(1));
        latest.put("paris", new PlatformReport(PlatformReport.SCHEMA, "head-office", now, PARIS, "new-deed", null,
                List.of("place.bench"), List.of(), List.of()));
        assertThat(state(look(), WINDOW)).isEqualTo(State.NOT_THERE);
        assertThat(state(look(), PARIS)).isEqualTo(State.THERE);

        // And if the one that was known first is the one that is there now.
        now = now.plus(Duration.ofDays(1));
        latest.put("paris", first.asOf(now));
        assertThat(state(look(), WINDOW)).isEqualTo(State.THERE);
        assertThat(state(look(), PARIS)).isEqualTo(State.THERE);
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void somethingThatHasGoneIsStillKnownAndSinceWhen() {
        paris(oven("first", OVEN_P, WINDOW), oven("second", OVEN_L));
        look();
        now = now.plus(Duration.ofDays(7));
        Instant gone = now;
        paris(oven("first", OVEN_P, WINDOW));
        look();
        now = now.plusSeconds(60);
        paris(oven("first", OVEN_P, WINDOW));
        // Another inventory takes over, and only has the record to go by.
        open();
        Whereabouts w = look();

        assertThat(w.things()).filteredOn(t -> t.state() == State.NOT_THERE).singleElement().satisfies(t -> {
            assertThat(t.instance()).isEqualTo(OVEN_L);
            assertThat(t.asOf()).isEqualTo(gone);
            assertThat(t.places()).contains(PARIS);
        });
        assertThat(w.of(a(OVEN_L))).isEmpty();
        assertThat(w.in(a(PARIS))).extracting(Thing::who).containsExactly(OVEN_P);
    }

    @Test
    void oneThatWasReplacedIsntGone() {
        paris(oven("first", OVEN_P, WINDOW));
        look();
        now = now.plusSeconds(60);
        paris(oven("newer", OVEN_P, WINDOW));

        assertThat(look().things()).singleElement().satisfies(t -> assertThat(t.name()).isEqualTo("newer"));
    }

    @Test
    void anOldReportSaysNothingAboutNow() {
        paris(oven("first", OVEN_P), oven("stray", null));
        latest.put("paris", report(PARIS, List.of(DOOR), latest.get("paris").found().toArray(Found[]::new)));
        now = now.plus(Whereabouts.FRESH);
        assertThat(look().of(a(OVEN_P))).singleElement().satisfies(t -> assertThat(t.state()).isEqualTo(State.THERE));
        now = now.plusSeconds(1);
        Whereabouts w = look();

        assertThat(w.looks()).singleElement().satisfies(l -> assertThat(l.old()).isTrue());
        assertThat(w.of(a(OVEN_P))).singleElement().satisfies(t -> {
            assertThat(t.state()).isEqualTo(State.NOT_KNOWN);
            assertThat(t.asOf()).isEqualTo(NOON);
        });
        assertThat(state(w, PARIS)).isEqualTo(State.NOT_KNOWN);
        assertThat(state(w, WINDOW)).isEqualTo(State.NOT_KNOWN);
        assertThat(w.problems()).isEmpty();
    }

    @Test
    void aPlaceKnownToBeGoneIsNotKnownOnceNobodyLooks() {
        paris();
        look();
        now = now.plusSeconds(60);
        latest.put("paris", report(PARIS, List.of()));
        assertThat(state(look(), WINDOW)).isEqualTo(State.NOT_THERE);
        now = now.plus(Duration.ofDays(1));

        assertThat(state(look(), WINDOW)).isEqualTo(State.NOT_KNOWN);
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void aReportFromTheFutureIsRefusedAndDoesntHideLaterOnes() {
        now = NOON.plus(Duration.ofDays(400));
        paris(oven("first", OVEN_P));
        now = NOON;
        assertThat(look().problems()).singleElement().asString().contains("Is that computer's clock right?");
        assertThat(look().things()).isEmpty();
        now = NOON.plusSeconds(60);
        paris(oven("first", OVEN_P));

        assertThat(look().of(a(OVEN_P))).hasSize(1);
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void onlyNewsIsRecorded() throws Exception {
        paris(oven("first", OVEN_P));
        look();
        now = now.plusSeconds(60);
        Found busier = new Found("first", "id-first", OVEN_P, DRAWING, List.of(), true,
                Map.of("memory", new Amounts(0.0, 512.0, null, 400.0)));
        paris(busier);
        Whereabouts w = look();

        assertThat(Files.readAllLines(dir.resolve("platforms.jsonl"))).hasSize(1);
        assertThat(w.of(a(OVEN_P)).getFirst().amounts().get("memory").used()).isEqualTo(400.0);
        assertThat(w.of(a(OVEN_P)).getFirst().asOf()).isEqualTo(now);
        now = now.plusSeconds(60);
        paris(new Found("first", "id-first", OVEN_P, DRAWING, List.of(), false, null));
        look();
        assertThat(Files.readAllLines(dir.resolve("platforms.jsonl"))).hasSize(2);
    }

    @Test
    void whereAServiceSaysItIsSomebodyElseTheServiceCounts() {
        answering.put("http://paris", OVEN_L);
        paris(oven("first", OVEN_P));
        Whereabouts w = look();

        assertThat(w.problems()).containsExactly("head-office runs first as " + OVEN_P
                + ", but what answers at http://paris says that it is " + OVEN_L);
        assertThat(w.of(a(OVEN_P))).isEmpty();
        assertThat(w.of(a(OVEN_L))).singleElement().satisfies(t -> assertThat(t.instance()).isEqualTo(OVEN_P));
    }

    @Test
    void aServiceThatAgreesOrOnlySharesAWebAddressIsNoProblem() {
        answering.put("http://paris", "oven-paris");
        paris(oven("first", OVEN_P));
        assertThat(look().problems()).isEmpty();

        answering.put("http://paris", OVEN_L);
        london(oven("second", OVEN_L));
        assertThat(look().problems()).isEmpty();
    }

    @Test
    void oneThatHasStoppedIsntTheOneAnswering() {
        answering.put("http://paris", OVEN_L);
        paris(new Found("first", "id-first", OVEN_P, DRAWING, List.of(), false, null));

        assertThat(look().problems()).isEmpty();
        assertThat(look().of(a(OVEN_P))).singleElement().satisfies(t -> assertThat(t.running()).isFalse());
    }

    @Test
    void twoThatSayTheyAreOneInstanceAreReported() {
        paris(oven("first", OVEN_P), oven("copy", OVEN_P));
        assertThat(look().problems()).containsExactly("copy and first all say that they are " + OVEN_P);
    }

    @Test
    void twoKitchensGivenOneNameAreReported() {
        paris(oven("first", OVEN_P));
        latest.put("another", new PlatformReport(PlatformReport.SCHEMA, "head-office", now, PARIS, "another-deed", null,
                List.of(), List.of(), List.of(oven("second", OVEN_L))));

        assertThat(look().problems()).singleElement().asString()
                .startsWith("two places are both called " + PARIS).contains("another-deed", "deed-of-" + PARIS);
        assertThat(look().things()).hasSize(2);
    }

    @Test
    void aPlaceOfAKindTheCatalogueDoesntDescribeCantBeUsed() {
        latest.put("ship", report("pkg:place.ship/galley", List.of(), oven("first", OVEN_P)));
        paris(oven("second", OVEN_L, "pkg:place.bench/window"));
        Whereabouts w = look();

        assertThat(w.looks()).extracting(Whereabouts.Look::covers).containsExactly(PARIS);
        assertThat(w.problems()).hasSize(2).anySatisfy(p -> assertThat(p).startsWith("what head-office on pkg:place.ship/galley says can't be used"))
                .anySatisfy(p -> assertThat(p).contains("names a place that can't be read"));
        assertThat(w.of(a(OVEN_L)).getFirst().places()).containsExactly(PARIS, "pkg:place.region/paris");
    }

    @Test
    void anInventoryThatWasToldOfNoPlatformSaysNothingOfPlaces() throws Exception {
        InventorySnapshot without = seen(inventory(null));

        assertThat(without.whereabouts()).isNull();
        assertThat(Json.MAPPER.writeValueAsString(without)).doesNotContain("whereabouts");
    }

    @Test
    void whatWasFoundTravelsWithTheRest() throws Exception {
        paris(oven("first", OVEN_P, WINDOW));
        InventorySnapshot seen = seen(inventory);

        assertThat(Json.MAPPER.readValue(Json.MAPPER.writeValueAsString(seen), InventorySnapshot.class).whereabouts())
                .isEqualTo(seen.whereabouts());
    }

    @Test
    void reportsAreReadFromAFolderAndABadOneDoesntHideTheRest() throws Exception {
        paris(oven("first", OVEN_P, "pkg:place.bench/window?region=paris&kitchen=main"));
        Path reports = Files.createDirectory(dir.resolve("reports"));
        String good = latest.get("paris").json();
        Files.writeString(reports.resolve("paris.json"), good);
        Files.writeString(reports.resolve("bad.json"), good.replaceFirst("\"name\":", "\"settings\":\"PASSWORD=hunter2\",\"name\":"));
        Files.writeString(reports.resolve("half.json"), good.substring(0, 40));
        Files.writeString(reports.resolve("notes.txt"), "not a report");
        Sources.Reports read = Sources.reportsIn(reports);

        assertThat(read.reports()).containsExactly(latest.get("paris"));
        assertThat(read.reports().getFirst().found().getFirst().places()).containsExactly(WINDOW);
        assertThat(read.problems()).containsExactly(
                "the platform's report in bad.json can't be used: it has a part called 'settings', which isn't in "
                        + PlatformReport.SCHEMA,
                "the platform's report in half.json can't be used: it isn't JSON of the form " + PlatformReport.SCHEMA);
        assertThat(Sources.reportsIn(dir.resolve("nowhere")).problems()).hasSize(1);
    }

    @Test
    void aReportSaysOnlyWhatMakesSense() {
        assertThatThrownBy(() -> new Amounts(null, 5.0, true, null)).hasMessageContaining("no limit");
        assertThatThrownBy(() -> new Amounts(-1.0, null, null, null)).hasMessageContaining("can't be -1.0");
        assertThatThrownBy(() -> new Image(List.of(), "ovens:latest")).hasMessageContaining("fingerprint");
        assertThatThrownBy(() -> report(PARIS, List.of(), oven("one", null), oven("one", null)))
                .hasMessageContaining("two things with one identity");
        assertThatThrownBy(() -> PlatformReport.read("{\"schema\":\"pkg:schema/other@1.0\"}"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(PlatformReport.SCHEMA);
    }
}

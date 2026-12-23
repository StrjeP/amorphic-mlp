package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What counts as available is what has answered as itself, wherever it could be (spec 07, section 5). */
class WhoIsThereTest {

    static final Address OLD = Address.parse("pkg:kitchen/bake@1.0");
    static final Address NEW = Address.parse("pkg:kitchen/bake@1.1");
    static final String WALL = "http://oven";
    static final String SHED = "http://old-oven";

    /** The old oven's own place is the shed. */
    static final Catalogue KNOWN = CatalogueLog.parse("""
            changes:
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                placement: { locations: [remote], service: { name: old-oven, url: "http://old-oven/" } }
              - entry: pkg:kitchen/bake@1.1
                placement: { locations: [remote], service: { name: oven, url: "http://oven" } }
            """, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen")).catalogue();

    @TempDir
    Path dir;

    /** Which version answers at each place now. */
    final Map<String, Address> ovens = new java.util.concurrent.ConcurrentHashMap<>();
    ObservedInventory inventory;

    ObservedInventory open() {
        var table = new RoutingView(1, "kitchen.yaml", List.of(new RoutingView.Role("bake", "serve", NEW.toString(), "remote", WALL, null)));
        var evidence = new EvidenceView(1, List.of(new EvidenceView.Served(NEW.toString(), "remote", 200)), List.of());
        Sources.Health health = (url, t) -> ovens.containsKey(url) ? new HealthCheck(HealthCheck.Status.UP, url, 1L, "200")
                : new HealthCheck(HealthCheck.Status.DOWN, url, null, "no answer");
        Sources.Meta meta = (url, t) -> ovens.containsKey(url) ? MetaCheck.answered("oven-" + url.length(), ovens.get(url).toString())
                : MetaCheck.noAnswer("no answer");
        return new ObservedInventory(() -> table, () -> evidence, health, meta, () -> CatalogueView.unknown(KNOWN), 100,
                Clock.systemUTC(), Map.of(), dir.resolve("bindings.jsonl"));
    }

    InventorySnapshot look() {
        inventory = inventory == null ? open() : inventory;
        return ((Inventory.Observed) inventory.observe(Duration.ofSeconds(3))).snapshot();
    }

    @Test
    void aVersionThatIsntThereIsNotCountedThoughSomethingAnswersInItsPlace() {
        ovens.put(WALL, OLD);
        InventorySnapshot seen = look();

        assertThat(seen.available()).containsExactly(OLD);
        assertThat(seen.ready()).isFalse();
    }

    @Test
    void aVersionThatHasLeftTheTableIsFoundWhileItStillRuns() {
        ovens.put(WALL, NEW);
        ovens.put(SHED, OLD);
        InventorySnapshot seen = look();

        assertThat(seen.available()).containsExactly(NEW, OLD);
        assertThat(seen.ready()).isTrue();
    }

    @Test
    void oneThatStopsAnsweringIsStillKnownAndTheRecordOutlivesTheInventory() {
        ovens.put(WALL, NEW);
        look();
        ovens.clear();
        look();
        inventory = null;
        InventorySnapshot seen = look();

        assertThat(seen.available()).isEmpty();
        assertThat(seen.standings()).singleElement().satisfies(s -> {
            assertThat(s.version()).isEqualTo(NEW.toString());
            assertThat(s.where()).isEqualTo(WALL);
            assertThat(s.state()).isEqualTo(Binding.State.LOST);
            assertThat(s.usable()).isFalse();
        });
    }

    @Test
    void aCallerInAHurryDoesntMakeAVersionLost() {
        ovens.put(WALL, NEW);
        look();
        ovens.clear();
        InventorySnapshot hurried = ((Inventory.Observed) inventory.observe(Duration.ofMillis(500))).snapshot();

        assertThat(hurried.available()).isEmpty();
        assertThat(hurried.standings()).singleElement()
                .satisfies(s -> assertThat(s.state()).isEqualTo(Binding.State.CONFIRMED));
    }

    @Test
    void itLooksByItselfWhileItIsTheOneInUse() throws Exception {
        ovens.put(WALL, NEW);
        Path record = dir.resolve("bindings.jsonl");
        try (ObservedInventory watching = open()) {
            java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();
            watching.watch(Duration.ofMillis(20), () -> asked.incrementAndGet() > 5);
            long end = System.nanoTime() + 5_000_000_000L;
            while (!java.nio.file.Files.exists(record) && System.nanoTime() < end) {
                Thread.sleep(10);
            }
            assertThat(asked.get()).isGreaterThan(5);
        }
        assertThat(record).content().contains("\"happened\":\"answered\"").contains(NEW.toString());
    }

    @Test
    void lookingByItselfNoticesThatAVersionHasGone() throws Exception {
        ovens.put(WALL, NEW);
        look();
        ovens.clear();
        Path record = dir.resolve("bindings.jsonl");
        try (ObservedInventory watching = inventory) {
            watching.watch(Duration.ofMillis(20), () -> true);
            long end = System.nanoTime() + 3_000_000_000L;
            while (!java.nio.file.Files.readString(record).contains("silent") && System.nanoTime() < end) {
                Thread.sleep(10);
            }
        }
        assertThat(record).content().contains("\"happened\":\"silent\"");
    }

    @Test
    void aRecordThatCantBeWrittenIsAProblemAndNotAFailure() throws Exception {
        ovens.put(WALL, NEW);
        inventory = open();
        java.nio.file.Files.createDirectory(dir.resolve("bindings.jsonl"));

        assertThat(look().problems()).singleElement().asString().contains("can't be recorded");
    }

    @Test
    void theStandingsTravelToAnInventoryAskedFromAfar() throws Exception {
        ovens.put(WALL, OLD);
        InventorySnapshot seen = look();
        InventorySnapshot read = Json.MAPPER.readValue(Json.MAPPER.writeValueAsString(seen), InventorySnapshot.class);

        assertThat(read.standings()).isEqualTo(seen.standings());
        assertThat(read.available()).containsExactly(OLD);
    }

    @Test
    void oneStoppedOnPurposeIsEndedNotLostAndNobodyIsSentThereMeanwhile() {
        ovens.put(WALL, NEW);
        look();
        assertThat(inventory.tell(new Notice(Notice.Planned.STOPPING, NEW, WALL + "/", "Sam", "it is being cleaned"),
                Duration.ofSeconds(1))).isEqualTo(new Inventory.Noted());
        assertThat(look().available()).isEmpty();
        ovens.clear();

        assertThat(look().standings()).singleElement().satisfies(s -> {
            assertThat(s.state()).isEqualTo(Binding.State.ENDED);
            assertThat(s.why()).isEqualTo("stopped on purpose: it is being cleaned");
        });
    }

    @Test
    void oneBeingDeployedIsExpectedUntilItAnswersAsItself() {
        ovens.put(WALL, OLD);
        look();
        inventory.tell(new Notice(Notice.Planned.STARTING, NEW, WALL, "Sam", null), Duration.ofSeconds(1));
        assertThat(look().standings()).extracting(InventorySnapshot.Standing::state)
                .containsExactly(Binding.State.CONFIRMED, Binding.State.EXPECTED);

        ovens.put(WALL, NEW);
        assertThat(look().standings()).extracting(InventorySnapshot.Standing::state)
                .containsExactly(Binding.State.ENDED, Binding.State.CONFIRMED);
    }
}

package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the example in README.md true: the same kitchen is looked at three times, and the page shows what was found. */
class ReadmeTest {

    static final String OVEN = "http://oven";
    static final String BAKE_1_0 = "pkg:kitchen/bake@1.0";
    static final String BAKE_1_1 = "pkg:kitchen/bake@1.1";
    static final String MIX = "pkg:kitchen/mix@1.0";

    static final Catalogue KNOWN = CatalogueLog.parse("""
            changes:
              - entry: pkg:kitchen/mix
                about: { kind: capability, description: Mixes. }
              - entry: pkg:kitchen/mix@1.0
                placement: { locations: [local] }
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                placement: { locations: [remote], service: { name: oven, url: "http://oven" } }
              - entry: pkg:kitchen/bake@1.1
                placement: { locations: [remote], service: { name: oven, url: "http://oven" } }
            """, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen")).catalogue();

    static final RoutingView TABLE = new RoutingView(1, "kitchen.yaml", List.of(
            new RoutingView.Role("mix", "serve", MIX, "local", null, null),
            new RoutingView.Role("bake", "serve", BAKE_1_1, "remote", OVEN, null)));

    @TempDir
    Path dir;

    ObservedInventory inventory;
    boolean ovenOn;
    String ovenRuns;

    @BeforeEach
    void openTheKitchen() {
        Sources.Health health = (url, t) -> ovenOn ? new HealthCheck(HealthCheck.Status.UP, url + "/health", 3L, "200")
                : new HealthCheck(HealthCheck.Status.DOWN, url + "/health", null, "no answer");
        Sources.Meta meta = (url, t) -> ovenOn ? MetaCheck.answered("oven-2", ovenRuns) : MetaCheck.noAnswer("no answer");
        var evidence = new EvidenceView(1, List.of(new EvidenceView.Served(BAKE_1_1, "remote", 200)), List.of());
        inventory = new ObservedInventory(() -> TABLE, () -> evidence, health, meta, () -> CatalogueView.unknown(KNOWN),
                100, Clock.systemUTC(), Map.of(), dir.resolve("bindings.jsonl"));
    }

    String look(boolean ovenOn, String ovenRuns) {
        this.ovenOn = ovenOn;
        this.ovenRuns = ovenRuns;
        InventorySnapshot seen = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(3))).snapshot();

        StringBuilder out = new StringBuilder("\n    available: " + String.join(", ",
                seen.available().stream().map(Address::toString).toList()));
        seen.notReadyBecause().forEach(why -> out.append("\n    not ready: ").append(why));
        seen.problems().forEach(why -> out.append("\n    problem: ").append(why));
        return out.toString();
    }

    @Test
    void thePageShowsWhatTheInventoryFinds() throws IOException {
        String found = "All is well" + look(true, BAKE_1_1)
                + "\n\nThe oven is switched off" + look(false, null)
                + "\n\nSomebody has put the old oven back" + look(true, BAKE_1_0);

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + found + "\n```");
    }
}

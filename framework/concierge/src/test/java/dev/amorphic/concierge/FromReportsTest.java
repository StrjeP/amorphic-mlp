package dev.amorphic.concierge;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.Platforms;
import dev.amorphic.inventory.RoutingView;
import dev.amorphic.inventory.Sources;
import dev.amorphic.inventory.Whereabouts;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** All the way: two platforms' reports in a folder, a real inventory that joins them, and the directions a caller gets. */
class FromReportsTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T12:00:00Z"), ZoneOffset.UTC);
    static final String LASAGNE = "pkg:kitchen/lasagne@1.0";

    @TempDir
    Path dir;
    final Map<String, String> answering = new java.util.HashMap<>(Map.of("http://london", "oven-london", "http://paris", "oven-paris"));

    void report(String city) throws Exception {
        Files.createDirectories(dir.resolve("reports"));
        Files.writeString(dir.resolve("reports/" + city + ".json"), new PlatformReport(PlatformReport.SCHEMA, "head-office",
                CLOCK.instant(), "pkg:place.computer/" + city + "-till", "till-" + city, Map.of(), List.of(), List.of(),
                List.of(new PlatformReport.Found("oven", "id-" + city, "pkg:instance/oven-" + city,
                        new PlatformReport.Image(List.of("sha256:d4a"), null), List.of(), true, Map.of()))).json());
    }

    @Test
    void theNearestIsFoundFromWhatThePlatformsSay() throws Exception {
        report("london");
        report("paris");
        CatalogueCopy book = CatalogueLog.parse("""
                changes:
                  - entry: pkg:place.region/london
                    about: { description: London. }
                  - entry: pkg:place.region/paris
                    about: { description: Paris. }
                  - entry: pkg:place.computer/london-till
                    about: { description: The till in London. }
                    inside: { places: [pkg:place.region/london] }
                  - entry: pkg:place.computer/paris-till
                    about: { description: The till in Paris. }
                    inside: { places: [pkg:place.region/paris] }
                  - entry: pkg:kitchen/lasagne
                    about: { kind: capability, description: Makes lasagne. }
                  - entry: pkg:kitchen/lasagne@1.0
                    placement: { locations: [remote] }
                """, Path.of("."), "the restaurant's").fold(Address.parse("pkg:catalogue/restaurant")).listing();
        var declared = new Instances(List.of(
                new Instances.Declared("pkg:instance/oven-london", Address.parse(LASAGNE), "http://london"),
                new Instances.Declared("pkg:instance/oven-paris", Address.parse(LASAGNE), "http://paris")));
        var table = new RoutingView(1, "restaurant.yaml", List.of(
                new RoutingView.Role("lasagne", "serve", LASAGNE, "remote", "http://london", null)));
        try (var inventory = new ObservedInventory(() -> table, () -> new EvidenceView(1, List.of(), List.of()),
                (url, t) -> answering.containsKey(url) ? new HealthCheck(HealthCheck.Status.UP, url, 1L, "200")
                        : new HealthCheck(HealthCheck.Status.DOWN, url, null, "no answer"),
                (url, t) -> answering.containsKey(url) ? MetaCheck.answered(answering.get(url), LASAGNE) : MetaCheck.noAnswer("no answer"),
                () -> new CatalogueView(book.catalogue(), null, Map.of(), book.places()), () -> declared, 0, CLOCK, Map.of(),
                dir.resolve("bindings.jsonl"), new Platforms(() -> Sources.reportsIn(dir.resolve("reports")),
                        dir.resolve("platforms.jsonl"), Whereabouts.FRESH))) {
            Concierge concierge = new Concierge(book::catalogue, book::places, inventory, (version, where) -> false,
                    dir.resolve("asked.jsonl"), CLOCK);

            assertThat(sent(concierge, "london")).isEqualTo("http://london");
            assertThat(sent(concierge, "paris")).isEqualTo("http://paris");
            answering.remove("http://london");
            assertThat(sent(concierge, "london")).isEqualTo("http://paris");
        }
    }

    static String sent(Concierge concierge, String city) {
        Answer a = concierge.ask(new Request(Address.parse("pkg:kitchen/lasagne"), null, null,
                Address.parse("pkg:place.region/" + city), null), Duration.ofSeconds(3));
        assertThat(a).isInstanceOf(Answer.Directions.class);
        return ((Answer.Directions) a).where();
    }
}

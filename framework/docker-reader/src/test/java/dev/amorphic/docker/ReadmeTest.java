package dev.amorphic.docker;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Decisions;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.Platforms;
import dev.amorphic.inventory.RoutingView;
import dev.amorphic.inventory.Sources;
import dev.amorphic.inventory.Whereabouts;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps README.md true. */
class ReadmeTest {

    static final Path PAGE = Path.of("README.md");

    @TempDir
    Path dir;

    dev.amorphic.inventory.PlatformReport report() {
        Reader reader = new Reader("office-mac", Decisions.inMemory(), dir.resolve("looks.jsonl"), ReaderTest.CLOCK);
        reader.agree("Priya", reader.owner());
        reader.agree("Sam", reader.speaker());
        return reader.report(Proof.recorded());
    }

    @Test
    void thePageShowsWhatGetsOutAndWhatStaysIn() throws IOException {
        String lens = Reader.page("docker-container").stripTrailing();
        assertThat(Files.readString(PAGE)).contains("```text\n" + Listing.of(report()) + "\n```")
                .contains("```yaml\n" + lens.substring(lens.indexOf("leaves-out:")) + "\n```");
    }

    /** From Docker's answers to what the inventory says, with the catalogue's entry as the page has it. */
    @Test
    void theInventoryUnderstandsTheReportWithTheEntryOnThePage() throws IOException {
        String page = Files.readString(PAGE);
        String entry = page.substring(page.indexOf("- entry: pkg:definition/place.docker.network@1.0"));
        entry = entry.substring(0, entry.indexOf("```"));
        CatalogueCopy known = CatalogueLog.parse("changes:\n" + entry.indent(2) + """
                  - entry: pkg:place.computer/office-mac
                    about: { description: The one in the office. }
                  - entry: pkg:place.docker.network/cellar?computer=office-mac
                    about: { description: Where the wine is counted. }
                """, Path.of("."), "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen")).listing();
        Files.createDirectory(dir.resolve("reports"));
        Files.writeString(dir.resolve("reports/office-mac.json"), report().json());
        var oven = new Instances(List.of(new Instances.Declared("pkg:instance/oven", Address.parse("pkg:kitchen/bake@1.0"), null)));
        try (var inventory = new ObservedInventory(() -> new RoutingView(1, "kitchen.yaml", List.of()),
                () -> new EvidenceView(1, List.of(), List.of()), (url, t) -> HealthCheck.inProcess(),
                (url, t) -> MetaCheck.inProcess(), () -> new CatalogueView(known.catalogue(), null, Map.of(), known.places()),
                () -> oven, 0, ReaderTest.CLOCK, Map.of(), dir.resolve("bindings.jsonl"), new Platforms(
                        () -> Sources.reportsIn(dir.resolve("reports")), dir.resolve("platforms.jsonl"), Whereabouts.FRESH))) {
            Whereabouts found = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(3))).snapshot().whereabouts();

            assertThat(found.of(Address.parse("pkg:instance/oven"))).singleElement().satisfies(t -> {
                assertThat(t.version()).isEqualTo("pkg:kitchen/bake@1.0");
                assertThat(t.places()).containsExactly("pkg:place.docker.network/kitchen?computer=office-mac",
                        "pkg:place.computer/office-mac");
            });
            assertThat(found.problems()).contains(
                    "pkg:place.docker.network/cellar?computer=office-mac should be there, and isn't",
                    "pkg:place.docker.network/kitchen?computer=office-mac is there, and isn't in the catalogue",
                    "till, which docker runs, doesn't say which instance it is").noneMatch(p -> p.contains("can't be"));
        }
    }
}

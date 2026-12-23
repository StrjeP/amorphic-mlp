package dev.amorphic.governor;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RoutingView;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the example in README.md true: the rules on the page are read, and must give the answers the page shows. */
class ReadmeTest {

    static final String OLD = "pkg:kitchen/bake@1.0";
    static final String NEW = "pkg:kitchen/bake@1.1";

    static final Catalogue KNOWN = new Catalogue(Map.of("bake", new Catalogue.Capability("capability", "Bakes.",
            List.of(version(OLD, "old-oven"), version(NEW, "new-oven")))));

    @TempDir
    Path dir;

    static Catalogue.Version version(String address, String oven) {
        return new Catalogue.Version(Address.parse(address), List.of("remote"), new Catalogue.Service(oven, "http://" + oven),
                null, null);
    }

    static RoutingView.Role role(String role, String address, String oven) {
        return new RoutingView.Role("bake", role, address, "remote", "http://" + oven, null);
    }

    /** What the governor says with the new oven compared {@code matched} + {@code differed} times, or not at all. */
    String ask(Path rules, boolean compared, long matched, long differed) {
        List<RoutingView.Role> roles = new ArrayList<>(List.of(role("serve", OLD, "old-oven")));
        List<EvidenceView.Comparison> comparisons = new ArrayList<>();
        if (compared) {
            roles.add(role("shadow", NEW, "new-oven"));
            comparisons.add(new EvidenceView.Comparison(OLD, NEW, matched + differed, matched, differed, differed == 0 ? matched : 0));
        }
        var table = new RoutingView(1, "kitchen.yaml", roles);
        var evidence = new EvidenceView(1, List.of(new EvidenceView.Served(OLD, "remote", 2000)), comparisons);
        var inventory = new ObservedInventory(() -> table, () -> evidence,
                (url, timeout) -> new HealthCheck(HealthCheck.Status.UP, url, 1L, "200"),
                (url, timeout) -> MetaCheck.answered("oven-1", url.endsWith("new-oven") ? NEW : OLD),
                () -> CatalogueView.unknown(KNOWN), 100, Clock.systemUTC(), Map.of(),
                dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
        var governor = new RuleGovernor(inventory, () -> KNOWN, () -> RuleTable.load(rules),
                (yaml, source) -> { throw new AssertionError("proposing changes nothing"); }, Clock.systemUTC());

        return switch (governor.propose(Duration.ofSeconds(2))) {
            case Governor.Proposed p -> "\n    proposed: " + p.proposal().rule() + "\n    why: " + p.proposal().why()
                    + (p.proposal().gate() == null ? "" : "\n    evidence: " + p.proposal().gate());
            case Governor.Waiting w -> "\n    waiting: " + String.join("; ", w.reasons());
            case Governor.Holding h -> "\n    holding: " + h.why() + "\n    evidence: " + String.join("; ", h.details());
            case Governor.NoChange n -> "\n    nothing to do: " + n.reason();
            case Governor.Unavailable u -> "\n    can't say: " + u.reason();
        };
    }

    @Test
    void theRulesOnThePageGiveThePagesAnswers() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String yaml = page.substring(page.indexOf("```yaml\n") + 8);
        Path rules = Files.writeString(dir.resolve("rules.yaml"), yaml.substring(0, yaml.indexOf("```")));

        String answers = "A newer oven is known" + ask(rules, false, 0, 0)
                + "\n\n400 loaves compared, all the same" + ask(rules, true, 400, 0)
                + "\n\n1200 loaves compared, all the same" + ask(rules, true, 1200, 0)
                + "\n\n1200 loaves compared, and one was different" + ask(rules, true, 1199, 1);

        assertThat(page).contains("```text\n" + answers + "\n```");
    }
}

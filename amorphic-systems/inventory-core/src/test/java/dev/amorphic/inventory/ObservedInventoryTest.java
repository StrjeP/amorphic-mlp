package dev.amorphic.inventory;

import dev.amorphic.catalogue.Catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ObservedInventoryTest {

    static final String PY = "pkg:amorphic/pricing-calc@1.0?lang=python";
    static final String J20 = "pkg:amorphic/pricing-calc@2.0?lang=java";
    static final String J21 = "pkg:amorphic/pricing-calc@2.1?lang=java";
    static final String PY_URL = "http://py-pricing:8000";
    static final String JAVA_URL = "http://java-pricing:8080";

    static final Catalogue CATALOGUE = Catalogue.load(Path.of("../../amorphic-demo-env/catalogue.yaml"));

    static RoutingView.Role role(String role, String address, String type, String url) {
        return new RoutingView.Role("pricing-calc", role, address, type, url, null);
    }

    static EvidenceView evidence(long generation, long served) {
        return new EvidenceView(generation, List.of(new EvidenceView.Served(PY, "remote", served)), List.of());
    }

    /** A health probe that reports the given URLs as up and everything else as down. */
    static Sources.Health up(String... urls) {
        Set<String> healthy = Set.of(urls);
        return (url, timeout) -> healthy.contains(url)
                ? new HealthCheck(HealthCheck.Status.UP, url + "/health", 3L, "200")
                : new HealthCheck(HealthCheck.Status.DOWN, url + "/health", null, "unreachable: refused");
    }

    static InventorySnapshot observe(RoutingView table, EvidenceView ev, Sources.Health health) {
        var inventory = new ObservedInventory(() -> table, () -> ev, health, () -> CATALOGUE, 100, Clock.systemUTC());
        var result = inventory.observe(Duration.ofSeconds(2));
        assertThat(result).isInstanceOf(Inventory.Observed.class);
        return ((Inventory.Observed) result).snapshot();
    }

    static InventorySnapshot observe(RoutingView table, EvidenceView ev, Sources.Health health, Sources.Meta meta) {
        var inventory = new ObservedInventory(() -> table, () -> ev, health, meta,
                () -> CatalogueView.unknown(CATALOGUE), 100, Clock.systemUTC(), Map.of());
        return ((Inventory.Observed) inventory.observe(Duration.ofSeconds(2))).snapshot();
    }

    @Test
    void eachRemotePlacementSaysWhoAnswersThere() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("champion", PY, "remote", PY_URL), role("shadow", J21, "local", null)));
        Sources.Meta meta = (url, t) -> MetaCheck.answered("py-pricing-v1.0", PY);
        var s = observe(table, evidence(4, 1200), up(PY_URL), meta);

        assertThat(s.problems()).isEmpty();
        assertThat(s.placements().get(0).answered()).isEqualTo(MetaCheck.answered("py-pricing-v1.0", PY));
        assertThat(s.placements().get(0).answered().detail()).isEqualTo("py-pricing-v1.0, realising " + PY);
        assertThat(s.placements().get(1).answered()).isEqualTo(MetaCheck.inProcess());
    }

    @Test
    void anInstanceThatRealisesSomethingElseIsAProblemNamingBothSides() {
        var table = new RoutingView(4, "stage-1b.yaml", List.of(role("champion", J21, "remote", JAVA_URL)));
        Sources.Meta meta = (url, t) -> MetaCheck.answered("java-pricing-v2.0", J20);
        var s = observe(table, evidence(4, 1200), up(JAVA_URL), meta);

        assertThat(s.ready()).isTrue();
        assertThat(s.problems()).containsExactly("the champion of pricing-calc is routed to " + J21 + ", but "
                + JAVA_URL + " is java-pricing-v2.0, which realises " + J20);
    }

    @Test
    void noAnswerOnMetaIsShownButDoesNotMakeItNotReady() {
        var table = new RoutingView(4, "stage-0.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        Sources.Meta meta = (url, t) -> MetaCheck.noAnswer(url + "/meta answered HTTP 404, so it can't say who it is");
        var s = observe(table, evidence(4, 1200), up(PY_URL), meta);

        assertThat(s.ready()).isTrue();
        assertThat(s.problems()).isEmpty();
        assertThat(s.placements().get(0).answered().answered()).isFalse();
        assertThat(s.placements().get(0).answered().detail()).contains("HTTP 404");
    }

    @Test
    void readyWhenEveryAddressAnswersAndThereIsEnoughEvidence() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("champion", PY, "remote", PY_URL), role("shadow", J21, "remote", JAVA_URL)));
        var s = observe(table, evidence(4, 1200), up(PY_URL, JAVA_URL));

        assertThat(s.ready()).isTrue();
        assertThat(s.notReadyBecause()).isEmpty();
        assertThat(s.problems()).isEmpty();
        assertThat(s.placements()).extracting(p -> p.health().status())
                .containsExactly(HealthCheck.Status.UP, HealthCheck.Status.UP);
        assertThat(s.catalogue()).filteredOn(e -> e.address().equals(J21)).first()
                .extracting(InventorySnapshot.CatalogueEntry::routedAs).isEqualTo(List.of("shadow"));
    }

    @Test
    void notReadyWhenAnAddressDoesNotAnswerHealth() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("champion", PY, "remote", PY_URL), role("shadow", J21, "remote", JAVA_URL)));
        var s = observe(table, evidence(4, 1200), up(PY_URL));

        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString()
                .contains(J21).contains("not answering /health").contains("refused");
    }

    @Test
    void notReadyUntilThereIsEnoughEvidence() {
        var table = new RoutingView(2, "stage-0.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        var s = observe(table, evidence(2, 12), up(PY_URL));
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).containsExactly("only 12 evidence records for generation 2 (need 100)");
    }

    @Test
    void notReadyIfTheTableChangedWhileObserving() {
        var table = new RoutingView(5, "stage-2.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        var s = observe(table, evidence(6, 5000), up(PY_URL));
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString().contains("changed while observing");
    }

    @Test
    void localBindingIsInProcessAndNotProbed() {
        var table = new RoutingView(1, "stage-4.yaml", List.of(role("champion", J21, "local", null)));
        Sources.Health neverCalled = (url, t) -> { throw new AssertionError("probed " + url); };
        var s = observe(table, evidence(1, 200), neverCalled);
        assertThat(s.ready()).isTrue();
        assertThat(s.placements().get(0).health().status()).isEqualTo(HealthCheck.Status.IN_PROCESS);
    }

    @Test
    void reportsCatalogueProblemsWithoutBlockingReadiness() {
        var table = new RoutingView(2, "custom.yaml", List.of(
                role("champion", PY, "local", null),                       // python may not run locally
                role("shadow", J20, "remote", JAVA_URL)));                 // withdrawn
        var s = observe(table, evidence(2, 500), up(JAVA_URL));
        assertThat(s.ready()).isTrue();
        assertThat(s.problems()).hasSize(2)
                .anySatisfy(p -> assertThat(p).contains(PY).contains("allows only [remote]"))
                .anySatisfy(p -> assertThat(p).contains(J20).contains("withdrawn"));

        var unknown = new RoutingView(3, "custom.yaml",
                List.of(role("champion", "pkg:amorphic/pricing-calc@9.9?lang=go", "remote", "http://x")));
        assertThat(observe(unknown, evidence(3, 500), up("http://x")).problems())
                .singleElement().asString().contains("not in the catalogue");
    }

    @Test
    void aRoutedAddressThatCannotBeReadIsAProblem() {
        var table = new RoutingView(2, "custom.yaml", List.of(role("champion", "pricing-calc 2.1", "remote", PY_URL)));
        var s = observe(table, evidence(2, 500), up(PY_URL));
        assertThat(s.problems()).singleElement().asString()
                .contains("the champion of pricing-calc has a bad address").contains("is not a valid address");
    }

    @Test
    void routedToolingIsProbedAndShownAsRouted() {
        String inventoryUrl = "http://inventory:8080";
        var table = new RoutingView(2, "stage-0.yaml + tooling", List.of(
                role("champion", PY, "remote", PY_URL),
                new RoutingView.Role("inventory", "champion", Tooling.INVENTORY_ADDRESS.toString(), "remote", inventoryUrl, null),
                new RoutingView.Role("governor", "champion", Tooling.GOVERNOR_ADDRESS.toString(), "local", null, null)));
        var inventory = new ObservedInventory(() -> table, () -> evidence(2, 500), up(PY_URL), () -> CATALOGUE, 100,
                Clock.systemUTC(), Tooling.defaultPlacements());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();

        // A remote inventory that doesn't answer /health holds readiness back like any address.
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString().contains(Tooling.INVENTORY_ADDRESS.toString())
                .contains("not answering /health");
        assertThat(s.placements()).filteredOn(p -> p.capability().equals("governor")).singleElement()
                .satisfies(p -> assertThat(p.health().status()).isEqualTo(HealthCheck.Status.IN_PROCESS));
        // Routed, so the table says where it runs; the default placement isn't shown.
        assertThat(s.catalogue()).filteredOn(e -> e.capability().equals("inventory")).singleElement()
                .satisfies(e -> {
                    assertThat(e.routedAs()).containsExactly("champion");
                    assertThat(e.runningAs()).isNull();
                });
        // Both bindings are allowed by the catalogue.
        assertThat(s.problems()).isEmpty();
    }

    @Test
    void showsWhereUnroutedToolingRunsAndWhatIsPlanned() {
        var table = new RoutingView(1, "stage-0.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        var inventory = new ObservedInventory(() -> table, () -> evidence(1, 500), up(PY_URL), () -> CATALOGUE, 100,
                Clock.systemUTC(), Map.of(Address.parse("pkg:amorphic/inventory@0.1?lang=java"), "in-process (this inventory)"));
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();

        assertThat(s.catalogue()).filteredOn(e -> e.capability().equals("inventory")).singleElement()
                .satisfies(e -> {
                    assertThat(e.kind()).isEqualTo("tooling");
                    assertThat(e.runningAs()).isEqualTo("in-process (this inventory)");
                    assertThat(e.routedAs()).isEmpty();
                });
        assertThat(s.catalogue()).filteredOn(e -> e.capability().equals("governor")).singleElement()
                .satisfies(e -> assertThat(e.planned()).isNull());
        assertThat(s.catalogue()).filteredOn(e -> e.address().equals(PY)).singleElement()
                .satisfies(e -> assertThat(e.kind()).isEqualTo("capability"));
        // Tooling that isn't routed is not a problem.
        assertThat(s.problems()).isEmpty();
    }

    @Test
    void reportsPlannedVersions() {
        var withPlanned = new Catalogue(Map.of("future", new Catalogue.Capability("tooling", "not built",
                List.of(new Catalogue.Version(Address.parse("pkg:amorphic/future@0.1?lang=java"), List.of("local"), null, null,
                        "some later phase")))));
        var table = new RoutingView(1, "t", List.of(role("champion", PY, "remote", PY_URL)));
        var inventory = new ObservedInventory(() -> table, () -> evidence(1, 500), up(PY_URL), () -> withPlanned, 100,
                Clock.systemUTC());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();
        assertThat(s.catalogue()).singleElement().satisfies(e -> assertThat(e.planned()).isEqualTo("some later phase"));
    }

    @Test
    void unavailableWhenASourceFails() {
        var inventory = new ObservedInventory(() -> { throw new IllegalStateException("app not reachable"); },
                () -> evidence(1, 0), up(), () -> CATALOGUE, 100, Clock.systemUTC());
        assertThat(inventory.observe(Duration.ofSeconds(1))).isInstanceOfSatisfying(Inventory.Unavailable.class,
                u -> assertThat(u.reason()).contains("app not reachable"));
    }

    @Test
    void aHungProbeIsCutOffAtTheDeadline() {
        var table = new RoutingView(1, "stage-0.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        Sources.Health hangs = (url, t) -> {
            try { Thread.sleep(5000); } catch (InterruptedException ignored) { }
            return new HealthCheck(HealthCheck.Status.UP, url, 1L, "late");
        };
        var inventory = new ObservedInventory(() -> table, () -> evidence(1, 500), hangs, () -> CATALOGUE, 100,
                Clock.systemUTC());
        long start = System.nanoTime();
        var s = ((Inventory.Observed) inventory.observe(Duration.ofMillis(300))).snapshot();
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(2000);
        assertThat(s.placements().get(0).health().detail()).contains("deadline");
        assertThat(s.ready()).isFalse();
    }

    @Test
    void snapshotIsAValueNotALiveView() {
        var s = observe(new RoutingView(1, "t", List.of(role("champion", PY, "remote", PY_URL))),
                evidence(1, 500), up(PY_URL));
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> s.placements().add(null));
        assertThat(Map.of("ready", s.ready())).containsEntry("ready", true);
    }

    @Test
    void aStaleCatalogueCopyHoldsReadinessBackAndARefusedEditIsAProblem() {
        var table = new RoutingView(4, "stage-0.yaml", List.of(role("champion", PY, "remote", PY_URL)));
        var state = new CatalogueView.State(Tooling.CATALOGUE_ADDRESS.toString(), "sha256:3f9a1c2b00000000",
                "remote at http://catalogue:8080", true, java.time.Instant.parse("2026-12-01T10:00:00Z"),
                java.time.Instant.parse("2026-12-01T10:00:05Z"),
                "refused an edit to catalogue.yaml: it removes pkg:amorphic/greeter@1.1?lang=java", "connection refused");
        var inventory = new ObservedInventory(() -> table, () -> evidence(4, 500), up(PY_URL),
                () -> new CatalogueView(CATALOGUE, state), 100, Clock.systemUTC(), Map.of());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();

        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString()
                .contains("the catalogue (remote at http://catalogue:8080) can't be reached since 2026-12-01T10:00:05Z")
                .contains("Carrying on with the answers held, at sha256:3f9a1c2b");
        assertThat(s.problems()).singleElement().asString().startsWith("the catalogue refused an edit");
        assertThat(s.catalogueCache()).isEqualTo(state);
    }
}

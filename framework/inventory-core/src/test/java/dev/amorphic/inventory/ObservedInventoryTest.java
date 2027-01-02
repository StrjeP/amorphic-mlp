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
import org.junit.jupiter.api.io.TempDir;

class ObservedInventoryTest {

    @TempDir
    static Path dir;

    static final String PY = "pkg:amorphic/pricing-calc@1.0?lang=python";
    static final String J10 = "pkg:amorphic/pricing-calc@1.0?lang=java";
    static final String J11 = "pkg:amorphic/pricing-calc@1.1?lang=java";
    static final String PY_URL = "http://py-pricing:8000";
    static final String JAVA_URL = "http://java-pricing:8080";

    static final Catalogue CATALOGUE = Catalogue.load(Path.of("../../demos/pricing/run/catalogue.yaml"));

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

    /** Wherever the table points, the version it names answers. */
    static Sources.Meta asRouted(RoutingView table) {
        return (url, t) -> table.roles().stream().filter(r -> url.equals(r.url())).findFirst()
                .map(r -> MetaCheck.answered("there-1", r.address())).orElse(MetaCheck.noAnswer("no answer"));
    }

    static ObservedInventory inventory(RoutingView table, EvidenceView ev, Sources.Health health, Sources.Meta meta,
            Sources.Catalogues catalogue, Map<Address, String> known) {
        return new ObservedInventory(() -> table, () -> ev, health, meta, catalogue, 100, Clock.systemUTC(), known,
                dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
    }

    static InventorySnapshot observe(RoutingView table, EvidenceView ev, Sources.Health health) {
        return observe(table, ev, health, asRouted(table));
    }

    static InventorySnapshot observe(RoutingView table, EvidenceView ev, Sources.Health health, Sources.Meta meta) {
        var result = inventory(table, ev, health, meta, () -> CatalogueView.unknown(CATALOGUE), Map.of())
                .observe(Duration.ofSeconds(3));
        assertThat(result).isInstanceOf(Inventory.Observed.class);
        return ((Inventory.Observed) result).snapshot();
    }

    @Test
    void eachRemotePlacementSaysWhoAnswersThere() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("serve", PY, "remote", PY_URL), role("shadow", J11, "local", null)));
        Sources.Meta meta = (url, t) -> MetaCheck.answered("py-pricing-v1.0", PY);
        var s = observe(table, evidence(4, 1200), up(PY_URL), meta);

        assertThat(s.problems()).isEmpty();
        assertThat(s.placements().get(0).answered()).isEqualTo(MetaCheck.answered("py-pricing-v1.0", PY));
        assertThat(s.placements().get(0).answered().detail()).isEqualTo("py-pricing-v1.0, realising " + PY);
        assertThat(s.placements().get(1).answered()).isEqualTo(MetaCheck.inProcess());
    }

    @Test
    void anInstanceThatRealisesSomethingElseIsAProblemNamingBothSides() {
        var table = new RoutingView(4, "stage-1b.yaml", List.of(role("serve", J11, "remote", JAVA_URL)));
        Sources.Meta meta = (url, t) -> MetaCheck.answered("java-pricing-v1.0", J10);
        var s = observe(table, evidence(4, 1200), up(JAVA_URL), meta);

        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).containsExactly(J11 + " (serve, " + JAVA_URL + ") isn't there: " + J10
                + " answers instead");
        assertThat(s.available()).containsExactly(Address.parse(J10));
        assertThat(s.problems()).containsExactly("the serving version of pricing-calc is routed to " + J11 + ", but "
                + JAVA_URL + " is java-pricing-v1.0, which runs " + J10);
    }

    @Test
    void oneThatCantSayWhatItIsIsNotCounted() {
        var table = new RoutingView(4, "stage-0.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        Sources.Meta meta = (url, t) -> MetaCheck.noAnswer(url + "/meta answered HTTP 404, so it can't say who it is");
        var s = observe(table, evidence(4, 1200), up(PY_URL), meta);

        assertThat(s.notReadyBecause()).singleElement().asString().contains(PY).contains("can't say what it is");
        assertThat(s.available()).isEmpty();
        assertThat(s.problems()).isEmpty();
        assertThat(s.placements().get(0).answered().answered()).isFalse();
        assertThat(s.placements().get(0).answered().detail()).contains("HTTP 404");
    }

    @Test
    void readyWhenEveryAddressAnswersAndThereIsEnoughEvidence() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("serve", PY, "remote", PY_URL), role("shadow", J11, "remote", JAVA_URL)));
        var s = observe(table, evidence(4, 1200), up(PY_URL, JAVA_URL));

        assertThat(s.ready()).isTrue();
        assertThat(s.notReadyBecause()).isEmpty();
        assertThat(s.problems()).isEmpty();
        assertThat(s.placements()).extracting(p -> p.health().status())
                .containsExactly(HealthCheck.Status.UP, HealthCheck.Status.UP);
        assertThat(s.catalogue()).filteredOn(e -> e.address().equals(J11)).first()
                .extracting(InventorySnapshot.CatalogueEntry::routedAs).isEqualTo(List.of("shadow"));
    }

    @Test
    void notReadyWhenAnAddressDoesNotAnswerHealth() {
        var table = new RoutingView(4, "stage-1b.yaml",
                List.of(role("serve", PY, "remote", PY_URL), role("shadow", J11, "remote", JAVA_URL)));
        var s = observe(table, evidence(4, 1200), up(PY_URL));

        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString()
                .contains(J11).contains("isn't answering its health check").contains("refused");
    }

    @Test
    void notReadyUntilThereIsEnoughEvidence() {
        var table = new RoutingView(2, "stage-0.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        var s = observe(table, evidence(2, 12), up(PY_URL));
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).containsExactly("only 12 of the 100 calls needed have been answered since address table 2 went live");
    }

    @Test
    void notReadyIfTheTableChangedWhileObserving() {
        var table = new RoutingView(5, "stage-2.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        var s = observe(table, evidence(6, 5000), up(PY_URL));
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString().contains("changed while the inventory was looking");
    }

    @Test
    void whatRunsInsideTheAppIsThereWhateverAnswersElsewhere() {
        var table = new RoutingView(1, "stage-4.yaml", List.of(role("serve", J11, "local", null)));
        var s = observe(table, evidence(1, 200), up());
        assertThat(s.ready()).isTrue();
        assertThat(s.placements().get(0).health().status()).isEqualTo(HealthCheck.Status.IN_PROCESS);
        assertThat(s.available()).containsExactly(Address.parse(J11));
    }

    @Test
    void saysWhichVersionsWereBuiltForSomethingDeprecated() {
        var s = observe(new RoutingView(1, "stage-4.yaml", List.of(role("serve", J11, "local", null))), evidence(1, 200), up());
        var py = s.catalogue().stream().filter(e -> e.address().equals(PY)).findFirst().orElseThrow();
        assertThat(py.deprecated().use()).isEqualTo("pkg:amorphic/pricing-calc@1.1");
        assertThat(py.withdrawn()).isNull();
        assertThat(s.catalogue().stream().filter(e -> e.address().equals(J11))).allMatch(e -> e.deprecated() == null);
        assertThat(s.problems()).isEmpty();
    }

    @Test
    void reportsCatalogueProblemsWithoutBlockingReadiness() {
        var table = new RoutingView(2, "custom.yaml", List.of(
                role("serve", PY, "local", null),                       // python may not run locally
                role("shadow", J10, "remote", JAVA_URL)));                 // withdrawn
        var s = observe(table, evidence(2, 500), up(JAVA_URL));
        assertThat(s.ready()).isTrue();
        assertThat(s.problems()).hasSize(2)
                .anySatisfy(p -> assertThat(p).contains(PY).contains("allows only [remote]"))
                .anySatisfy(p -> assertThat(p).contains(J10).contains("withdrawn"));

        var unknown = new RoutingView(3, "custom.yaml",
                List.of(role("serve", "pkg:amorphic/pricing-calc@9.9?lang=go", "remote", "http://x")));
        assertThat(observe(unknown, evidence(3, 500), up("http://x")).problems())
                .singleElement().asString().contains("not in the catalogue");
    }

    @Test
    void aRoutedAddressThatCannotBeReadIsAProblem() {
        var table = new RoutingView(2, "custom.yaml", List.of(role("serve", "pricing-calc 2.1", "remote", PY_URL)));
        var s = observe(table, evidence(2, 500), up(PY_URL));
        assertThat(s.problems()).singleElement().asString()
                .contains("the serving version of pricing-calc has a bad address").contains("is not a valid address");
    }

    @Test
    void routedToolingIsProbedAndShownAsRouted() {
        String inventoryUrl = "http://inventory:8080";
        var table = new RoutingView(2, "stage-0.yaml + tooling", List.of(
                role("serve", PY, "remote", PY_URL),
                new RoutingView.Role("inventory", "serve", Tooling.INVENTORY_ADDRESS.toString(), "remote", inventoryUrl, null),
                new RoutingView.Role("governor", "serve", Tooling.GOVERNOR_ADDRESS.toString(), "local", null, null)));
        var inventory = inventory(table, evidence(2, 500), up(PY_URL), asRouted(table),
                () -> CatalogueView.unknown(CATALOGUE), Tooling.defaultPlacements());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();

        // A remote inventory that doesn't answer /health holds readiness back like any address.
        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString().contains(Tooling.INVENTORY_ADDRESS.toString())
                .contains("isn't answering its health check");
        assertThat(s.placements()).filteredOn(p -> p.capability().equals("governor")).singleElement()
                .satisfies(p -> assertThat(p.health().status()).isEqualTo(HealthCheck.Status.IN_PROCESS));
        // Routed, so the table says where it runs; the default placement isn't shown.
        assertThat(s.catalogue()).filteredOn(e -> e.capability().equals("inventory")).singleElement()
                .satisfies(e -> {
                    assertThat(e.routedAs()).containsExactly("serve");
                    assertThat(e.runningAs()).isNull();
                });
        // Both bindings are allowed by the catalogue.
        assertThat(s.problems()).isEmpty();
    }

    @Test
    void showsWhereUnroutedToolingRunsAndWhatIsPlanned() {
        var table = new RoutingView(1, "stage-0.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        var inventory = inventory(table, evidence(1, 500), up(PY_URL), asRouted(table),
                () -> CatalogueView.unknown(CATALOGUE), Map.of(Address.parse("pkg:amorphic/inventory@0.1?lang=java"), "in-process (this inventory)"));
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
        var table = new RoutingView(1, "t", List.of(role("serve", PY, "remote", PY_URL)));
        var inventory = inventory(table, evidence(1, 500), up(PY_URL), asRouted(table),
                () -> CatalogueView.unknown(withPlanned), Map.of());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();
        assertThat(s.catalogue()).singleElement().satisfies(e -> assertThat(e.planned()).isEqualTo("some later phase"));
    }

    @Test
    void unavailableWhenASourceFails() {
        var inventory = new ObservedInventory(() -> { throw new IllegalStateException("app not reachable"); },
                () -> evidence(1, 0), up(), (url, t) -> MetaCheck.noAnswer("no answer"),
                () -> CatalogueView.unknown(CATALOGUE), 100, Clock.systemUTC(), Map.of(), dir.resolve("unreachable.jsonl"));
        assertThat(inventory.observe(Duration.ofSeconds(1))).isInstanceOfSatisfying(Inventory.Unavailable.class,
                u -> assertThat(u.reason()).contains("app not reachable"));
    }

    @Test
    void aHungProbeIsCutOffAtTheDeadline() {
        var table = new RoutingView(1, "stage-0.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        Sources.Health hangs = (url, t) -> {
            try { Thread.sleep(5000); } catch (InterruptedException ignored) { }
            return new HealthCheck(HealthCheck.Status.UP, url, 1L, "late");
        };
        var inventory = inventory(table, evidence(1, 500), hangs, asRouted(table),
                () -> CatalogueView.unknown(CATALOGUE), Map.of());
        long start = System.nanoTime();
        var s = ((Inventory.Observed) inventory.observe(Duration.ofMillis(300))).snapshot();
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(2000);
        assertThat(s.placements().get(0).health().detail()).contains("deadline");
        assertThat(s.ready()).isFalse();
    }

    @Test
    void snapshotIsAValueNotALiveView() {
        var s = observe(new RoutingView(1, "t", List.of(role("serve", PY, "remote", PY_URL))),
                evidence(1, 500), up(PY_URL));
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> s.placements().add(null));
        assertThat(Map.of("ready", s.ready())).containsEntry("ready", true);
    }

    @Test
    void aStaleCatalogueCopyHoldsReadinessBackAndARefusedEditIsAProblem() {
        var table = new RoutingView(4, "stage-0.yaml", List.of(role("serve", PY, "remote", PY_URL)));
        var state = new CatalogueView.State(Tooling.CATALOGUE_ADDRESS.toString(), "28",
                "remote at http://catalogue:8080", true, java.time.Instant.parse("2026-12-01T10:00:00Z"),
                java.time.Instant.parse("2026-12-01T10:00:05Z"),
                "refused an edit to catalogue.yaml: it removes pkg:amorphic/greeter@1.1?lang=java", "connection refused");
        var inventory = inventory(table, evidence(4, 500), up(PY_URL), asRouted(table),
                () -> new CatalogueView(CATALOGUE, state), Map.of());
        var s = ((Inventory.Observed) inventory.observe(Duration.ofSeconds(1))).snapshot();

        assertThat(s.ready()).isFalse();
        assertThat(s.notReadyBecause()).singleElement().asString()
                .contains("the catalogue (remote at http://catalogue:8080) hasn't answered since 2026-12-01T10:00:05Z")
                .contains("Carrying on with the copy held, at change 28");
        assertThat(s.problems()).singleElement().asString().startsWith("the catalogue refused an edit");
        assertThat(s.catalogueCache()).isEqualTo(state);
    }
}

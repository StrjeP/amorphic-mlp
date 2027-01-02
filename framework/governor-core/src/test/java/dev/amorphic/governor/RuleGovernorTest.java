package dev.amorphic.governor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RoutingView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import dev.amorphic.inventory.CatalogueView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Drives the governor through the demo with the real inventory, catalogue and rule table. At each
 * stage the proposed table must be exactly the next stage's file.
 */
class RuleGovernorTest {

    static final Path ENV = Path.of("../../demos/pricing/run");
    static final String PY = "pkg:amorphic/pricing-calc@1.0?lang=python";
    static final String J10 = "pkg:amorphic/pricing-calc@1.0?lang=java";
    static final String J11 = "pkg:amorphic/pricing-calc@1.1?lang=java";
    static final Duration T = Duration.ofSeconds(2);

    final AtomicReference<RoutingView> table = new AtomicReference<>();
    final AtomicReference<EvidenceView> evidence = new AtomicReference<>();
    final List<String> applied = new ArrayList<>();
    TableSink sink = (yaml, source) -> {
        applied.add(yaml);
        return new TableSink.Accepted(table.get().generation() + 1);
    };

    Catalogue catalogue = later("");

    /** Which test cases a version gets wrong ({@link Answers}). */
    final Map<String, List<String>> wrong = new java.util.HashMap<>();

    @TempDir
    Path dir;

    /** The demo's catalogue once its later changes are in it: version 1.1 of the specification, and Java 1.1. */
    static String laterText() {
        try {
            return Files.readString(ENV.resolve("catalogue.yaml")) + "\n" + Files.readString(ENV.resolve("changes/spec-1.1.yaml"))
                    + "\n" + Files.readString(ENV.resolve("changes/java-1.1.yaml"));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static Catalogue later(String more) {
        return dev.amorphic.catalogue.CatalogueLog.parse(laterText() + more, ENV, "the demo's, later")
                .fold(dev.amorphic.addressing.Address.parse("pkg:catalogue/demo")).catalogue();
    }

    /** Somebody asked for the pricing to be in Java. */
    static DecisionLog askedForJava(Path file) {
        DecisionLog log = new DecisionLog(file);
        log.record(Decision.instruction(java.time.Instant.EPOCH, "you",
                dev.amorphic.addressing.Address.parse("pkg:amorphic/pricing-calc?lang=java"), "The pricing should be in Java"));
        return log;
    }

    /** Wherever the table points, the version it names answers. */
    MetaCheck whoeverIsRouted(String url, Duration timeout) {
        return table.get().roles().stream().filter(r -> url.equals(r.url())).findFirst()
                .map(r -> MetaCheck.answered("there-1", r.address())).orElse(MetaCheck.noAnswer("no answer"));
    }

    /** The instances declared, and what answers where the table doesn't point. */
    Instances declared = Instances.NONE;
    final java.util.Map<String, String> alsoThere = new java.util.HashMap<>();

    static Instances.Declared java11(String name, String where) {
        return new Instances.Declared("pkg:instance/" + name, dev.amorphic.addressing.Address.parse(J11), where);
    }

    /** Where the new version would be tried. */
    String triedAt() throws Exception {
        table.set(stage(stageFile("0"), 1));
        evidence.set(servedOnly(1, PY, 200));
        return proposed(governor().propose(T)).toRoles().stream().filter(r -> r.role().equals("shadow")).findFirst()
                .orElseThrow().url();
    }

    @Test
    void aNewVersionIsTriedWhereAnInstanceOfItIsDeclared() throws Exception {
        declared = new Instances(List.of(java11("paris", "http://paris:8080"), java11("london", "http://london:8080")));
        assertThat(triedAt()).isEqualTo("http://paris:8080");
    }

    @Test
    void aNewVersionIsTriedAtTheInstanceThatAnswersIfThereIsOne() throws Exception {
        declared = new Instances(List.of(java11("paris", "http://paris:8080"), java11("london", "http://london:8080")));
        alsoThere.put("http://london:8080", J11);
        assertThat(triedAt()).isEqualTo("http://london:8080");
    }

    /** What the pricing demo could do later: its instances already say what its catalogue says a second time. */
    @Test
    void theDemosDeclaredInstancesAreEnoughWithoutTheAddressesInItsCatalogue() throws Exception {
        String text = laterText();
        String without = text.replaceAll(", service: \\{[^}]*}", "");
        assertThat(without).isNotEqualTo(text).doesNotContain("url: http");
        catalogue = dev.amorphic.catalogue.CatalogueLog.parse(without, ENV, "the demo's, without addresses")
                .fold(dev.amorphic.addressing.Address.parse("pkg:catalogue/demo")).catalogue();
        declared = Instances.load(ENV.resolve("instances.yaml"));
        table.set(stage(stageFile("0"), 1));
        evidence.set(servedOnly(1, PY, 200));

        assertThat(proposed(governor().propose(T)).toTable()).isEqualTo(stageFile("1b"));
    }

    /** What the inventory says, before the governor hears it. */
    java.util.function.UnaryOperator<dev.amorphic.inventory.InventorySnapshot> inventory = s -> s;

    RuleGovernor governor() {
        var observed = new ObservedInventory(table::get, evidence::get,
                (url, timeout) -> new HealthCheck(HealthCheck.Status.UP, url + "/health", 1L, "200"),
                (url, timeout) -> alsoThere.containsKey(url) ? MetaCheck.answered("also-there", alsoThere.get(url))
                        : whoeverIsRouted(url, timeout), () -> CatalogueView.unknown(catalogue), () -> declared, 100, Clock.systemUTC(), Map.of(),
                dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
        dev.amorphic.inventory.Inventory told = t -> observed.observe(t) instanceof dev.amorphic.inventory.Inventory.Observed o
                ? new dev.amorphic.inventory.Inventory.Observed(inventory.apply(o.snapshot())) : observed.observe(t);
        return new RuleGovernor(Answers.shown(told, () -> catalogue, wrong), () -> catalogue,
                () -> RuleTable.load(ENV.resolve("governor-rules.yaml")), (yaml, source) -> sink.apply(yaml, source),
                Clock.systemUTC()).recording(askedForJava(dir.resolve(java.util.UUID.randomUUID() + ".jsonl")));
    }

    static String stageFile(String id) throws Exception {
        return Files.readString(ENV.resolve("addresses/stage-" + id + ".yaml"));
    }

    /** Loads a stage file as the live table at {@code generation}. */
    @SuppressWarnings("unchecked")
    static RoutingView stage(String yamlText, long generation) throws Exception {
        Map<String, Object> root = new ObjectMapper(new YAMLFactory()).readValue(yamlText, Map.class);
        List<RoutingView.Role> roles = new ArrayList<>();
        ((Map<String, Map<String, Map<String, Object>>>) root.get("capabilities")).forEach((cap, rs) ->
                rs.forEach((role, r) -> {
                    Map<String, Object> b = (Map<String, Object>) r.get("binding");
                    roles.add(new RoutingView.Role(cap, role, (String) r.get("address"), (String) b.get("type"),
                            (String) b.get("url"), (Integer) r.get("weight")));
                }));
        return new RoutingView(generation, "test", roles);
    }

    static EvidenceView compared(long generation, String served, String shadow, long consecutive, long mismatches) {
        long total = consecutive + mismatches;
        return new EvidenceView(generation, List.of(new EvidenceView.Served(served, "remote", Math.max(total, 200))),
                List.of(new EvidenceView.Comparison(served, shadow, total, consecutive, mismatches, consecutive)));
    }

    static EvidenceView servedOnly(long generation, String address, long total) {
        return new EvidenceView(generation, List.of(new EvidenceView.Served(address, "remote", total)), List.of());
    }

    Proposal proposed(Governor.ProposeResult r) {
        assertThat(r).as(r.toString()).isInstanceOf(Governor.Proposed.class);
        return ((Governor.Proposed) r).proposal();
    }

    @Test
    void stage0ProposesShadowingTheNewestVersionWhichIsStage1b() throws Exception {
        table.set(stage(stageFile("0"), 1));
        evidence.set(servedOnly(1, PY, 200));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("start-shadow");
        assertThat(p.toTable()).isEqualTo(stageFile("1b"));
        assertThat(p.fromTable()).isEqualTo(stageFile("0"));
        assertThat(p.needsRebuild()).isFalse();
    }

    @Test
    void stage1ReplacesTheWithdrawnShadowBeforeHoldingOnItsMismatches() throws Exception {
        table.set(stage(stageFile("1"), 2));
        evidence.set(compared(2, PY, J10, 1, 340));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("replace-withdrawn-shadow");
        assertThat(p.toTable()).isEqualTo(stageFile("1b"));
        assertThat(p.seen()).containsExactly(PY + " vs " + J10 + ": 340 of 341 answers differed");
    }

    @Test
    void stage1bWithEnoughMatchesProposesTheTenPercentCanaryWhichIsStage2() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("shadow-to-canary");
        assertThat(p.toTable()).isEqualTo(stageFile("2"));
        assertThat(p.gate()).isEqualTo("right on 12 of 12 test cases of pkg:amorphic/pricing-calc@1.1; 1200 answers in a row matched, and none differed (1000 are needed), comparing "
                + PY + " vs " + J11);
    }

    @Test
    void stage1bWaitsUntilTheGateIsMet() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 500, 0));
        assertThat(governor().propose(T)).isEqualTo(new Governor.Waiting(
                List.of("1000 answers in a row have to match before the next move. So far 500 have (rule shadow-to-canary)")));
    }

    @Test
    void holdsWhenAVersionThatIsNotWithdrawnDisagrees() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 4, 12));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.Holding.class, h -> {
            assertThat(h.rule()).isEqualTo("hold-on-mismatch");
            assertThat(h.details()).singleElement().asString().contains("12 of 16 answers differed");
        });
    }

    /** The demo's catalogue, in which 1.1 turns out to have a fault as well, and a 1.2 that nobody has built puts it right. */
    void oneOneIsDeprecated() throws Exception {
        catalogue = later("""

                  - entry: pkg:amorphic/pricing-calc@1.2
                    spec: { description: Says which day's rate. }
                  - entry: pkg:amorphic/pricing-calc@1.1
                    lifecycle: { deprecated: { why: It doesn't say which day's rate., use: pkg:amorphic/pricing-calc@1.2 } }
                """);
    }

    @Test
    void nothingIsBroughtInForADeprecatedVersion() throws Exception {
        oneOneIsDeprecated();
        table.set(stage(stageFile("0"), 1));
        evidence.set(servedOnly(1, PY, 200));
        assertThat(governor().propose(T)).isInstanceOf(Governor.NoChange.class);
    }

    @Test
    void oneOnItsWayInGoesNoFurtherOnceWhatItWasBuiltForIsDeprecated() throws Exception {
        oneOneIsDeprecated();
        for (String step : List.of("1b", "2")) {
            table.set(stage(stageFile(step), 3));
            evidence.set(compared(3, PY, J11, 1200, 0));
            assertThat(governor().propose(T)).as(step).isInstanceOfSatisfying(Governor.Holding.class, h -> {
                assertThat(h.rule()).isEqualTo("hold-on-deprecated");
                assertThat(h.details()).containsExactly(J11 + " was built for version 1.1, which is deprecated: It doesn't say"
                        + " which day's rate. Use version 1.2 instead.");
            });
        }
    }

    /** It was built for 1.1, and its answers show that it does what 1.2 says too. */
    @Test
    void oneThatAlsoMeetsTheVersionToUseInsteadGoesOn() throws Exception {
        oneOneIsDeprecated();
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        inventory = seen -> new dev.amorphic.inventory.InventorySnapshot(seen.observedAt(), seen.generation(), seen.tableSource(),
                seen.ready(), seen.notReadyBecause(), seen.minEvidence(), seen.placements(), seen.evidence(), seen.catalogue(),
                seen.problems(), seen.catalogueCache(), seen.standings(), seen.declared(), seen.whereabouts(),
                List.of(new dev.amorphic.inventory.InventorySnapshot.Shown("pkg:instance/there-1", J11,
                        "pkg:amorphic/pricing-calc@1.2", "pkg:evals/pricing-calc@1.2", seen.observedAt(), 9, List.of())));
        assertThat(proposed(governor().propose(T)).toTable()).isEqualTo(stageFile("2"));
    }

    @Test
    void aDeprecatedOneThatAnswersEveryoneCarriesOn() throws Exception {
        oneOneIsDeprecated();
        table.set(stage(stageFile("3"), 6));
        evidence.set(compared(6, J11, PY, 1200, 0));
        assertThat(proposed(governor().propose(T)).rule()).isEqualTo("retire-shadow");
    }

    @Test
    void aHoldNamesTheInstancesTheTopologyAndTheOutcomeThatDiffered() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        String topology = "pkg:topology/account-value?hash=abc123";
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        evidence.set(new EvidenceView(3, List.of(new EvidenceView.Served(PY, "remote", 200)),
                List.of(new EvidenceView.Comparison(PY, J11, new EvidenceView.Instances("py-1", "java-2"), topology,
                        16, 4, 12, 4)),
                List.of(new EvidenceView.Outcome("pkg:outcome/account-value@1.0", 3, 2, 1,
                        new EvidenceView.OutcomeMismatch(json.readTree("{\"total\":\"10.00\"}"),
                                json.readTree("{\"total\":\"10.01\"}"), null, topology)))));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.Holding.class, h -> assertThat(h.details())
                .containsExactly(
                        "py-1 (" + PY + ") vs java-2 (" + J11 + "): 12 of 16 answers differed, last seen on " + topology,
                        "outcome pkg:outcome/account-value@1.0: the shadow's result differed in 1 of 3; the last time, "
                                + "{\"total\":\"10.00\"} was served and the shadow gave {\"total\":\"10.01\"}, on " + topology));
    }

    @Test
    void aHoldNamesADepartureFromAPlan() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        String plan = "pkg:plan/quote?hash=def456";
        evidence.set(new EvidenceView(3, List.of(new EvidenceView.Served(PY, "remote", 200)),
                List.of(new EvidenceView.Comparison(PY, J11, 16, 4, 12, 4)), List.of(),
                List.of(new EvidenceView.Departure(plan, "pkg:outcome/quote@1.0", "convert", J10, J11, "serve", 2,
                        "pkg:topology/quote?hash=abc123"))));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.Holding.class, h -> assertThat(h.details())
                .contains("plan " + plan + " (pkg:outcome/quote@1.0): step convert was served by " + J11
                        + " as the serving version, not the planned " + J10 + ", in 2 runs, last on pkg:topology/quote?hash=abc123"));
    }

    @Test
    void stage2AtTenPercentRaisesTheCanaryToFifty() throws Exception {
        table.set(stage(stageFile("2"), 4));
        evidence.set(compared(4, J11, PY, 150, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("raise-canary");
        assertThat(p.toTable()).isEqualTo(stageFile("2").replace("weight: 10", "weight: 50"));
    }

    @Test
    void stage2AtFiftyPercentPromotesWhichIsStage3() throws Exception {
        table.set(stage(stageFile("2").replace("weight: 10", "weight: 50"), 5));
        evidence.set(compared(5, J11, PY, 1238, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("promote");
        assertThat(p.toTable()).isEqualTo(stageFile("3"));
    }

    @Test
    void stage3RetiresTheOldVersionWhichIsStage3b() throws Exception {
        table.set(stage(stageFile("3"), 6));
        evidence.set(compared(6, J11, PY, 1200, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("retire-shadow");
        assertThat(p.toTable()).isEqualTo(stageFile("3b"));
    }

    @Test
    void stage3bProposesShadowingInProcessWhichIsStage4aAndNeedsARebuild() throws Exception {
        table.set(stage(stageFile("3b"), 7));
        evidence.set(servedOnly(7, J11, 200));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("shadow-in-process");
        assertThat(p.toTable()).isEqualTo(stageFile("4a"));
        assertThat(p.needsRebuild()).isTrue();
    }

    @Test
    void stage4aWithEnoughMatchesProposesTheInProcessCanaryWhichIsStage4b() throws Exception {
        table.set(stage(stageFile("4a"), 8));
        evidence.set(compared(8, J11, J11, 1200, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("in-process-to-canary");
        assertThat(p.toTable()).isEqualTo(stageFile("4b"));
        assertThat(p.needsRebuild()).isFalse();
    }

    @Test
    void stage4aHoldsWhenTheModuleDisagreesWithTheService() throws Exception {
        table.set(stage(stageFile("4a"), 8));
        evidence.set(compared(8, J11, J11, 3, 2));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.Holding.class,
                h -> assertThat(h.rule()).isEqualTo("hold-on-mismatch"));
    }

    @Test
    void stage4bRaisesThenPromotesTheModuleWhichIsStage4c() throws Exception {
        table.set(stage(stageFile("4b"), 9));
        evidence.set(compared(9, J11, J11, 150, 0));
        Proposal raise = proposed(governor().propose(T));
        assertThat(raise.rule()).isEqualTo("raise-canary");
        assertThat(raise.toTable()).isEqualTo(stageFile("4b").replace("weight: 10", "weight: 50"));

        table.set(stage(stageFile("4b").replace("weight: 10", "weight: 50"), 10));
        evidence.set(compared(10, J11, J11, 1200, 0));
        Proposal promote = proposed(governor().propose(T));
        assertThat(promote.rule()).isEqualTo("promote");
        assertThat(promote.toTable()).isEqualTo(stageFile("4c"));
    }

    @Test
    void stage4cRetiresTheServiceWhichIsStage4() throws Exception {
        table.set(stage(stageFile("4c"), 11));
        evidence.set(compared(11, J11, J11, 1200, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.rule()).isEqualTo("retire-service");
        assertThat(p.toTable()).isEqualTo(stageFile("4"));
        assertThat(p.needsRebuild()).isFalse();
    }

    @Test
    void stage4HasNothingFurtherToPropose() throws Exception {
        table.set(stage(stageFile("4"), 1));
        evidence.set(new EvidenceView(1, List.of(new EvidenceView.Served(J11, "local", 200)), List.of()));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.NoChange.class,
                n -> assertThat(n.reason()).contains("nowhere further to go"));
    }

    @Test
    void waitsWhileTheInventoryIsNotReady() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(servedOnly(3, PY, 10));
        assertThat(governor().propose(T)).isInstanceOfSatisfying(Governor.Waiting.class,
                w -> assertThat(w.reasons()).singleElement().asString().contains("calls needed"));
    }

    @Test
    void approvalAppliesTheProposalOnceAndOnlyOnce() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        RuleGovernor g = governor();
        Proposal p = proposed(g.propose(T));

        assertThat(g.approve(p.id(), T)).isEqualTo(new Governor.Applied(4, p));
        assertThat(applied).containsExactly(stageFile("2"));
        assertThat(g.approve(p.id(), T)).isInstanceOf(Governor.Rejected.class);
    }

    @Test
    void anApprovalIsRecordedWithWhoApprovedItAndTheEvidence() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        DecisionLog log = askedForJava(dir.resolve("decisions.jsonl"));
        RuleGovernor g = governor().recording(log);
        Proposal p = proposed(g.propose(T));
        g.approve(p.id(), "sam", T);
        g.approve(p.id(), "sam", T); // rejected: decides nothing, so nothing more is recorded

        assertThat(log.read()).as("what was asked for, and the approval").hasSize(2);
        assertThat(log.read().getLast()).satisfies(d -> {
            assertThat(d.by()).isEqualTo("sam");
            assertThat(d.how()).isEqualTo("approved");
            assertThat(d.rule()).isEqualTo("shadow-to-canary");
            assertThat(d.evidence()).contains("1200 answers in a row matched, and none differed (1000 are needed)");
            assertThat(d.generation()).isEqualTo(4);
            assertThat(d.table()).isEqualTo(stageFile("2"));
        });
    }

    @Test
    void approvalIsRejectedIfTheTableMovedOnSinceTheProposal() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        RuleGovernor g = governor();
        Proposal p = proposed(g.propose(T));

        table.set(stage(stageFile("1b"), 4));  // someone applied another table meanwhile
        assertThat(g.approve(p.id(), T)).isInstanceOfSatisfying(Governor.Rejected.class,
                r -> assertThat(r.reason()).contains("changed since this proposal"));
        assertThat(applied).isEmpty();
    }

    @Test
    void bringingTheModuleInAsksForARebuildAndAppliesNothing() throws Exception {
        table.set(stage(stageFile("3b"), 7));
        evidence.set(servedOnly(7, J11, 200));
        RuleGovernor g = governor();
        Proposal p = proposed(g.propose(T));
        assertThat(g.approve(p.id(), T)).isInstanceOf(Governor.NeedsRebuild.class);
        assertThat(applied).isEmpty();
    }

    @Test
    void approvalReportsWhenTheAppRefusesTheTable() throws Exception {
        table.set(stage(stageFile("1b"), 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        sink = (yaml, source) -> new TableSink.Refused("no such binding");
        RuleGovernor g = governor();
        Proposal p = proposed(g.propose(T));
        assertThat(g.approve(p.id(), T)).isInstanceOfSatisfying(Governor.Rejected.class,
                r -> assertThat(r.reason()).contains("no such binding"));
    }

    @Test
    void unknownProposalIsRejected() {
        assertThat(governor().approve("g9-nothing", T)).isInstanceOf(Governor.Rejected.class);
    }

    /** Tooling entries as ./demo tooling writes them: here the inventory is its own service. */
    @Test
    void proposalsLeaveTheGovernorAndInventoryEntriesAlone() throws Exception {
        String withTooling = stageFile("1b") + """
                  inventory:
                    serve:
                      address: pkg:amorphic/inventory@0.1?lang=java
                      binding: { type: remote, url: http://inventory:8080 }
                  governor:
                    serve:
                      address: pkg:amorphic/governor@0.1?lang=java
                      binding: { type: local }
                """;
        table.set(stage(withTooling, 3));
        evidence.set(compared(3, PY, J11, 1200, 0));
        Proposal p = proposed(governor().propose(T));
        assertThat(p.capability()).isEqualTo("pricing-calc");
        assertThat(p.toTable()).isEqualTo(stageFile("2") + withTooling.substring(stageFile("1b").length()));
    }

    @Test
    void theGuardRefusesAnyChangeToHumanOnlyEntries() {
        var inv = new RoutingView.Role("inventory", "serve", "pkg:amorphic/inventory@0.1?lang=java", "local", null, null);
        var moved = new RoutingView.Role("inventory", "serve", "pkg:amorphic/inventory@0.1?lang=java", "remote",
                "http://inventory:8080", null);
        assertThatThrownBy(() -> Tables.guardHumanOnly(List.of(inv), List.of(moved)))
                .hasMessageContaining("only a human");
        assertThatThrownBy(() -> Tables.guardHumanOnly(List.of(inv), List.of())).hasMessageContaining("inventory");
        Tables.guardHumanOnly(List.of(inv), List.of(inv));
    }

    // Recipes the planner made in the workshop (spec 05, section 41): at stage 4 nothing needs moving, so the
    // governor looks at them.

    static final String Q11 = "pkg:outcome/quote@1.1";
    final List<String> appended = new ArrayList<>();
    CatalogueSink catalogueSink = (cat, entry, aspects, note) -> {
        appended.add(cat + " " + entry + " " + aspects.keySet() + " " + aspects.get("visibility"));
        return new CatalogueSink.Accepted("33");
    };

    /** The published catalogue joined with a workshop holding quote@1.1 at {@code stage}, as the app's cache has it. */
    CatalogueView withWorkshopRecipe(String stage) throws Exception {
        Path dir = Files.createTempDirectory("workshop");
        Path w = dir.resolve("workshop.yaml");
        Files.writeString(w, """
                changes:
                  - entry: pkg:outcome/quote@1.1
                    about: { description: "A price for an amount, in another currency." }
                    recipe:
                      input: pkg:schema/quote-request@1.0
                      steps:
                        - name: convert
                          capability: pkg:amorphic/pricing-calc@1.*?lang=java
                          schema: pkg:schema/pricing-calc-convert-request@1.0
                          with: { amount: input.amount, from: input.from, to: input.to }
                          planned: pkg:amorphic/pricing-calc@1.1?lang=java
                    visibility: %s
                    plan: { address: "pkg:plan/quote?hash=abc", catalogue: "32" }
                """.formatted(stage));
        Catalogue joined = Catalogue.join(catalogue, Catalogue.load(w));
        return new CatalogueView(joined, new CatalogueView.State("pkg:catalogue/published", "32", "local", false,
                null, null, null, null), Map.of(Q11, "pkg:catalogue/workshop"));
    }

    AtomicReference<CatalogueView> view = new AtomicReference<>();

    RuleGovernor recipeGovernor() {
        var inventory = new ObservedInventory(table::get, evidence::get,
                (url, timeout) -> new HealthCheck(HealthCheck.Status.UP, url + "/health", 1L, "200"),
                this::whoeverIsRouted, () -> CatalogueView.unknown(view.get().catalogue()), 100, Clock.systemUTC(),
                Map.of(), dir.resolve(java.util.UUID.randomUUID() + ".jsonl"));
        return new RuleGovernor(inventory, view::get, () -> RuleTable.load(ENV.resolve("governor-rules.yaml")),
                (yaml, source) -> sink.apply(yaml, source), (c, e, a, n) -> catalogueSink.append(c, e, a, n),
                Clock.systemUTC());
    }

    static EvidenceView stage4With(EvidenceView.Outcome... outcomes) {
        return new EvidenceView(1, List.of(new EvidenceView.Served(J11, "local", 200)), List.of(), List.of(outcomes));
    }

    @Test
    void aPrivateWorkshopRecipeIsProposedForShadowAndApprovalWritesToTheWorkshop() throws Exception {
        table.set(stage(stageFile("4"), 1));
        evidence.set(stage4With());
        view.set(withWorkshopRecipe("{ stage: private, callers: [planner] }"));
        RuleGovernor g = recipeGovernor();
        Proposal p = proposed(g.propose(T));
        assertThat(p.rule()).isEqualTo("shadow-new-recipe");
        assertThat(p.capability()).isEqualTo(Q11);
        assertThat(p.toTable()).isEqualTo(p.fromTable());
        assertThat(p.change().catalogue()).isEqualTo("pkg:catalogue/workshop");
        assertThat(p.change().describe()).contains("to stage shadow").contains("pkg:outcome/quote@1.0");

        Governor.ApproveResult r = g.approve(p.id(), T);
        assertThat(r).as(r.toString()).isInstanceOf(Governor.Changed.class);
        assertThat(((Governor.Changed) r).changeNumber()).isEqualTo("33");
        assertThat(appended).containsExactly("pkg:catalogue/workshop " + Q11 + " [visibility] {\"stage\":\"shadow\"}");
        assertThat(applied).isEmpty();
        assertThat(g.approve(p.id(), T)).isInstanceOf(Governor.Rejected.class);
    }

    @Test
    void aShadowRecipeWaitsForMatchesThenIsProposedForPublishing() throws Exception {
        table.set(stage(stageFile("4"), 1));
        view.set(withWorkshopRecipe("{ stage: shadow }"));
        evidence.set(stage4With(new EvidenceView.Outcome("pkg:outcome/quote@1.0", 40, 40, 0, null, Q11)));
        Governor.ProposeResult waiting = recipeGovernor().propose(T);
        assertThat(waiting).isInstanceOf(Governor.Waiting.class);
        assertThat(((Governor.Waiting) waiting).reasons().get(0)).contains("100 results").contains("So far 40 have");

        evidence.set(stage4With(new EvidenceView.Outcome("pkg:outcome/quote@1.0", 120, 120, 0, null, Q11)));
        RuleGovernor g = recipeGovernor();
        Proposal p = proposed(g.propose(T));
        assertThat(p.rule()).isEqualTo("publish-recipe");
        assertThat(p.gate()).startsWith("120 results from " + Q11 + " matched pkg:outcome/quote@1.0's");
        assertThat(p.change().catalogue()).isEqualTo("pkg:catalogue/published");
        assertThat(p.change().aspects()).containsKeys("about", "recipe", "visibility", "plan");

        assertThat(g.approve(p.id(), T)).isInstanceOf(Governor.Changed.class);
        assertThat(appended).containsExactly("pkg:catalogue/published " + Q11
                + " [about, recipe, visibility, plan] {\"stage\":\"everyone\"}");
    }

    static EvidenceView.Cost cost(double servedCalls, double againstCalls) {
        return new EvidenceView.Cost(new EvidenceView.RecipeCost(120, servedCalls, 0.9),
                new EvidenceView.RecipeCost(120, againstCalls, 0.2));
    }

    @Test
    void aPublishingProposalSaysWhatEachRecipeCost() throws Exception {
        table.set(stage(stageFile("4"), 1));
        view.set(withWorkshopRecipe("{ stage: shadow }"));
        evidence.set(stage4With(new EvidenceView.Outcome("pkg:outcome/quote@1.0", 120, 120, 0, null, Q11,
                cost(19, 3))));
        Proposal p = proposed(recipeGovernor().propose(T));
        assertThat(p.rule()).isEqualTo("publish-recipe");
        assertThat(p.gate()).endsWith(Q11 + " made 3.0 calls a run, pkg:outcome/quote@1.0 19.0 calls a run");
        assertThat(p.seen()).anySatisfy(d -> assertThat(d).contains("3.0 calls"));
    }

    @Test
    void aShadowRecipeThatMakesMoreCallsIsHeld() throws Exception {
        table.set(stage(stageFile("4"), 1));
        view.set(withWorkshopRecipe("{ stage: shadow }"));
        evidence.set(stage4With(new EvidenceView.Outcome("pkg:outcome/quote@1.0", 120, 120, 0, null, Q11,
                cost(3, 19))));
        Governor.ProposeResult r = recipeGovernor().propose(T);
        assertThat(r).isInstanceOf(Governor.Holding.class);
        assertThat(((Governor.Holding) r).rule()).isEqualTo("hold-costlier-recipe");
        assertThat(((Governor.Holding) r).details().get(0)).contains("19.0 calls");
    }

    @Test
    void aShadowRecipeWhoseResultsDifferIsHeld() throws Exception {
        table.set(stage(stageFile("4"), 1));
        view.set(withWorkshopRecipe("{ stage: shadow }"));
        evidence.set(stage4With(new EvidenceView.Outcome("pkg:outcome/quote@1.0", 120, 118, 2, null, Q11)));
        Governor.ProposeResult r = recipeGovernor().propose(T);
        assertThat(r).isInstanceOf(Governor.Holding.class);
        assertThat(((Governor.Holding) r).rule()).isEqualTo("hold-recipe-on-mismatch");
        assertThat(((Governor.Holding) r).details().get(0)).contains("differed in 2 of 120");
    }

    @Test
    void approvalIsRejectedIfTheRecipeMovedOnSinceTheProposal() throws Exception {
        table.set(stage(stageFile("4"), 1));
        evidence.set(stage4With());
        view.set(withWorkshopRecipe("{ stage: private, callers: [planner] }"));
        RuleGovernor g = recipeGovernor();
        Proposal p = proposed(g.propose(T));
        view.set(withWorkshopRecipe("{ stage: shadow }"));
        Governor.ApproveResult r = g.approve(p.id(), T);
        assertThat(r).isInstanceOf(Governor.Rejected.class);
        assertThat(((Governor.Rejected) r).reason()).contains("at stage shadow now, not private");
        assertThat(appended).isEmpty();
    }

    @Test
    void aRefusedChangeIsReportedAndTheProposalKept() throws Exception {
        table.set(stage(stageFile("4"), 1));
        evidence.set(stage4With());
        view.set(withWorkshopRecipe("{ stage: private, callers: [planner] }"));
        catalogueSink = (c, e, a, n) -> new CatalogueSink.Refused("takes no changes from governor");
        RuleGovernor g = recipeGovernor();
        Proposal p = proposed(g.propose(T));
        Governor.ApproveResult r = g.approve(p.id(), T);
        assertThat(((Governor.Rejected) r).reason()).contains("refused the change: takes no changes from governor");
        assertThat(g.proposal(p.id())).isPresent();
    }
}

package dev.amorphic.governor;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HealthCheck;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.Json;
import dev.amorphic.inventory.MetaCheck;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RoutingView;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A kitchen bakes in a wood oven, and somebody asks for gas. What has to be baked didn't say how dark a loaf may be, which
 * comes out when the two are compared (spec 05, section 55).
 */
class AskedForTest {

    static final String WOOD = "pkg:kitchen/bake@1.0?oven=wood";
    static final String GAS = "pkg:kitchen/bake@1.0?oven=gas";
    static final String GAS_1_1 = "pkg:kitchen/bake@1.1?oven=gas";
    static final String SPEC_1_0 = "pkg:kitchen/bake@1.0";
    static final String SPEC_1_1 = "pkg:kitchen/bake@1.1";
    static final Duration T = Duration.ofSeconds(2);

    static final String AT_FIRST = """
            changes:
              - entry: pkg:kitchen/bake
                about: { description: Bakes. }
              - entry: pkg:kitchen/bake@1.0
                spec: { description: A loaf that is baked through. }
                cases: { address: "pkg:evals/bake@1.0", asks: "pkg:schema/dough@1.0", replies: "pkg:schema/bread@1.0",
                         cases: [ { id: a roll, slice: small, ask: { grams: 50 }, answer: { crust: brown } } ] }
              - entry: pkg:kitchen/bake@1.0?oven=wood
                placement: { locations: [remote], service: { name: wood, url: "http://wood" } }
              - entry: pkg:kitchen/bake@1.0?oven=gas
                placement: { locations: [remote], service: { name: gas, url: "http://gas" } }
            """;
    static final String SPEC_LATER = """
              - entry: pkg:kitchen/bake@1.1
                spec: { description: "A loaf that is baked through, and brown." }
                cases: { address: "pkg:evals/bake@1.1", asks: "pkg:schema/dough@1.0", replies: "pkg:schema/bread@1.0",
                         cases: [ { id: a roll, slice: small, ask: { grams: 50 }, answer: { crust: brown } },
                                  { id: a big loaf, slice: big, ask: { grams: 900 }, answer: { crust: brown } } ] }
              - entry: pkg:kitchen/bake@1.0
                lifecycle: { deprecated: { why: It doesn't say how dark., use: "pkg:kitchen/bake@1.1" } }
            """;
    static final String GAS_LATER = """
              - entry: pkg:kitchen/bake@1.1?oven=gas
                placement: { locations: [remote], service: { name: gas2, url: "http://gas2" } }
              - entry: pkg:kitchen/bake@1.0?oven=gas
                lifecycle: { withdrawn: It burns big loaves. }
            """;
    static final String RULES = """
            rules:
              - { id: replace, when: shadow-withdrawn, propose: shadow-newest, why: It was withdrawn. }
              - { id: newest, when: coming-in-misses-newest, propose: hold, why: It can't do all that is asked. }
              - { id: old, when: coming-in-deprecated, propose: hold, why: It was built for an old one. }
              - { id: differ, when: mismatch, propose: hold, why: They differ. }
              - { id: compare, when: serving-alone-newer, propose: shadow-newest, why: Compare it. }
              - { id: some, when: shadow-newer, gate: 10, propose: canary, weight: 10, why: It matched. }
              - { id: off, when: shadow-older, gate: 10, propose: drop-shadow, why: It isn't needed. }
              - { id: tidy, when: old-spec-not-needed, propose: withdraw-spec, why: Nothing needs it. }
            """;

    @TempDir
    Path dir;
    String catalogue = AT_FIRST;
    RoutingView table;
    EvidenceView evidence;
    final Map<String, List<String>> wrong = new HashMap<>();
    final List<String> appended = new ArrayList<>();
    DecisionLog log;
    RuleGovernor governor;

    @BeforeEach
    void theWoodOvenBakesEverything() throws Exception {
        log = new DecisionLog(dir.resolve("decisions.jsonl"));
        Path rules = Files.writeString(dir.resolve("rules.yaml"), RULES);
        serving(WOOD);
        var observed = new ObservedInventory(() -> table, () -> evidence,
                (url, timeout) -> new HealthCheck(HealthCheck.Status.UP, url, 1L, "200"),
                (url, timeout) -> table.roles().stream().filter(r -> url.equals(r.url())).findFirst()
                        .map(r -> MetaCheck.answered(r.url().substring(7) + "-1", r.address())).orElse(MetaCheck.noAnswer("none")),
                this::view, () -> Instances.NONE, 1, Clock.systemUTC(), Map.of(), dir.resolve("bindings.jsonl"));
        governor = new RuleGovernor(Answers.shown(observed, () -> view().catalogue(), wrong), this::view,
                () -> RuleTable.load(rules), (yaml, source) -> { throw new AssertionError("nothing is applied here"); },
                (cat, entry, aspects, note) -> {
                    appended.add(entry + " " + aspects);
                    return new CatalogueSink.Accepted("9");
                }, Clock.systemUTC()).recording(log);
    }

    CatalogueView view() {
        return new CatalogueView(CatalogueLog.parse(catalogue, dir, "the kitchen's").fold(Address.parse("pkg:catalogue/kitchen"))
                .catalogue(), new CatalogueView.State("pkg:catalogue/kitchen", "5", "local", false, null, null, null, null));
    }

    void askForGas() {
        log.record(Decision.instruction(Instant.now(), "sam", Address.parse("pkg:kitchen/bake?oven=gas"), "Bake with gas"));
    }

    static RoutingView.Role role(String role, String address) {
        return new RoutingView.Role("bake", role, address, "remote",
                address.equals(WOOD) ? "http://wood" : address.equals(GAS) ? "http://gas" : "http://gas2", null);
    }

    void serving(String address) {
        table = new RoutingView(1, "kitchen", List.of(role("serve", address)));
        evidence = new EvidenceView(1, List.of(new EvidenceView.Served(address, "remote", 100)), List.of());
    }

    void comparing(String serving, String other, long matched, EvidenceView.Differed... differed) {
        table = new RoutingView(1, "kitchen", List.of(role("serve", serving), role("shadow", other)));
        evidence = new EvidenceView(1, List.of(new EvidenceView.Served(serving, "remote", 100)),
                List.of(new EvidenceView.Comparison(serving, other, null, null, matched + differed.length, matched,
                        differed.length, differed.length == 0 ? matched : 0, List.of(differed))));
    }

    static EvidenceView.Differed differed(int grams) {
        JsonNode input = Json.MAPPER.createObjectNode().put("grams", grams);
        return new EvidenceView.Differed(input, 1, "brown", "black");
    }

    Proposal proposed() {
        Governor.ProposeResult r = governor.propose(T);
        assertThat(r).as(r.toString()).isInstanceOf(Governor.Proposed.class);
        return ((Governor.Proposed) r).proposal();
    }

    Governor.Holding held() {
        Governor.ProposeResult r = governor.propose(T);
        assertThat(r).as(r.toString()).isInstanceOf(Governor.Holding.class);
        return (Governor.Holding) r;
    }

    @Test
    void whatWasAskedForIsBroughtInThoughItIsNoNewer() {
        assertThat(governor.propose(T)).as("nobody asked").isInstanceOf(Governor.NoChange.class);
        askForGas();
        assertThat(proposed().toRoles()).extracting(RoutingView.Role::address).containsExactly(WOOD, GAS);
        assertThat(proposed().asked()).isEqualTo("\"Bake with gas\" (sam)");
    }

    /** The wood oven already does all that 1.1 says, so the number on the gas one is no reason to change. */
    @Test
    void aHigherNumberIsNoReasonWhenWhatServesAlreadyMeetsIt() {
        catalogue += SPEC_LATER + GAS_LATER;
        assertThat(governor.propose(T)).isInstanceOf(Governor.NoChange.class);
        wrong.put(WOOD + " " + SPEC_1_1, List.of("a big loaf"));
        assertThat(proposed().toRoles()).as("but a loaf it gets wrong is one").extracting(RoutingView.Role::address)
                .containsExactly(WOOD, GAS_1_1);
    }

    @Test
    void aRequestTheyDifferOnThatNoCaseAsksIsOfferedAsOne() {
        askForGas();
        comparing(WOOD, GAS, 50, differed(900), differed(50));
        assertThat(held().rule()).isEqualTo("differ");
        assertThat(held().details()).containsExactly(WOOD + " vs " + GAS + ": 2 of 52 answers differed",
                "no test case of " + SPEC_1_0 + " asks for grams 900: " + WOOD + " says brown, and " + GAS + " says black");
    }

    @Test
    void oneThatMissesTheNewestSpecificationGoesNoFurther() {
        askForGas();
        catalogue += SPEC_LATER;
        wrong.put(GAS + " " + SPEC_1_1, List.of("a big loaf"));
        comparing(WOOD, GAS, 50);
        assertThat(held().rule()).as("even if they have matched so far").isEqualTo("newest");
        assertThat(held().details()).containsExactly(GAS + " got 1 of the 2 test cases of " + SPEC_1_1 + " wrong: a big loaf");
    }

    @Test
    void untilItHasBeenSentTheCasesTheGovernorWaits() {
        askForGas();
        wrong.put(GAS + " " + SPEC_1_0, null);
        comparing(WOOD, GAS, 50);
        assertThat(governor.propose(T)).isEqualTo(new Governor.Waiting(
                List.of(GAS + " hasn't been sent the test cases of " + SPEC_1_0 + " yet")));
        wrong.clear();
        assertThat(proposed().gate()).startsWith("right on 1 of 1 test cases of " + SPEC_1_0 + "; 50 answers in a row matched");
    }

    @Test
    void theFixedOneReplacesTheOneThatWasWithdrawn() {
        askForGas();
        catalogue += SPEC_LATER + GAS_LATER;
        comparing(WOOD, GAS, 50);
        Proposal p = proposed();
        assertThat(p.rule()).isEqualTo("replace");
        assertThat(p.toRoles()).extracting(RoutingView.Role::address).containsExactly(WOOD, GAS_1_1);
    }

    /** And from then on nothing more is said about it. */
    @Test
    void onceItServesWhatWasAskedForTheOldOneIsLetGo() {
        askForGas();
        comparing(GAS, WOOD, 50);
        assertThat(proposed().rule()).isEqualTo("off");
        assertThat(proposed().asked()).isNotNull();
        serving(GAS);
        assertThat(governor.propose(T)).isInstanceOf(Governor.NoChange.class);
    }

    @Test
    void theLastThingAskedForIsWhatCounts() {
        askForGas();
        log.record(Decision.instruction(Instant.now(), "kim", Address.parse("pkg:kitchen/bake?oven=wood"), "Keep the wood oven"));
        assertThat(governor.propose(T)).isInstanceOf(Governor.NoChange.class);
    }

    @Test
    void aDeprecatedSpecificationThatNothingNeedsIsProposedForWithdrawal() {
        catalogue += SPEC_LATER + GAS_LATER;
        serving(GAS_1_1);
        Proposal p = proposed();
        assertThat(p.rule()).isEqualTo("tidy");
        assertThat(p.gate()).isEqualTo("what runs now meets " + SPEC_1_1 + ": " + GAS_1_1);
        assertThat(p.toTable()).isEqualTo(p.fromTable());
        assertThat(governor.approve(p.id(), "sam", T)).isInstanceOf(Governor.Changed.class);
        assertThat(appended).containsExactly(SPEC_1_0
                + " {lifecycle={\"withdrawn\":\"Nothing that runs needs it. Use " + SPEC_1_1 + " instead.\"}}");
        assertThat(log.read().getLast().change()).isEqualTo("catalogue");
    }

    @Test
    void itIsKeptWhileSomethingBuiltForItRunsOrWhatRunsMissesTheNewOne() {
        catalogue += SPEC_LATER + GAS_LATER;
        askForGas();
        log.record(Decision.instruction(Instant.now(), "kim", Address.parse("pkg:kitchen/bake?oven=wood"), "Keep the wood oven"));
        serving(WOOD);
        assertThat(governor.propose(T)).as("the wood oven was built for 1.0").isInstanceOf(Governor.NoChange.class);
        askForGas();
        serving(GAS_1_1);
        wrong.put(GAS_1_1 + " " + SPEC_1_1, List.of("a roll"));
        assertThat(governor.propose(T)).isInstanceOf(Governor.NoChange.class);
    }

    @Test
    void approvalIsRefusedIfSomethingNeedsItAgain() {
        catalogue += SPEC_LATER + GAS_LATER;
        serving(GAS_1_1);
        Proposal p = proposed();
        wrong.put(GAS_1_1 + " " + SPEC_1_1, List.of("a roll"));
        assertThat(governor.approve(p.id(), T)).isInstanceOfSatisfying(Governor.Rejected.class,
                r -> assertThat(r.reason()).contains("may be needed again"));
        assertThat(appended).isEmpty();
    }
}

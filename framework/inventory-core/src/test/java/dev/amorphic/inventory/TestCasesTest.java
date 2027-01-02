package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.expectation.EvalSet;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanResult;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which versions of a specification something that runs meets, shown by their test cases (spec 05, section 54). */
class TestCasesTest {

    static final Address GAS = Address.parse("pkg:kitchen/bake@1.0?oven=gas");
    static final Address WOOD = Address.parse("pkg:kitchen/bake@1.1?oven=wood");
    static final Address BREAD = Address.parse("pkg:kitchen/bake@1.0");
    static final Address GOLDEN = Address.parse("pkg:kitchen/bake@1.1");
    static final Address LOAF = Address.parse("pkg:schema/loaf@1.0");

    /** 1.0 doesn't say how brown, which everybody found out later. The gas oven was built for 1.0. */
    static final Catalogue KNOWN = CatalogueLog.parse("changes:\n  - entry: pkg:kitchen/bake\n"
            + "    about: { kind: capability, description: Bakes dough into bread. }\n"
            + spec("1.0", "baked", "{ id: a roll, slice: small, ask: { grams: 50 }, answer: { bread: roll } }")
            + "    lifecycle: { deprecated: { why: It doesn't say how brown., use: pkg:kitchen/bake@1.1 } }\n"
            + spec("1.1", "baked, golden", "{ id: a roll, slice: small, ask: { grams: 50 }, answer: { bread: roll } },"
                    + " { id: a big loaf, slice: large, ask: { grams: 900 }, answer: { bread: loaf, colour: golden } }")
            + oven(GAS, "remote") + oven(WOOD, "local"), Path.of("."), "the kitchen's")
            .fold(Address.parse("pkg:catalogue/kitchen")).catalogue();

    @TempDir
    Path dir;

    /** Who answers at each place now. */
    final Map<String, String> there = new java.util.concurrent.ConcurrentHashMap<>(Map.of("http://cellar", "gas-1"));
    final List<EvalRunLog.Entry> runs = new ArrayList<>();
    boolean unreadable;
    ObservedInventory inventory;

    static String spec(String version, String how, String cases) {
        return "  - entry: pkg:kitchen/bake@" + version + "\n    spec: { description: Bread. }\n"
                + "    contract:\n      request: pkg:schema/dough@1.0\n      requires: {}\n"
                + "      ensures: { bread: \"pkg:schema/bread@1.0 is " + how + "\" }\n"
                + "    cases: { address: pkg:evals/bake@" + version + ", asks: pkg:schema/dough@1.0,"
                + " replies: pkg:schema/loaf@1.0, cases: [ " + cases + " ] }\n";
    }

    static String oven(Address version, String where) {
        return "  - entry: " + version + "\n    placement: { locations: [" + where + "] }\n";
    }

    InventorySnapshot look() {
        if (inventory == null) {
            var table = new RoutingView(1, "kitchen.yaml", List.of(
                    new RoutingView.Role("bake", "serve", GAS.toString(), "remote", "http://cellar", null)));
            var declared = new Instances(List.of(new Instances.Declared("pkg:instance/gas-1", GAS, "http://cellar"),
                    new Instances.Declared("pkg:instance/gas-2", GAS, "http://attic")));
            inventory = new ObservedInventory(() -> table, () -> new EvidenceView(1, List.of(), List.of()),
                    (url, t) -> there.containsKey(url) ? new HealthCheck(HealthCheck.Status.UP, url, 1L, "200")
                            : new HealthCheck(HealthCheck.Status.DOWN, url, null, "no answer"),
                    (url, t) -> there.containsKey(url) ? MetaCheck.answered(there.get(url), GAS.toString())
                            : MetaCheck.noAnswer("no answer"),
                    () -> CatalogueView.unknown(KNOWN), () -> declared, 0, Clock.systemUTC(), Map.of(),
                    dir.resolve("bindings.jsonl"), null, () -> {
                        if (unreadable) {
                            throw new IllegalStateException("no such page");
                        }
                        return List.copyOf(runs);
                    });
        }
        return ((Inventory.Observed) inventory.observe(Duration.ofSeconds(3))).snapshot();
    }

    /** Sends what is due, to an oven that makes big loaves this colour. */
    InventorySnapshot bake(String colour) {
        for (TestCases.Due due : TestCases.due(KNOWN, look())) {
            runs.add(new EvalRunLog.Entry(Instant.now(), due.cases().run(there.get(due.where()), due.version(), q -> {
                boolean big = q.primary().body().path("grams").asInt() > 500;
                return Envelope.reply(q, new Aspect(LOAF, big ? Envelope.body().put("bread", "loaf").put("colour", colour)
                        : Envelope.body().put("bread", "roll")));
            })));
        }
        return look();
    }

    @Test
    void whatRunsIsSentTheCasesOfEachVersionOnce() {
        assertThat(TestCases.due(KNOWN, look())).extracting(TestCases.Due::cases).extracting(EvalSet::address)
                .extracting(Address::toString).containsExactly("pkg:evals/bake@1.0", "pkg:evals/bake@1.1");
        assertThat(TestCases.due(KNOWN, bake("golden"))).isEmpty();
    }

    @Test
    void anOvenBuiltForTheOldVersionMayMeetTheNewOneToo() {
        InventorySnapshot seen = bake("golden");
        assertThat(seen.shown()).extracting(InventorySnapshot.Shown::spec, InventorySnapshot.Shown::sent,
                InventorySnapshot.Shown::meets).containsExactly(org.assertj.core.groups.Tuple.tuple(BREAD.toString(), 1, true),
                        org.assertj.core.groups.Tuple.tuple(GOLDEN.toString(), 2, true));
        assertThat(seen.met()).isEqualTo(Map.of(GAS, Set.of(BREAD, GOLDEN)));
        assertThat(seen.problems()).isEmpty();
    }

    @Test
    void oneThatGetsACaseWrongMeetsOnlyTheOldVersion() {
        InventorySnapshot seen = bake("black");
        assertThat(seen.met()).isEqualTo(Map.of(GAS, Set.of(BREAD)));
        assertThat(seen.shown().get(1).wrong()).containsExactly("a big loaf");
        assertThat(seen.problems()).as("it never said that it met 1.1").isEmpty();
    }

    @Test
    void oneThatDoesntMeetTheVersionItWasBuiltForIsAProblem() {
        EvalSet bread = EvalSet.read(KNOWN.capabilities().get("bake").specs().get(0).cases());
        look();
        runs.add(new EvalRunLog.Entry(Instant.now(), bread.run("gas-1", GAS, q -> Envelope.error(q, "no gas"))));
        assertThat(look().problems()).containsExactly(GAS + " doesn't meet the version it was built for: it got 1 of the 1"
                + " test cases of " + BREAD + " wrong (a roll)");
    }

    /** What was shown belongs to the oven that showed it. */
    @Test
    void aVersionMeetsOneOnlyIfEveryInstanceOfItThatRunsDoes() {
        bake("golden");
        there.put("http://attic", "gas-2");
        assertThat(look().met()).isEmpty();
        assertThat(TestCases.due(KNOWN, look())).extracting(TestCases.Due::where).containsOnly("http://attic").hasSize(2);
        assertThat(bake("black").met()).isEqualTo(Map.of(GAS, Set.of(BREAD)));
    }

    /** Something else may be there now, whatever it calls itself. */
    @Test
    void oneThatWentAndCameBackShowsItAgain() {
        bake("golden");
        there.clear();
        assertThat(look().shown()).isEmpty();
        there.put("http://cellar", "gas-1");
        InventorySnapshot back = look();
        assertThat(back.met()).isEmpty();
        assertThat(TestCases.due(KNOWN, back)).hasSize(2);
    }

    @Test
    void notBeingAbleToReadTheRunsIsAProblemAndNotAFailure() {
        unreadable = true;
        assertThat(look().problems()).containsExactly(
                "can't read how the running versions did on their test cases: no such page");
    }

    /** Nothing new is planned with what is deprecated, unless it has been shown to do what the newer version says. */
    @Test
    void thePlannerMayUseWhatAnOvenWasShownToDo() {
        Set<Clause> want = Set.of(Clause.parse("pkg:schema/bread@1.0 is baked, golden"));
        CatalogueView book = CatalogueView.unknown(KNOWN);
        assertThat(plan(book, look(), want)).isInstanceOf(PlanResult.NoPlan.class);
        InventorySnapshot seen = bake("golden");
        assertThat(plan(book, seen, want)).isInstanceOfSatisfying(PlanResult.Found.class,
                f -> assertThat(f.plan().addresses()).containsExactly(GAS.toString()));
    }

    private static PlanResult plan(CatalogueView book, InventorySnapshot seen, Set<Clause> want) {
        return dev.amorphic.planner.Planner.plan(Planning.problem("bread", book, seen, Map.of(), want));
    }

    @Test
    void whatRunsInsideTheAppIsSentThemAsWell() {
        var inside = new InventorySnapshot.Placement("bake", "serve", WOOD.toString(), "local", null, null,
                HealthCheck.inProcess());
        var seen = new InventorySnapshot(Instant.now(), 1, "kitchen.yaml", true, List.of(), 0, List.of(inside),
                new EvidenceView(1, List.of(), List.of()), List.of(), List.of());
        assertThat(TestCases.due(KNOWN, seen)).hasSize(2).allSatisfy(d -> {
            assertThat(d.version()).isEqualTo(WOOD);
            assertThat(d.where()).isNull();
        });
        EvalSet bread = EvalSet.read(KNOWN.capabilities().get("bake").specs().get(0).cases());
        var run = bread.run("pkg:instance/bake-1.1?host=kitchen", WOOD, q -> Envelope.reply(q, new Aspect(LOAF,
                Envelope.body().put("bread", "roll"))));
        assertThat(TestCases.shown(KNOWN, List.of(), List.of(inside), List.of(new EvalRunLog.Entry(Instant.now(), run))))
                .singleElement().satisfies(s -> assertThat(s.meets()).isTrue());
    }

    /** What the same version did somewhere else says nothing about the one inside. */
    @Test
    void whatRunsInsideTheAppIsSentThemThoughTheSameVersionRunsOutsideToo() {
        InventorySnapshot seen = bake("golden");
        var inside = new InventorySnapshot.Placement("bake", "shadow", GAS.toString(), "local", null, null,
                HealthCheck.inProcess());
        var both = new InventorySnapshot(seen.observedAt(), seen.generation(), seen.tableSource(), seen.ready(),
                seen.notReadyBecause(), seen.minEvidence(), List.of(inside), seen.evidence(), seen.catalogue(), seen.problems(),
                seen.catalogueCache(), seen.standings(), seen.declared(), seen.whereabouts(), seen.shown());
        assertThat(both.met()).isEmpty();
        assertThat(TestCases.due(KNOWN, both)).hasSize(2).allSatisfy(d -> assertThat(d.where()).isNull());
    }

    @Test
    void theSnapshotIsTheSameToWhoeverReadsItOverHttp() throws Exception {
        InventorySnapshot seen = bake("black");
        InventorySnapshot read = Json.MAPPER.readValue(Json.MAPPER.writeValueAsString(seen), InventorySnapshot.class);
        assertThat(read.shown()).isEqualTo(seen.shown());
        assertThat(read.met()).isEqualTo(seen.met());
    }
}

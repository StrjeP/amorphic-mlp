package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Resolution;
import dev.amorphic.planner.Action;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a version has to do, apart from anything that does it (spec 05, section 52). Neutral examples only. */
class CatalogueSpecTest {

    static final Address HERE = Address.parse("pkg:catalogue/kitchen");
    static final Address SPEC_1_0 = Address.parse("pkg:kitchen/bake@1.0");
    static final Address SPEC_1_1 = Address.parse("pkg:kitchen/bake@1.1");
    static final Address GAS_1_0 = Address.parse("pkg:kitchen/bake@1.0?oven=gas");
    static final Address WOOD_1_1 = Address.parse("pkg:kitchen/bake@1.1?oven=wood");

    /** Two versions of what baking is, and an oven for each that gives no contract of its own. */
    static final String BASE = "changes:\n" + """
              - entry: pkg:kitchen/bake
                about: { kind: capability, description: Bakes dough into bread. }
            """ + spec("1.0", "baked") + spec("1.1", "baked, golden") + oven("1.0", "gas") + oven("1.1", "wood");

    @TempDir
    Path dir;

    static String spec(String version, String how) {
        return "  - entry: pkg:kitchen/bake@" + version + "\n"
                + "    spec: { description: \"Dough in, bread out: " + how + ".\" }\n" + contract(how);
    }

    static String contract(String how) {
        return "    contract:\n"
                + "      request: pkg:schema/bake-request@1.0\n"
                + "      requires: { dough: pkg:schema/dough@1.0 }\n"
                + "      ensures: { bread: \"pkg:schema/bread@1.0 is " + how + "\" }\n";
    }

    static String oven(String version, String oven) {
        return "  - entry: pkg:kitchen/bake@" + version + "?oven=" + oven + "\n"
                + "    placement: { locations: [local] }\n";
    }

    private CatalogueCopy read(String log) {
        return CatalogueLog.parse(log, dir, "test").fold(HERE);
    }

    private static List<String> ensures(Catalogue c, Address version) {
        return c.find("bake", version).orElseThrow().contract().ensures().values().stream()
                .flatMap(clause -> clause.conditions().stream()).toList();
    }

    @Test
    void aBuildHasTheContractOfItsVersion() {
        Catalogue c = read(BASE).catalogue();
        assertThat(ensures(c, GAS_1_0)).containsExactly("baked");
        assertThat(ensures(c, WOOD_1_1)).containsExactly("baked", "golden");
        assertThat(c.capabilities().get("bake").specs()).extracting(Catalogue.Spec::description)
                .containsExactly("Dough in, bread out: baked.", "Dough in, bread out: baked, golden.");
    }

    @Test
    void aSpecificationIsNeverChosenOrPlannedWith() {
        CatalogueCopy copy = read(BASE + spec("1.2", "baked, golden, crisp"));
        // 1.2 is the newest, but nobody has built it.
        for (String request : List.of("pkg:kitchen/bake@1.*", "pkg:kitchen/bake", "pkg:kitchen/bake@1.1")) {
            assertThat(copy.lookup(Lookup.of(Address.parse(request))).chosen()).as(request).isEqualTo(WOOD_1_1);
            assertThat(copy.catalogue().resolve(Address.parse(request))).as(request)
                    .isInstanceOfSatisfying(Resolution.Resolved.class,
                            r -> assertThat(r.candidate().address()).isEqualTo(WOOD_1_1));
        }
        Answer unbuilt = copy.lookup(Lookup.of(Address.parse("pkg:kitchen/bake@1.2")));
        assertThat(unbuilt.chosen()).isNull();
        assertThat(unbuilt.noMatch()).contains("nothing matches pkg:kitchen/bake@1.2");
        assertThat(copy.catalogue().actions()).extracting(Action::address).containsExactly(GAS_1_0, WOOD_1_1);
        assertThat(copy.catalogue().versions("bake")).extracting(Catalogue.Version::address)
                .containsExactly(GAS_1_0, WOOD_1_1);
    }

    @Test
    void aSpecificationSaysNothingAboutWhereItRuns() {
        assertThatThrownBy(() -> read(BASE + "  - entry: pkg:kitchen/bake@1.1\n"
                + "    placement: { locations: [local] }\n")).hasMessageContaining("a spec has no aspect 'placement'");
        assertThatThrownBy(() -> read(BASE + "  - entry: pkg:kitchen/bake@1.2?oven=gas\n"
                + "    spec: { description: Crisp. }\n")).hasMessageContaining("its address is pkg:kitchen/bake@1.2");
        assertThatThrownBy(() -> read(BASE + """
                  - entry: pkg:kitchen/bake@1.2
                    placement: { locations: [local] }
                  - entry: pkg:kitchen/bake@1.2
                    spec: { description: Crisp. }
                """)).hasMessageContaining("already here as something that runs");
    }

    @Test
    void whatItSaysNeverChangesAndALaterVersionKeepsIt() {
        assertThatThrownBy(() -> read(BASE + spec("1.1", "baked, golden, crisp")))
                .hasMessageContaining("publish a new version");
        assertThatThrownBy(() -> read(BASE + spec("1.2", "baked"))).hasMessageContaining(
                "pkg:kitchen/bake@1.2 cannot stand in for pkg:kitchen/bake@1.1").hasMessageContaining("golden");
    }

    @Test
    void aBuildWithAContractOfItsOwnIsHeldToItsVersions() {
        assertThat(ensures(read(BASE + oven("1.1", "gas") + contract("baked, golden, quick")).catalogue(),
                Address.parse("pkg:kitchen/bake@1.1?oven=gas"))).containsExactly("baked", "golden", "quick");
        assertThatThrownBy(() -> read(BASE + oven("1.1", "gas") + contract("baked"))).hasMessageContaining(
                "pkg:kitchen/bake@1.1?oven=gas cannot stand in for pkg:kitchen/bake@1.1").hasMessageContaining("golden");
    }

    @Test
    void anAnswerBringsTheSpecificationHoweverLittleWasAsked() {
        CatalogueCopy copy = read(BASE);
        Answer whole = sent(copy.lookup(Lookup.of(WOOD_1_1)));
        assertThat(whole.wire()).extracting(Entry::address).containsExactlyInAnyOrder(
                Address.parse("pkg:kitchen/bake"), SPEC_1_1, WOOD_1_1);
        assertThat(ensures(whole.entries(), WOOD_1_1)).containsExactly("baked", "golden");

        Answer little = sent(copy.lookup(Lookup.of(Address.parse("pkg:kitchen/bake@1.*")).only(Aspects.PLACEMENT)));
        assertThat(little.chosen()).isEqualTo(WOOD_1_1);
        assertThat(little.entries().versions("bake")).extracting(Catalogue.Version::address)
                .containsExactly(GAS_1_0, WOOD_1_1);

        Answer byName = sent(copy.lookup(Lookup.tooling(SPEC_1_0)));
        assertThat(byName.wire()).extracting(Entry::address).contains(SPEC_1_0, GAS_1_0);
        assertThat(ensures(copy.listing().catalogue(), GAS_1_0)).containsExactly("baked");
        assertThat(copy.listing().entries()).extracting(Entry::address).contains(SPEC_1_0, SPEC_1_1);
    }

    /** As a reader of another catalogue gets it. */
    private static Answer sent(Answer a) {
        return CatalogueJson.readAnswer(CatalogueJson.answer(a).toString());
    }

    @Test
    void aBuildInAnotherCatalogueHasTheSpecificationToo() {
        Catalogue workshop = read("""
                changes:
                  - entry: pkg:kitchen/bake
                    about: { kind: capability, description: Bakes dough into bread. }
                """ + oven("1.1", "solar")).catalogue();
        Address solar = Address.parse("pkg:kitchen/bake@1.1?oven=solar");
        assertThat(workshop.find("bake", solar).orElseThrow().contract()).isNull();
        assertThat(ensures(Catalogue.join(read(BASE).catalogue(), workshop), solar)).containsExactly("baked", "golden");
    }

    /** 1.0 says too little, so 1.1 is the one to use. */
    static String lifecycle(String version, String body) {
        return "  - entry: pkg:kitchen/bake@" + version + "\n    lifecycle: " + body + "\n";
    }

    static final String DEPRECATED = lifecycle("1.0",
            "{ deprecated: { why: It doesn't say how brown., use: pkg:kitchen/bake@1.1 } }");

    @Test
    void whatWasBuiltForADeprecatedVersionIsDeprecatedTooAndCanStillBeAskedFor() {
        CatalogueCopy copy = read(BASE + DEPRECATED);
        Catalogue.Version gas = copy.catalogue().find("bake", GAS_1_0).orElseThrow();
        assertThat(gas.isWithdrawn()).isFalse();
        assertThat(gas.deprecated()).isEqualTo(new Catalogue.Deprecated("It doesn't say how brown.", SPEC_1_1));
        assertThat(gas.action().orElseThrow().deprecated()).isTrue();
        assertThat(copy.catalogue().find("bake", WOOD_1_1).orElseThrow().deprecated()).isNull();

        Answer exactly = sent(copy.lookup(Lookup.of(SPEC_1_0)));
        assertThat(exactly.chosen()).isEqualTo(GAS_1_0);
        assertThat(exactly.warnings()).containsExactly(GAS_1_0 + " was built for version 1.0, which is deprecated: It doesn't"
                + " say how brown. Use version 1.1 instead.");
        assertThat(copy.lookup(Lookup.of(Address.parse("pkg:kitchen/bake@1.*"))).warnings()).isEmpty();
    }

    @Test
    void aWithdrawnVersionTakesItsBuildsWithIt() {
        CatalogueCopy copy = read(BASE + lifecycle("1.0", "{ withdrawn: It burns. }"));
        assertThat(copy.catalogue().find("bake", GAS_1_0).orElseThrow().withdrawn())
                .isEqualTo("version 1.0 of it was withdrawn: It burns.");
        assertThat(copy.lookup(Lookup.of(Address.parse("pkg:kitchen/bake@1.*?oven=gas"))).chosen()).isNull();
        // Withdrawing is how a mistake is put right, so a later version needn't keep to it.
        read(BASE + lifecycle("1.1", "{ withdrawn: Nobody wants it golden. }") + spec("1.2", "baked"));
    }

    @Test
    void whoeverIsToldNotToUseOneIsToldWhatToUse() {
        assertThatThrownBy(() -> read(BASE + lifecycle("1.0", "{ deprecated: { why: Too vague. } }")))
                .hasMessageContaining("use");
        for (String use : List.of("pkg:kitchen/bake@1.0", "pkg:kitchen/bake@1.7", "pkg:kitchen/bake@1.1?oven=wood",
                "pkg:kitchen/bake")) {
            assertThatThrownBy(() -> read(BASE + lifecycle("1.0", "{ deprecated: { why: Too vague., use: \"" + use + "\" } }")))
                    .as(use).hasMessageContaining("which isn't another specification of the same thing here");
        }
        assertThatThrownBy(() -> read(BASE + "  - entry: " + GAS_1_0 + "\n"
                + "    lifecycle: { deprecated: { why: Too vague., use: pkg:kitchen/bake@1.1 } }\n"))
                .as("only a specification is deprecated").hasMessageContaining("lifecycle");
    }

    static String cases(String version, String body) {
        return "  - entry: pkg:kitchen/bake@" + version + "\n    cases: " + body + "\n";
    }

    static final String ROLL = "{ address: pkg:evals/bake@1.0, asks: pkg:schema/dough@1.0, replies: pkg:schema/bread@1.0,"
            + " cases: [ { id: a roll, slice: small, ask: { grams: 50 }, answer: { bread: roll } } ] }";

    /** They show whether something meets it, so they are as fixed as what they are about. */
    @Test
    void aSpecificationHasItsTestCasesInTheLogOrInAFile() throws IOException {
        Catalogue.Spec written = read(BASE + cases("1.0", ROLL)).catalogue().capabilities().get("bake").specs().get(0);
        assertThat(written.cases().path("address").asText()).isEqualTo("pkg:evals/bake@1.0");

        Files.writeString(dir.resolve("roll.json"), written.cases().toString());
        CatalogueCopy copy = read(BASE + cases("1.0", "{ file: roll.json }"));
        assertThat(copy.catalogue().capabilities().get("bake").specs().get(0)).isEqualTo(written);
        assertThat(copy.catalogue().capabilities().get("bake").specs().get(1).cases()).isNull();

        assertThatThrownBy(() -> read(BASE + cases("1.0", ROLL) + cases("1.0", ROLL.replace("50", "60"))))
                .hasMessageContaining("changes the cases of " + SPEC_1_0);
        assertThatThrownBy(() -> read(BASE + cases("1.0", "{ file: gone.json }")))
                .hasMessageContaining("its cases are in gone.json, which doesn't exist");
        Files.writeString(dir.resolve("roll.json"), "a roll");
        assertThatThrownBy(() -> read(BASE + cases("1.0", "{ file: roll.json }"))).hasMessageContaining("which isn't JSON");
        assertThatThrownBy(() -> read(BASE + cases("1.0", ROLL.replace("answer", "maybe")))).hasMessageContaining("answer");
        assertThatThrownBy(() -> read(BASE + cases("1.0", ROLL.replace("bake@1.0", "bake")))).hasMessageContaining("address");
    }

    @Test
    void oneThatIsKnownToMeetTheNewerVersionIsNotDeprecatedAndDoesWhatItSays() {
        Catalogue c = read(BASE + DEPRECATED).catalogue();
        Map<Address, Set<Address>> both = Map.of(GAS_1_0, Set.of(SPEC_1_0, SPEC_1_1));

        assertThat(c.knowing(both).find("bake", GAS_1_0).orElseThrow().deprecated()).isNull();
        Action gas = action(c.actions(both));
        assertThat(gas.deprecated()).isFalse();
        assertThat(gas.contract().ensures().get("bread").conditions()).containsExactly("baked", "golden");
        // What the catalogue says of it hasn't changed, so nothing else is held to what it turned out to do.
        assertThat(gas.listed()).isEqualTo(action(c.actions()).contract());

        for (Map<Address, Set<Address>> less : List.of(Map.<Address, Set<Address>>of(), Map.of(GAS_1_0, Set.of(SPEC_1_0)))) {
            assertThat(c.knowing(less).find("bake", GAS_1_0).orElseThrow().deprecated()).isNotNull();
            assertThat(action(c.actions(less))).isEqualTo(action(c.actions()));
        }
    }

    @Test
    void meetingAnotherDeprecatedVersionOrAnotherMajorChangesNothing() {
        Catalogue c = read(BASE + DEPRECATED + spec("1.2", "baked, golden") + spec("2.0", "baked")
                + lifecycle("1.1", "{ deprecated: { why: No., use: pkg:kitchen/bake@1.2 } }")).catalogue();
        Map<Address, Set<Address>> met = Map.of(GAS_1_0, Set.of(SPEC_1_1, Address.parse("pkg:kitchen/bake@2.0")));
        assertThat(action(c.actions(met))).isEqualTo(action(c.actions()));
    }

    private static Action action(List<Action> actions) {
        return actions.stream().filter(a -> a.address().equals(GAS_1_0)).findFirst().orElseThrow();
    }

    @Test
    void readersHearAboutEachBuildWhenASpecificationIsDeprecated() {
        CatalogueLog log = CatalogueLog.parse(BASE + DEPRECATED, dir, "test");
        assertThat(log.changedAfter(5, log.fold(HERE))).containsExactly(SPEC_1_0, GAS_1_0);
    }

    @Test
    void readersHearAboutEachBuildWhenASpecificationArrives() throws IOException {
        Path store = dir.resolve("catalogue.yaml");
        String before = "changes:\n  - entry: pkg:kitchen/bake\n    about: { kind: capability }\n" + oven("1.0", "gas");
        Files.writeString(store, before + spec("1.0", "baked"));
        CatalogueLog log = CatalogueLog.read(store);
        assertThat(log.changedAfter(2, log.fold(HERE))).containsExactly(SPEC_1_0, GAS_1_0);
    }
}

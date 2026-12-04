package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PlannerTest {

    static Stream<ProblemYaml> cases() {
        return Stream.of("bread.yaml", "proved-dough.yaml", "shortest.yaml", "breakfast.yaml", "no-yeast.yaml",
                "versions.yaml", "oven-not-running.yaml").map(ProblemYaml::load);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void answersEachCaseAsExpected(ProblemYaml c) {
        PlanResult result = Planner.plan(c.problem());

        if (c.expect().has("no-plan")) {
            var expected = c.expect().path("no-plan");
            var noPlan = (PlanResult.NoPlan) result;
            assertThat(noPlan.unreachable()).isEqualTo(ProblemYaml.clauses(expected.path("unreachable")));
            assertThat(noPlan.missing()).isEqualTo(ProblemYaml.clauses(expected.path("missing")));
            assertThat(noPlan.wouldHelp()).containsExactlyElementsOf(ProblemYaml.addresses(expected.path("would-help")));
            return;
        }
        Plan plan = ((PlanResult.Found) result).plan();
        assertThat(plan.faults(c.problem())).as("a found plan always checks out").isEmpty();
        assertThat(plan.catalogueVersion()).isEqualTo("test:" + c.name());
        if (c.expect().has("plan")) {
            assertThat(plan.addresses()).isEqualTo(ProblemYaml.texts(c.expect().path("plan")));
        }
        if (c.expect().has("steps")) {
            assertThat(plan.steps()).hasSize(c.expect().path("steps").asInt());
        }
    }

    @Test
    void alreadyHavingWhatIsWantedIsAnEmptyPlan() {
        Clause bread = Clause.parse("pkg:schema/bread@1.0");
        PlanResult result = Planner.plan(new Problem(Map.of("bread", bread), Set.of(bread), List.of(), Set.of(), "test"));
        assertThat(((PlanResult.Found) result).plan().steps()).isEmpty();
    }

    @Test
    void theCheckerNamesTheClauseAStepWasMissing() {
        Problem problem = ProblemYaml.load("bread.yaml").problem();
        Action mix = problem.action("pkg:amorphic/mix@1.0").orElseThrow();
        Action prove = problem.action("pkg:amorphic/prove@1.0").orElseThrow();
        Action bake = problem.action("pkg:amorphic/bake@1.0").orElseThrow();

        assertThat(new Plan(List.of(mix, bake), "test").faults(problem)).containsExactly(
                "step 2, pkg:amorphic/bake@1.0, requires pkg:schema/dough@1.0 is proved, which nothing earlier ensures");
        assertThat(new Plan(List.of(mix, prove), "test").faults(problem)).containsExactly(
                "the plan ends without pkg:schema/bread@1.0");
    }

    @Test
    void theCheckerRefusesAVersionThePlannerMayNotUse() {
        Problem problem = ProblemYaml.load("versions.yaml").problem();
        Action withdrawn = problem.action("pkg:amorphic/prove@1.2").orElseThrow();
        Action mix = problem.action("pkg:amorphic/mix@1.0").orElseThrow();
        assertThat(new Plan(List.of(mix, withdrawn), "test").faults(problem)).first().asString()
                .startsWith("step 2, pkg:amorphic/prove@1.2, is not a version the planner may use");
    }

    @Test
    void aBareClauseHoldsWhateverTheConditionButAConditionNeedsItsFact() {
        Facts proved = Facts.of(Set.of(Clause.parse("pkg:schema/dough@1.0 is proved")));
        Facts plain = Facts.of(Set.of(Clause.parse("pkg:schema/dough@1.0")));

        assertThat(proved.satisfy(Clause.parse("pkg:schema/dough@1.0"))).isTrue();
        assertThat(plain.satisfy(Clause.parse("pkg:schema/dough@1.0 is proved"))).isFalse();
        assertThat(proved.satisfy(Clause.parse("pkg:schema/dough@1.0 is risen"))).isFalse();
    }

    @Test
    void clausesReadAndPrintTheSame() {
        assertThat(Clause.parse("pkg:schema/dough@1.0 is proved")).hasToString("pkg:schema/dough@1.0 is proved");
        assertThat(Clause.parse("pkg:schema/dough@1.0").condition()).isEmpty();
    }

    // Meyer's subcontracting rule: a later version requires no more and ensures no less.

    static final Address PROVE_REQUEST = Address.parse("pkg:schema/prove-request@1.0");

    /** Fields to clauses, from pairs: field, clause, field, clause... */
    static Map<String, Clause> fields(String... pairs) {
        Map<String, Clause> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            out.put(pairs[i], Clause.parse(pairs[i + 1]));
        }
        return out;
    }

    static Contract contract(Map<String, Clause> requires, Map<String, Clause> ensures) {
        return new Contract(PROVE_REQUEST, requires, ensures);
    }

    static final Contract PROVE_1_0 = contract(fields("dough", "pkg:schema/dough@1.0"),
            fields("dough", "pkg:schema/dough@1.0 is proved"));

    @Test
    void aVersionThatRequiresLessAndEnsuresMoreMayStandIn() {
        Contract better = contract(fields(), fields("dough", "pkg:schema/dough@1.0 is proved", "cover", "pkg:schema/cloth@1.0"));
        assertThat(better.substitutionFaults(PROVE_1_0)).isEmpty();
    }

    @Test
    void aVersionThatRequiresMoreOrEnsuresLessMayNot() {
        Contract needsWarmth = contract(fields("dough", "pkg:schema/dough@1.0", "kitchen", "pkg:schema/kitchen@1.0 is warm"),
                fields("dough", "pkg:schema/dough@1.0"));
        assertThat(needsWarmth.substitutionFaults(PROVE_1_0)).containsExactly(
                "requires more: kitchen (pkg:schema/kitchen@1.0 is warm)",
                "ensures less: dough (pkg:schema/dough@1.0 is proved)");
    }

    @Test
    void requiringAConditionWhereTheEarlierTookAnyIsRequiringMore() {
        Contract fussy = contract(fields("dough", "pkg:schema/dough@1.0 is rested"), fields("dough", "pkg:schema/dough@1.0 is proved"));
        assertThat(fussy.substitutionFaults(PROVE_1_0)).containsExactly("requires more: dough (pkg:schema/dough@1.0 is rested)");
    }

    @Test
    void aVersionSentADifferentRequestMayNotStandIn() {
        Contract other = new Contract(Address.parse("pkg:schema/prove-request@2.0"), PROVE_1_0.requires(), PROVE_1_0.ensures());
        assertThat(other.substitutionFaults(PROVE_1_0)).containsExactly(
                "is sent pkg:schema/prove-request@2.0 instead of pkg:schema/prove-request@1.0");
    }

    @Test
    void aCatalogueWhoseVersionsBreakTheirContractIsRefused() {
        Contract weaker = contract(fields("dough", "pkg:schema/dough@1.0"), fields("dough", "pkg:schema/dough@1.0"));
        List<Action> actions = List.of(Action.of("pkg:amorphic/prove@1.0", PROVE_1_0), Action.of("pkg:amorphic/prove@1.1", weaker));
        assertThatThrownBy(() -> new Problem(Map.of(), Set.of(Clause.parse("pkg:schema/dough@1.0 is proved")),
                actions, Set.of(), "test"))
                .hasMessageContaining("pkg:amorphic/prove@1.1 cannot stand in for pkg:amorphic/prove@1.0: ensures less");
    }

    @Test
    void aNewMajorVersionMayChangeTheContractAndWithdrawingPutsAMistakeRight() {
        Contract weaker = contract(fields("dough", "pkg:schema/dough@1.0"), fields("dough", "pkg:schema/dough@1.0"));
        Action withdrawn = new Action(Address.parse("pkg:amorphic/prove@1.1"), weaker, Optional.of("dropped a promise"), false);
        List<Action> actions = List.of(Action.of("pkg:amorphic/prove@1.0", PROVE_1_0), withdrawn,
                Action.of("pkg:amorphic/prove@2.0", weaker));
        assertThat(Problem.contractFaults(actions)).isEmpty();
    }

    @Test
    void addressesMustBePinned() {
        assertThatThrownBy(() -> Clause.parse("pkg:schema/flour@1.*")).hasMessageContaining("pkg:schema/flour@1.*");
        assertThatThrownBy(() -> Action.of("pkg:amorphic/mix@1.*", PROVE_1_0)).hasMessageContaining("names its version");
    }

    @Test
    void eachImplementationIsChosenOnItsOwn() {
        Contract c = contract(fields(), fields("dough", "pkg:schema/dough@1.0"));
        List<Action> actions = List.of(Action.of("pkg:amorphic/mix@1.0?lang=python", c),
                Action.of("pkg:amorphic/mix@1.1?lang=java", c), Action.of("pkg:amorphic/mix@1.2?lang=java", c));
        Set<Address> all = Set.copyOf(actions.stream().map(Action::address).toList());
        Problem problem = new Problem(Map.of(), Set.of(Clause.parse("pkg:schema/dough@1.0")), actions, all, "test");
        assertThat(problem.usable()).extracting(Action::toString)
                .containsExactly("pkg:amorphic/mix@1.0?lang=python", "pkg:amorphic/mix@1.2?lang=java");
    }
}

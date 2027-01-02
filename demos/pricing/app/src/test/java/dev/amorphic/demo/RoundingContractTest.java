package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.expectation.EvalSet;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * How half a penny is rounded is part of what a converter must do, since version 1.1. The contracts say so, and the version's test
 * cases can tell a converter that does it from one that doesn't: Java 1.0 passed every case there was, and was wrong.
 */
class RoundingContractTest {

    static final String RULE = "rounded-half-even";
    static final Address BATCH = Address.parse("pkg:amorphic/batch-convert@1.0?lang=java");
    static final Address JAVA = Address.parse("pkg:amorphic/pricing-calc@1.1?lang=java");
    static final Address HERE = Address.parse("pkg:catalogue/published");
    static final Catalogue CATALOGUE = Catalogue.load(Path.of("../run/catalogue.yaml"));
    static final List<Action> ACTIONS = CATALOGUE.actions();

    /** The first version of the specification had a gap, and the second closed it. Python was built for the first. */
    @Test
    void theRuleArrivesWithVersion1_1() {
        assertThat(ensured(Address.parse("pkg:amorphic/pricing-calc@1.0?lang=python"))).containsExactly("converted");
        assertThat(ensured(JAVA)).containsExactly("converted", RULE);
        assertThat(ensured(BATCH)).containsExactly("converted", RULE);
        assertThat(CATALOGUE.capabilities().get("pricing-calc").specs()).extracting(s -> s.address().toString())
                .containsExactly("pkg:amorphic/pricing-calc@1.0", "pkg:amorphic/pricing-calc@1.1");
    }

    private static List<String> ensured(Address version) {
        return ACTIONS.stream().filter(a -> a.address().equals(version)).findFirst().orElseThrow().contract().ensures()
                .entrySet().stream().filter(e -> e.getKey().startsWith("amount"))
                .flatMap(e -> e.getValue().conditions().stream()).toList();
    }

    /** A faster converter that rounds another way would change customers' totals, so it is never planned with. */
    @Test
    void aConverterThatDoesNotSayItRoundsThisWayIsNotUsedForTheAccountReport() throws IOException {
        assertThat(plan(ACTIONS)).isInstanceOfSatisfying(PlanResult.Found.class,
                f -> assertThat(f.plan().steps()).extracting(Action::address).contains(BATCH));

        assertThat(plan(silentOnRounding(BATCH))).isInstanceOfSatisfying(PlanResult.NoPlan.class,
                none -> assertThat(none.missing()).anyMatch(c -> c.conditions().contains(RULE)));
    }

    /** What 1.1 says it does, every build of it and every later 1.x has to do as well. */
    @Test
    void theRuleCanNotBeDroppedAgain() throws IOException {
        String log = Files.readString(Path.of("../run/catalogue.yaml"));
        for (String dropped : List.of("pkg:amorphic/pricing-calc@1.1?lang=rust", "pkg:amorphic/pricing-calc@1.2?lang=java")) {
            String without = log + "\n  - entry: " + dropped + "\n    contract:\n"
                    + "      request: pkg:schema/pricing-calc-convert-request@1.0\n"
                    + "      requires: { amount: pkg:schema/amount@1.0, from: pkg:schema/currency@1.0 is source,"
                    + " to: pkg:schema/currency@1.0 is target }\n"
                    + "      ensures: { amount: pkg:schema/amount@1.0 is converted, currency: pkg:schema/currency@1.0 is target }\n";
            assertThatThrownBy(() -> CatalogueLog.parse(without, Path.of("../run"), "test").fold(HERE))
                    .hasMessageContaining(dropped + " cannot stand in for pkg:amorphic/pricing-calc@1.1").hasMessageContaining(RULE);
        }
    }

    @Test
    void onlyTheCasesOf1_1CanTellTheRuleFromRoundingUp() {
        assertThat(wrongWhen(RoundingMode.HALF_UP, "1.0")).isEmpty();
        assertThat(wrongWhen(RoundingMode.HALF_UP, "1.1")).containsExactly("732.98 GBP to USD");
        assertThat(wrongWhen(RoundingMode.HALF_EVEN, "1.0")).isEmpty();
        assertThat(wrongWhen(RoundingMode.HALF_EVEN, "1.1")).isEmpty();
    }

    /** What was agreed for 1.0 still holds, so whatever meets 1.1 meets 1.0 too. */
    @Test
    void everyCaseOf1_0IsACaseOf1_1() {
        assertThat(cases("1.1").cases()).containsAll(cases("1.0").cases()).hasSize(cases("1.0").cases().size() + 1);
    }

    private static EvalSet cases(String version) {
        return EvalSet.read(CATALOGUE.capabilities().get("pricing-calc").specs().stream()
                .filter(s -> s.address().toString().endsWith("@" + version)).findFirst().orElseThrow().cases());
    }

    /** The cases of this version that a converter which rounds this way would get wrong. */
    private static List<String> wrongWhen(RoundingMode rounds, String version) {
        Map<String, String> rates = Map.of("GBP:USD", "1.25", "EUR:USD", "1.05", "GBP:EUR", "1.19");
        return cases(version).cases().stream().filter(c -> {
            BigDecimal exact = new BigDecimal(c.ask().path("amount").asText()).multiply(new BigDecimal(
                    rates.get(c.ask().path("from").asText() + ":" + c.ask().path("to").asText())));
            return !exact.setScale(2, rounds).toPlainString().equals(c.answer().path("amount").asText());
        }).map(EvalSet.Case::id).toList();
    }

    /** The catalogue's contracts, but this version's no longer says how it rounds. */
    private static List<Action> silentOnRounding(Address version) {
        return ACTIONS.stream().map(a -> {
            if (!a.address().equals(version)) {
                return a;
            }
            Map<String, Clause> ensures = new LinkedHashMap<>();
            a.contract().ensures().forEach((field, c) -> ensures.put(field, Clause.of(c.schema(),
                    c.conditions().stream().filter(name -> !name.equals(RULE)).toList())));
            Contract c = a.contract();
            return Action.of(version.toString(),
                    new Contract(c.request(), c.requires(), ensures, c.kind(), c.keeps()));
        }).toList();
    }

    private static PlanResult plan(List<Action> actions) throws IOException {
        Problems.Problem p = new Problems(Path.of("../run/problems.yaml")).find("account-value").orElseThrow();
        Set<Address> running = Set.of(Address.parse("pkg:amorphic/positions@1.0?lang=java"), BATCH, JAVA,
                Address.parse("pkg:amorphic/sum@1.0?lang=java"));
        return Planner.plan(new Problem(p.name(), p.have(), p.want(), actions, running, "1"));
    }
}

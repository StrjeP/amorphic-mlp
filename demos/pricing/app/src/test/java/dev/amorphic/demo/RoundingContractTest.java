package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Contract;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * How half a penny is rounded is part of what a converter must do. The contracts say so, and the shared cases can
 * tell a converter that does it from one that doesn't: Java 1.0 passed every case there was, and was wrong.
 */
class RoundingContractTest {

    static final String RULE = "rounded-half-even";
    static final Address BATCH = Address.parse("pkg:amorphic/batch-convert@1.0?lang=java");
    static final Address JAVA = Address.parse("pkg:amorphic/pricing-calc@1.1?lang=java");
    static final List<Action> ACTIONS = Catalogue.load(Path.of("../run/catalogue.yaml")).actions();

    @Test
    void everyConverterInUseSaysHowItRounds() {
        List<Action> converters = ACTIONS.stream().filter(a -> a.withdrawn().isEmpty() && a.contract().ensures()
                .values().stream().anyMatch(c -> c.conditions().contains("converted"))).toList();
        assertThat(converters).extracting(a -> a.address().toString()).containsExactlyInAnyOrder(
                "pkg:amorphic/pricing-calc@1.0?lang=python", JAVA.toString(), BATCH.toString());
        assertThat(converters).allSatisfy(a -> assertThat(a.contract().ensures().values())
                .anyMatch(c -> c.conditions().containsAll(Set.of("converted", RULE))));
    }

    /** A faster converter that rounds another way would change customers' totals, so it is never planned with. */
    @Test
    void aConverterThatDoesNotSayItRoundsThisWayIsNotUsedForTheAccountReport() throws IOException {
        assertThat(plan(ACTIONS)).isInstanceOfSatisfying(PlanResult.Found.class,
                f -> assertThat(f.plan().steps()).extracting(Action::address).contains(BATCH));

        assertThat(plan(silentOnRounding(BATCH))).isInstanceOfSatisfying(PlanResult.NoPlan.class,
                none -> assertThat(none.missing()).anyMatch(c -> c.conditions().contains(RULE)));
    }

    /** What 1.0 says it does, every later 1.x has to do as well. */
    @Test
    void aLaterVersionMayNotDropTheRule() {
        assertThat(Problem.contractFaults(ACTIONS)).isEmpty();
        assertThat(Problem.contractFaults(silentOnRounding(JAVA))).singleElement().asString()
                .contains(JAVA.toString()).contains(RULE);
    }

    @Test
    void theSharedCasesCanTellTheRuleFromRoundingUp() throws IOException {
        JsonNode golden = new ObjectMapper().readTree(Path.of(System.getProperty("golden.vectors")).toFile());
        assertThat(golden.path("rounding").asText()).isEqualTo("HALF_EVEN");
        assertThat(golden.path("cases")).anyMatch(c -> {
            BigDecimal exact = new BigDecimal(c.path("amount").asText()).multiply(new BigDecimal(
                    golden.path("rates").path(c.path("from").asText() + ":" + c.path("to").asText()).asText()));
            return !exact.setScale(2, RoundingMode.HALF_UP).equals(new BigDecimal(c.path("expected").asText()));
        });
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

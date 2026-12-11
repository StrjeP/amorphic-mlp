package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: the kitchen's bill by table. A fix stops charging for tap water: the bill's {@code total} is meant
 * to differ, by what the tap-water orders came to; nothing else is.
 */
class DiffersTest {

    static final Differs TAP_WATER = Differs.read(ExpectationTest.json("""
            { "description": "Tap water is free, not charged.", "columns": ["total"], "rule": "drink = tap" }"""));

    static Map<String, String> bill(String table, String covers, String total) {
        return Map.of("day", "2026-12-12", "table", table, "covers", covers, "total", total);
    }

    static final List<String> KEY = List.of("day", "table");

    @Test
    void aRowTheRuleAccountsForIsExpected() {
        List<Differs.Row> rows = TAP_WATER.classify("2026-12-12", KEY,
                List.of(bill("1", "2", "40.00"), bill("2", "4", "80.00")),
                List.of(bill("1", "2", "37.00"), bill("2", "4", "80.00")),
                Map.of("2026-12-12, 1", Map.of("total", new BigDecimal("-3.00"))));

        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r.key()).isEqualTo("2026-12-12, 1");
            assertThat(r.kind()).isEqualTo(Differs.Kind.EXPECTED);
            assertThat(r.why()).isEqualTo("total moved by -3.00; drink = tap accounts for -3.00");
        });
        assertThat(TAP_WATER.selects(Map.of("drink", "tap"))).isTrue();
        assertThat(TAP_WATER.selects(Map.of("drink", "Tap"))).isFalse();
    }

    @Test
    void aRowTheRuleDoesntAccountForIsToSignOffUntilAPersonHas() {
        List<Map<String, String>> was = List.of(bill("1", "2", "40.00"));
        List<Map<String, String>> now = List.of(bill("1", "2", "35.00"));
        Map<String, Map<String, BigDecimal>> accounted = Map.of("2026-12-12, 1", Map.of("total", new BigDecimal("-3.00")));

        assertThat(TAP_WATER.classify("2026-12-12", KEY, was, now, accounted)).singleElement().satisfies(r -> {
            assertThat(r.kind()).isEqualTo(Differs.Kind.TO_SIGN_OFF);
            assertThat(r.why()).endsWith("leaving -2.00");
        });
        Differs signed = TAP_WATER.signedOff(new Differs.SignOff("2026-12-12", List.of("2026-12-12, 1"), "kitchen",
                "the jug was written up as tonic"));
        assertThat(signed.validatedByHand()).isTrue();
        assertThat(signed.classify("2026-12-12", KEY, was, now, accounted)).singleElement()
                .extracting(Differs.Row::kind).isEqualTo(Differs.Kind.SIGNED_OFF);
        assertThat(Differs.read(signed.json())).isEqualTo(signed);
    }

    @Test
    void aDifferenceWhereTheVersionSaysNothingIsUnexplained() {
        List<Differs.Row> rows = TAP_WATER.classify("2026-12-12", KEY,
                List.of(bill("1", "2", "40.00"), bill("2", "4", "80.00")),
                List.of(bill("1", "3", "40.00"), bill("3", "4", "80.00")), Map.of());

        assertThat(rows).extracting(Differs.Row::key, Differs.Row::kind).containsExactly(
                org.assertj.core.groups.Tuple.tuple("2026-12-12, 1", Differs.Kind.UNEXPLAINED),
                org.assertj.core.groups.Tuple.tuple("2026-12-12, 2", Differs.Kind.UNEXPLAINED),
                org.assertj.core.groups.Tuple.tuple("2026-12-12, 3", Differs.Kind.UNEXPLAINED));
        assertThat(rows.get(0).why()).isEqualTo("covers changed, where the version doesn't say it differs");
    }

    @Test
    void wordsAreAlwaysGivenARuleOnlyWhenOneCanBeWritten() {
        Differs words = Differs.read(ExpectationTest.json("""
                { "description": "The specials are priced by hand tonight.", "columns": ["total"] }"""));
        assertThat(words.classify("2026-12-12", KEY, List.of(bill("1", "2", "40.00")),
                List.of(bill("1", "2", "38.00")), Map.of())).singleElement()
                .extracting(Differs.Row::kind).isEqualTo(Differs.Kind.TO_SIGN_OFF);
        assertThatThrownBy(() -> Differs.read(ExpectationTest.json("{ \"columns\": [\"total\"] }")))
                .hasMessageContaining("in words");
        assertThatThrownBy(() -> Differs.read(ExpectationTest.json(
                "{ \"description\": \"x\", \"columns\": [], \"rule\": \"tap\" }"))).hasMessageContaining("<field> = <value>");
    }
}

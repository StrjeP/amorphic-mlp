package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Neutral examples: the old cook stays on call while the new one proves themself, three clean dinners in a row on
 * ordinary days, and one clean Sunday roast.
 */
class FallbackTest {

    static final Fallback ON_CALL = Fallback.read(ExpectationTest.json("""
            { "daily": { "clean": 3, "ceiling": 10 }, "weekly": { "clean": 1, "ceiling": 2 } }"""));

    static List<Fallback.Run> runs(String from, boolean... clean) {
        List<Fallback.Run> out = new ArrayList<>();
        LocalDate day = LocalDate.parse(from);
        for (boolean c : clean) {
            out.add(new Fallback.Run(day, c));
            day = day.plusDays(1);
        }
        return out;
    }

    @Test
    void theCyclesADayBelongsTo() {
        assertThat(Cycles.of(LocalDate.parse("2026-12-09"))).containsExactly("daily");
        assertThat(Cycles.of(LocalDate.parse("2026-12-13"))).containsExactly("daily", "weekly");
        assertThat(Cycles.of(LocalDate.parse("2026-11-30"))).containsExactly("daily", "month-end");
        assertThat(Cycles.of(LocalDate.parse("2026-12-31"))).containsExactly("daily", "month-end", "quarter-end");
    }

    @Test
    void eachCycleIsLetGoByItsOwnCleanRuns() {
        // Friday, Saturday, Sunday: three clean days in a row, and the Sunday is clean.
        List<Fallback.Cycle> cycles = ON_CALL.judge(runs("2026-12-11", true, true, true));

        assertThat(cycles).extracting(Fallback.Cycle::cycle, Fallback.Cycle::letGo).containsExactly(
                org.assertj.core.groups.Tuple.tuple("daily", LocalDate.parse("2026-12-13")),
                org.assertj.core.groups.Tuple.tuple("weekly", LocalDate.parse("2026-12-13")));
        assertThat(ON_CALL.released(runs("2026-12-11", true, true, true))).isTrue();
    }

    @Test
    void aRunThatIsntCleanResetsTheCount() {
        List<Fallback.Cycle> cycles = ON_CALL.judge(runs("2026-12-09", true, true, false, true, true));

        assertThat(cycles.get(0).cleanInARow()).isEqualTo(2);
        assertThat(cycles.get(0).released()).isFalse();
        assertThat(cycles.get(1).released()).isTrue(); // the Sunday, 13 December, was clean
        assertThat(ON_CALL.released(runs("2026-12-09", true, true, false, true, true))).isFalse();
    }

    @Test
    void aCeilingReachedFirstTakesTheUnhappyPath() {
        // Two Sundays, neither clean.
        List<Fallback.Run> sundays = List.of(new Fallback.Run(LocalDate.parse("2026-12-13"), false),
                new Fallback.Run(LocalDate.parse("2026-12-20"), false));

        assertThat(ON_CALL.judge(sundays).get(1).ceilingReached()).isTrue();
    }

    @Test
    void readsAndWritesWithTheExpectation() {
        Expectation e = Expectation.read(ExpectationTest.json("""
                { "deadline": { "chase": "18:45", "give-up": "19:30" },
                  "fallback": { "weekly": { "clean": 1, "ceiling": 2 }, "daily": { "clean": 3, "ceiling": 10 } } }"""));

        assertThat(e.fallback()).isEqualTo(ON_CALL);
        assertThat(Expectation.read(e.json())).isEqualTo(e);
        assertThatThrownBy(() -> Fallback.read(ExpectationTest.json("{ \"fortnightly\": { \"clean\": 1, \"ceiling\": 2 } }")))
                .hasMessageContaining("isn't a cycle");
        assertThatThrownBy(() -> new Fallback.Hold(3, 2)).hasMessageContaining("ceiling");
    }
}

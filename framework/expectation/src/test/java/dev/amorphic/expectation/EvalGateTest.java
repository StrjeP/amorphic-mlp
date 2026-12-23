package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.EvalGate.Held;
import dev.amorphic.expectation.EvalRun.Case;
import dev.amorphic.expectation.EvalRun.Result;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A greeter's next version, put through the same greetings and farewells as the one that serves. */
class EvalGateTest {

    static final EvalGate GATE = new EvalGate(0.05, Set.of("farewells"));

    /** One letter a case: r right, w wrong, u unsteady. */
    static EvalRun run(String version, String greetings, String farewells) {
        List<Case> cases = new ArrayList<>();
        add(cases, "greetings", greetings);
        add(cases, "farewells", farewells);
        return new EvalRun("greeter-" + version, Address.parse("pkg:demo/greeter@" + version), Set.of("voice-1"),
                Address.parse("pkg:evals/manners@1.0"), cases);
    }

    private static void add(List<Case> cases, String slice, String results) {
        for (int i = 0; i < results.length(); i++) {
            cases.add(new Case(slice + "-" + (i + 1), slice, switch (results.charAt(i)) {
                case 'r' -> Result.RIGHT;
                case 'w' -> Result.WRONG;
                default -> Result.UNSTEADY;
            }));
        }
    }

    static EvalGate.Slice greetings(String before, String now) {
        return GATE.judge(run("1.0", before, "r"), run("1.1", now, "r")).slices().get(0);
    }

    @Test
    void onlyChangedCasesCount() {
        EvalGate.Slice s = greetings("rrwwr", "rwrwr");

        assertThat(s.lost()).containsExactly("greetings-2");
        assertThat(s.gained()).containsExactly("greetings-3");
        assertThat(s.cases()).isEqualTo(5);
        assertThat(s.held()).isEqualTo(Held.NOT_HELD);
    }

    @Test
    void fiveLostWithNoneGainedIsEnoughToHoldAndFourIsNot() {
        assertThat(greetings("rrrrr", "wwwwr").held()).isEqualTo(Held.NOT_HELD);

        EvalGate.Slice five = greetings("rrrrr", "wwwww");
        assertThat(five.held()).isEqualTo(Held.SELDOM_BY_CHANCE);
        assertThat(five.oneTimeIn()).isEqualTo(32);
        assertThat(greetings("rrrrrrrr", "wwwwwwww").oneTimeIn()).isEqualTo(256);
    }

    @Test
    void aHoldByChanceWaitsUntilTheSliceIsCompleteAndWarnsMeanwhile() {
        EvalRun before = run("1.0", "rrrrr", "r");
        EvalRun now = run("1.1", "wwwww", "r");

        EvalGate.Slice soFar = GATE.judge(before, now, Map.of("greetings", 6)).slices().get(0);
        assertThat(soFar.held()).isEqualTo(Held.NOT_HELD);
        assertThat(soFar.losingSoFar()).isTrue();

        EvalGate.Slice complete = GATE.judge(before, now, Map.of("greetings", 5)).slices().get(0);
        assertThat(complete.held()).isEqualTo(Held.SELDOM_BY_CHANCE);
        assertThat(complete.losingSoFar()).isFalse();
    }

    @Test
    void whereNoneMayBeLostTheFirstLossHoldsWithoutWaiting() {
        EvalGate.Verdict v = GATE.judge(run("1.0", "r", "r"), run("1.1", "r", "w"), Map.of("farewells", 40));

        assertThat(v.slices().get(1).held()).isEqualTo(Held.NONE_MAY_BE_LOST);
    }

    @Test
    void casesGainedWeighAgainstCasesLost() {
        // 5 lost against 3 gained: chance would do at least that 93 times in 256.
        EvalGate.Slice s = greetings("rrrrrwww", "wwwwwrrr");

        assertThat(s.chance()).isCloseTo(93 / 256.0, within(1e-12));
        assertThat(s.held()).isEqualTo(Held.NOT_HELD);
    }

    @Test
    void aGoodAverageHidesNothing() {
        EvalGate.Verdict v = GATE.judge(run("1.0", "wwwwwwwwww", "rr"), run("1.1", "rrrrrrrrrr", "rw"));

        assertThat(v.held()).isTrue();
        assertThat(v.slices()).extracting(EvalGate.Slice::held).containsExactly(Held.NOT_HELD, Held.NONE_MAY_BE_LOST);
        assertThat(v.slices().get(1).lost()).containsExactly("farewells-2");
    }

    @Test
    void anUnsteadyCaseInEitherRunIsSetAsideAndNamed() {
        EvalGate.Verdict v = GATE.judge(run("1.0", "urr", "r"), run("1.1", "wur", "u"));

        assertThat(v.held()).isFalse();
        assertThat(v.slices().get(0).unsteady()).containsExactly("greetings-1", "greetings-2");
        assertThat(v.slices().get(1).unsteady()).containsExactly("farewells-1");
    }

    @Test
    void theChanceStaysRightOverManyCases() {
        assertThat(EvalGate.chanceOf(0, 0)).isEqualTo(1);
        assertThat(EvalGate.chanceOf(1, 300)).isCloseTo(1, within(1e-9));
        // Exactly half of an odd number of tosses, or more, is an even chance.
        assertThat(EvalGate.chanceOf(151, 301)).isCloseTo(0.5, within(1e-9));
    }

    @Test
    void runsOverDifferentCasesAreNotCompared() {
        assertThatThrownBy(() -> GATE.judge(run("1.0", "rr", "r"), run("1.1", "r", "r")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("same cases");
    }

    @Test
    void aGateNamingASliceNobodyHasIsAMistakeNotAPass() {
        EvalGate gate = new EvalGate(0.05, Set.of("farewell"));

        assertThatThrownBy(() -> gate.judge(run("1.0", "r", "r"), run("1.1", "r", "r")))
                .hasMessageContaining("'farewell'");
    }

    @Test
    void anUnfinishedRunIsComparedOverTheCasesBothHave() {
        EvalRun before = run("1.0", "rrr", "r");
        EvalRun now = run("1.1", "rw", "");
        Set<String> both = now.byId().keySet();

        EvalGate.Verdict v = new EvalGate(0.05, Set.of()).judge(before.only(both), now.only(both));

        assertThat(v.slices()).singleElement().satisfies(s -> assertThat(s.lost()).containsExactly("greetings-2"));
    }

    @Test
    void runsAreKeptAndReadBack(@TempDir Path dir) {
        Path file = dir.resolve("records/eval-runs.jsonl");
        EvalRunLog log = new EvalRunLog(file);
        log.append(Instant.parse("2026-12-12T09:00:00Z"), run("1.0", "ru", "w"));
        log.append(Instant.parse("2026-12-12T10:00:00Z"), run("1.0", "rr", "w"));
        log.append(Instant.parse("2026-12-12T11:00:00Z"), run("1.1", "rr", "r"));

        EvalRunLog again = new EvalRunLog(file);

        assertThat(again.entries()).isEqualTo(log.entries()).hasSize(3);
        assertThat(again.latest("greeter-1.0").orElseThrow().run()).isEqualTo(run("1.0", "rr", "w"));
        assertThat(again.latest("greeter-2.0")).isEmpty();
    }

    @Test
    void anExpectationSaysHowManyLiveRequestsATrialTakes() {
        Expectation e = new Expectation(List.of(), null, List.of(), List.of(), null, null, GATE, new Expectation.Live(20));

        assertThat(Expectation.read(e.json())).isEqualTo(e);
        assertThat(e.json().path("live").path("compared").asInt()).isEqualTo(20);
        assertThatThrownBy(() -> new Expectation.Live(0)).hasMessageContaining("one request or more");
    }

    @Test
    void anExpectationMayBeAGateAndNoDeadlineButNotNeither() {
        Expectation e = new Expectation(List.of(), null, List.of(), List.of(), null, null, GATE);

        assertThat(Expectation.read(e.json())).isEqualTo(e);
        assertThatThrownBy(() -> e.judge(Instant.EPOCH, ZoneOffset.UTC, null, Instant.EPOCH))
                .hasMessageContaining("no deadline");
        assertThatThrownBy(() -> new Expectation(List.of(), null, List.of(), List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void itReadsBackAsWritten() {
        assertThat(EvalGate.read(GATE.json())).isEqualTo(GATE);
        assertThatThrownBy(() -> new EvalGate(1, Set.of())).isInstanceOf(IllegalArgumentException.class);
    }
}

package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.envelope.Quality;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Dinner on the table by 19:00, everything cooked: chase at 18:45, order a takeaway at 19:30. */
class ExpectationTest {

    static final Expectation DINNER = Expectation.read(json("""
            { "quality": ["cooked"], "deadline": { "chase": "18:45", "give-up": "19:30" },
              "happy": ["deliver"], "unhappy": ["tell-owners", "fall-back"] }"""));
    static final Instant DAY = Instant.parse("2026-12-10T00:00:00Z");

    static Instant at(String time) {
        return Instant.parse("2026-12-10T" + time + ":00Z");
    }

    static Expectation.Arrival served(String time, boolean cooked) {
        return new Expectation.Arrival(at(time),
                Quality.of(Quality.Fact.of("dinner", "cooked", cooked, Map.of("dishes", 3L)).by("oven", "oven-1")));
    }

    Expectation.Verdict judge(Expectation.Arrival arrival, String now) {
        return DINNER.judge(DAY, ZoneOffset.UTC, arrival, at(now));
    }

    @Test
    void inTimeAndCookedIsTheHappyPath() {
        Expectation.Verdict v = judge(served("18:30", true), "21:00");

        assertThat(v.state()).isEqualTo(Expectation.State.MET);
        assertThat(v.actions()).containsExactly(Action.DELIVER);
    }

    @Test
    void absenceIsAStateToActOn() {
        assertThat(judge(null, "18:00").state()).isEqualTo(Expectation.State.WAITING);

        Expectation.Verdict amber = judge(null, "19:00");
        assertThat(amber.state()).isEqualTo(Expectation.State.CHASING);
        assertThat(amber.actions()).containsExactly(Action.TELL_OWNERS);

        Expectation.Verdict red = judge(null, "19:30");
        assertThat(red.state()).isEqualTo(Expectation.State.BREACHED);
        assertThat(red.actions()).containsExactly(Action.TELL_OWNERS, Action.FALL_BACK);
        assertThat(red.reasons()).containsExactly("nothing by 19:30: given up");
    }

    @Test
    void whatArrivesLaterHasNotArrivedYet() {
        assertThat(judge(served("19:40", true), "19:35").state()).isEqualTo(Expectation.State.BREACHED);
        assertThat(judge(served("19:40", true), "20:00").reasons()).containsExactly("arrived at 19:40, after 19:30");
    }

    @Test
    void whatArrivesOnAnotherDaySaysWhichDay() {
        Expectation.Arrival late = served("07:00", true);
        late = new Expectation.Arrival(late.at().plus(java.time.Duration.ofDays(1)), late.quality());

        assertThat(DINNER.judge(DAY, ZoneOffset.UTC, late, late.at()).reasons()).singleElement().asString()
                .matches("arrived at \\w+ \\d+ \\w+ 07:00, after \\w+ \\d+ \\w+ 19:30");
    }

    @Test
    void afterTheChaseButBeforeGivingUpIsMetAndSaysSo() {
        Expectation.Verdict v = judge(served("19:10", true), "20:00");

        assertThat(v.met()).isTrue();
        assertThat(v.reasons()).contains("after the chase at 18:45");
    }

    @Test
    void theQualityPassMustHold() {
        Expectation.Verdict raw = judge(served("18:30", false), "20:00");
        assertThat(raw.breached()).isTrue();
        assertThat(raw.reasons()).containsExactly("cooked failed on dinner, found by oven");

        Expectation.Verdict unsaid = judge(new Expectation.Arrival(at("18:30"), Quality.NONE), "20:00");
        assertThat(unsaid.reasons()).containsExactly("nothing says it is cooked");
    }

    @Test
    void theGiveUpTimeMayFallTheNextDay() {
        Expectation late = Expectation.read(json("""
                { "deadline": { "chase": "23:30", "give-up": "00:30" }, "unhappy": ["hand-to-person"] }"""));

        assertThat(late.judge(DAY, ZoneOffset.UTC, null, Instant.parse("2026-12-11T00:10:00Z")).state())
                .isEqualTo(Expectation.State.CHASING);
        assertThat(late.judge(DAY, ZoneOffset.UTC, null, Instant.parse("2026-12-11T00:30:00Z")).state())
                .isEqualTo(Expectation.State.BREACHED);
    }

    @Test
    void readsAndWritesItsAspect() {
        Expectation trial = Expectation.read(json("""
                { "quality": ["cooked", "plated"], "deadline": { "chase": "18:45", "give-up": "19:30" },
                  "happy": ["promote"], "unhappy": ["tell-owners", "hold"], "match": { "runs": 7 } }"""));

        assertThat(trial.match().runs()).isEqualTo(7);
        assertThat(Expectation.read(trial.json())).isEqualTo(trial);
        assertThatThrownBy(() -> Expectation.read(json("""
                { "deadline": { "chase": "18:45", "give-up": "19:30" }, "happy": ["hold"] }""")))
                .hasMessageContaining("belongs on the unhappy path");
        assertThatThrownBy(() -> Expectation.read(json("{ \"quality\": [\"cooked\"] }")))
                .hasMessageContaining("time boundary");
        assertThatThrownBy(() -> Action.of("panic")).hasMessageContaining("isn't an action");
    }

    @Test
    void factsMatchWhenThePassHeldInBoth() {
        Quality a = Quality.of(Quality.Fact.of("dinner", "cooked", true, Map.of()));
        Quality b = new Quality(List.of(Quality.Fact.of("pan", "cooked", true, Map.of()),
                Quality.Fact.of("plate", "warm", true, Map.of())));

        assertThat(DINNER.factsMatch(a, b)).isTrue();
        assertThat(DINNER.factsMatch(a, Quality.NONE)).isFalse();
    }

    static com.fasterxml.jackson.databind.JsonNode json(String text) {
        try {
            return new ObjectMapper().readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The caterer is told how many of each dish, and never who is coming. */
    @Test
    void whatMayLeaveIsPartOfWhatIsExpected() {
        Expectation e = Expectation.read(json("""
                { "quality": ["counted"], "deadline": { "chase": "12:00", "give-up": "13:00" },
                  "may-leave": ["dish", "portions"] }"""));
        Quality.Fact counted = Quality.Fact.of("order", "counted", true, Map.of());

        assertThat(e.failures(Quality.of(counted))).containsExactly("nothing says it holds only what may leave");
        assertThat(e.failures(Quality.of(counted, e.leaving("order", List.of("dish", "portions"))))).isEmpty();
        Quality.Fact named = e.leaving("order", List.of("dish", "portions", "guest"));
        assertThat(named.measured()).containsEntry("not_allowed", 1L);
        assertThat(e.failures(Quality.of(counted, named))).containsExactly("may-leave failed on order");
        assertThat(Expectation.read(e.json())).isEqualTo(e);
        assertThat(DINNER.leaving("order", List.of("dish")).held()).as("it says nothing may").isFalse();
        assertThat(DINNER.json().has("may-leave")).isFalse();
    }

    static final String PILOT_LIGHT = """
            { "deadline": { "chase": "PT1M", "give-up": "PT3M" }, "unhappy": ["try-again", "tell-owners", "fall-back"],
              "again": { "times": 2 } }""";

    @Test
    void tryingAgainComesFirstAndAfterItsLimitTheRestIsDoneAndAPersonHasIt() {
        Expectation light = Expectation.read(json(PILOT_LIGHT));

        assertThat(light.judge(DAY, ZoneOffset.UTC, null, at("00:03")).actions())
                .containsExactly(Action.TRY_AGAIN, Action.TELL_OWNERS);
        assertThat(light.unhappy(1)).containsExactly(Action.TRY_AGAIN, Action.TELL_OWNERS);
        assertThat(light.unhappy(2)).containsExactly(Action.TELL_OWNERS, Action.FALL_BACK, Action.HAND_TO_PERSON);
        assertThat(DINNER.unhappy(5)).isEqualTo(DINNER.unhappy());
        assertThat(Expectation.read(light.json())).isEqualTo(light);
    }

    @Test
    void tryingAgainAlwaysHasALimit() {
        assertThatThrownBy(() -> Expectation.read(json(PILOT_LIGHT.replace("\"again\": { \"times\": 2 }", "\"happy\": []"))))
                .hasMessageContaining("needs a limit");
        assertThatThrownBy(() -> Expectation.read(json(PILOT_LIGHT.replace("\"try-again\", ", ""))))
                .hasMessageContaining("which the unhappy path doesn't have");
        assertThatThrownBy(() -> Expectation.read(json(PILOT_LIGHT.replace("\"times\": 2", "\"times\": 0"))))
                .hasMessageContaining("once or more");
    }
}

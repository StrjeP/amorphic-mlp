package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.amorphic.expectation.Agreement.Bar;
import dev.amorphic.expectation.Agreement.Case;
import dev.amorphic.expectation.Comparison.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Greetings compared: whom they greet must be the same, and the words need only be fit to say. */
class ComparisonTest {

    static final Comparison GREETING = read("""
            { "exact": ["to"], "judged": { "field": "words", "by": "pkg:demo/ear@1.0", "agree": 0.9, "catch": 0.8 } }""");

    static final Map<String, Boolean> EAR = Map.of("hello", true, "hi", true, "goodbye", false, "oi", false);

    static Comparison read(String json) {
        try {
            return Comparison.read(new ObjectMapper().readTree(json));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    static JsonNode greeting(String to, String words) {
        return JsonNodeFactory.instance.objectNode().put("to", to).put("words", words);
    }

    static Result compare(String was, String now) {
        return GREETING.compare(greeting("ada", was), greeting("ada", now),
                g -> Optional.ofNullable(EAR.get(g.path("words").asText())));
    }

    @Test
    void differentWordsAreCloseWhenBothAreFit() {
        assertThat(compare("hello", "hi")).isEqualTo(Result.BOTH_FIT);
        assertThat(compare("hello", "goodbye")).isEqualTo(Result.LOST);
        assertThat(compare("goodbye", "hello")).isEqualTo(Result.GAINED);
        assertThat(compare("goodbye", "oi")).isEqualTo(Result.NEITHER_FIT);
        assertThat(compare("hello", "good day")).isEqualTo(Result.NOT_JUDGED);
    }

    @Test
    void theJudgeIsAskedOnlyWhenItMustBe() {
        Comparison.Result same = GREETING.compare(greeting("ada", "oi"), greeting("ada", "oi"), g -> {
            throw new AssertionError("asked");
        });
        Comparison.Result another = GREETING.compare(greeting("ada", "hello"), greeting("bob", "hi"), g -> {
            throw new AssertionError("asked");
        });

        assertThat(same).isEqualTo(Result.SAME);
        assertThat(another).isEqualTo(Result.DIFFERENT);
        assertThat(GREETING.differing(greeting("ada", "hello"), greeting(null, "hello"))).containsExactly("to");
    }

    @Test
    void aComparisonThatComparesNothingOrNamesNoOneJudgeIsRefused() {
        assertThatThrownBy(() -> read("{}")).hasMessageContaining("at least one field");
        assertThatThrownBy(() -> read("""
                { "judged": { "field": "words", "by": "pkg:demo/ear", "agree": 0.9, "catch": 0.8 } }"""))
                .hasMessageContaining("the judge at one version");
        assertThatThrownBy(() -> read("""
                { "exact": ["words"], "judged": { "field": "words", "by": "pkg:demo/ear@1.0", "agree": 0.9, "catch": 0.8 } }"""))
                .hasMessageContaining("either exact or judged");
        assertThatThrownBy(() -> read("""
                { "judged": { "field": "words", "by": "pkg:demo/ear@1.0" } }""")).hasMessageContaining("two shares");
    }

    static Agreement agreement(int bothFit, int bothUnfit, int missed, int heldWrongly) {
        List<Case> cases = new ArrayList<>();
        add(cases, bothFit, true, true);
        add(cases, bothUnfit, false, false);
        add(cases, missed, false, true);
        add(cases, heldWrongly, true, false);
        return new Agreement(cases);
    }

    private static void add(List<Case> cases, int n, boolean person, boolean judge) {
        for (int i = 0; i < n; i++) {
            cases.add(new Case("g-" + (cases.size() + 1), person, judge));
        }
    }

    static final Bar BAR = new Bar(0.9, 0.8);

    @Test
    void aJudgeMustAgreeOftenAndCatchWhatThePersonWouldNotSay() {
        assertThat(agreement(11, 7, 0, 2).meets(BAR)).isTrue();
        assertThat(agreement(10, 7, 0, 3).meets(BAR)).as("17 of 20 agreed").isFalse();
        Agreement misses = agreement(29, 7, 2, 2);
        assertThat(misses.agreed()).isEqualTo(36);
        assertThat(misses.differ()).hasSize(4);
        assertThat(misses.meets(BAR)).as("36 of 40 agreed, but 7 of 9 caught").isFalse();
    }

    @Test
    void aJudgeThatPassesEverythingIsNeverTrusted() {
        assertThat(agreement(38, 0, 2, 0).agreed()).isEqualTo(38);
        assertThat(agreement(38, 0, 2, 0).meets(BAR)).isFalse();
        assertThat(agreement(40, 0, 0, 0).meets(BAR)).as("nothing to catch, so nothing shown").isFalse();
        assertThat(new Agreement(List.of()).meets(BAR)).isFalse();
    }
}

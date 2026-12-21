package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** Dinner rests on the shopping, and can go on without the flowers; the month's kitchen accounts on every day's shopping. */
class RestsTest {

    static Rests read(String json) throws Exception {
        return Rests.read(new ObjectMapper().readTree(json));
    }

    @Test
    void dinnerRestsOnTheSameDaysShoppingAndGoesOnWithoutFlowers() throws Exception {
        Rests dinner = read("""
                { "needs": "PT2H", "on": [ { "outcome": "pkg:outcome/shopping" },
                  { "outcome": "pkg:outcome/flowers", "goes-on": "with the candles" } ] }""");

        assertThat(dinner.on()).extracting(Rests.On::needed).containsExactly(true, false);
        assertThat(dinner.on().get(0).cyclesFor("2027-03-05")).containsExactly("2027-03-05");
        assertThat(dinner.latest(Instant.parse("2027-03-05T19:30:00Z"), ZoneId.of("Europe/London")))
                .isEqualTo("2027-03-05T17:30:00Z");
    }

    @Test
    void theAccountsRestOnEveryDayOfTheirMonth() throws Exception {
        Rests accounts = read("{ \"needs\": \"P7D\", \"on\": [ { \"outcome\": \"pkg:outcome/shopping\", \"cycles\": \"each-day\" } ] }");

        assertThat(accounts.on().get(0).cyclesFor("2028-02")).hasSize(29).startsWith("2028-02-01").endsWith("2028-02-29");
        assertThatThrownBy(() -> accounts.on().get(0).cyclesFor("friday")).hasMessageContaining("isn't a month");
        // A week of the calendar, though the clocks went forward in it.
        assertThat(accounts.latest(Instant.parse("2027-03-31T17:00:00Z"), ZoneId.of("Europe/London")))
                .isEqualTo("2027-03-24T18:00:00Z");
    }

    @Test
    void anUnknownWordOrLessThanNoTimeIsRefused() {
        assertThatThrownBy(() -> read("{ \"needs\": \"PT1H\", \"on\": [ { \"outcome\": \"pkg:outcome/shopping\", \"cycles\": \"often\" } ] }"))
                .hasMessageContaining("often");
        assertThatThrownBy(() -> read("{ \"needs\": \"-PT1H\", \"on\": [] }")).hasMessageContaining("less than no time");
    }
}

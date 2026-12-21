package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Expectation.State;
import dev.amorphic.expectation.OpenExpectations.Event;
import dev.amorphic.expectation.OpenExpectations.Opening;
import dev.amorphic.expectation.OpenExpectations.Standing;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A birthday party on Saturday: we lay the table, the baker makes the cake, and a friend brings the music. */
class OpenExpectationsTest {

    static final Address PARTY = Address.parse("pkg:outcome/party@1.0");
    static final Address CAKE = Address.parse("pkg:outcome/cake@1.0");
    static final Address MUSIC = Address.parse("pkg:outcome/music@1.0");
    static final String SATURDAY = "2027-03-06";
    static final String THE_PARTY = OpenExpectations.id(PARTY, SATURDAY);
    static final String THE_CAKE = OpenExpectations.id(CAKE, SATURDAY);
    static final String THE_MUSIC = OpenExpectations.id(MUSIC, SATURDAY);

    @TempDir
    Path dir;

    OpenExpectations open;

    static JsonNode json(String text) {
        try {
            return new ObjectMapper().readTree(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Counted from Wednesday: chased at noon on Friday, and given up at ten on Saturday. */
    static final JsonNode TERMS = json("""
            { "quality": ["iced"], "deadline": { "chase": "P2DT12H", "give-up": "P3DT10H" },
              "happy": ["deliver"], "unhappy": ["hand-to-person"] }""");
    static final JsonNode PLAIN = json("""
            { "deadline": { "chase": "P2DT12H", "give-up": "P3DT10H" }, "unhappy": ["hand-to-person"] }""");

    static Instant at(String when) {
        return Instant.parse("2027-03-" + when + ":00Z");
    }

    static Quality iced(boolean iced) {
        return Quality.of(Quality.Fact.of("cake", "iced", iced, Map.of("tiers", 2L)));
    }

    static Opening opening(Address outcome, String of, String what, JsonNode terms, String serves) {
        return new Opening(OpenExpectations.id(outcome, SATURDAY), outcome.toString(), of, what, at("03T00:00"), "UTC", terms,
                serves);
    }

    @BeforeEach
    void theParty() {
        open = new OpenExpectations(dir.resolve("open.jsonl"));
        open.open(opening(PARTY, null, "the party", PLAIN, null), at("03T09:00"));
        open.open(opening(CAKE, "the baker", "the cake", TERMS, THE_PARTY), at("03T09:00"));
        open.open(opening(MUSIC, "Ash", "the music", PLAIN, THE_PARTY), at("03T09:00"));
    }

    Standing cake(String when) {
        return open.standing(THE_CAKE, at(when)).orElseThrow();
    }

    Standing party(String when) {
        return open.standing(THE_PARTY, at(when)).orElseThrow();
    }

    @Test
    void whatHasNotComeIsNoticedAndSaidOnce() {
        assertThat(cake("04T09:00").state()).isEqualTo(State.WAITING);
        assertThat(open.look(at("04T09:00"))).isEmpty();

        List<Event> friday = open.look(at("05T12:00"));
        assertThat(friday).extracting(Event::expectation).containsExactly(THE_CAKE, THE_MUSIC);
        assertThat(friday).extracting(Event::happened).containsOnly(OpenExpectations.CHASED);
        assertThat(friday.get(0).why()).isEqualTo("nothing by the chase at Friday 5 March 12:00; the owners are told");
        assertThat(open.look(at("05T13:00"))).as("said once").isEmpty();
        assertThat(cake("05T13:00").since()).isEqualTo(at("05T12:00"));

        assertThat(open.look(at("06T10:00"))).extracting(Event::happened).containsOnly(OpenExpectations.GIVEN_UP);
        assertThat(cake("06T10:00").actions()).containsExactly(Action.HAND_TO_PERSON);
    }

    @Test
    void thePartyIsReadyWhenEverythingItRestsOnIs() {
        open.arrived(THE_CAKE, at("05T10:00"), "cake-1", iced(true), null);
        assertThat(party("05T11:00").state()).isEqualTo(State.WAITING);
        assertThat(party("05T11:00").reasons()).as("what it waits for").containsExactly("the music");
        assertThat(party("05T12:30").state()).isEqualTo(State.CHASING);

        open.arrived(THE_MUSIC, at("05T18:00"), "records", Quality.NONE, null);
        assertThat(party("05T18:00").state()).isEqualTo(State.MET);
        assertThat(party("05T18:00").since()).as("when the last of them came").isEqualTo(at("05T18:00"));
        assertThat(party("05T12:30").state()).as("and what was true then still is").isEqualTo(State.CHASING);
        assertThat(open.look(at("06T10:00"))).isEmpty();
    }

    @Test
    void whatFailsOurCheckIsRefusedAndABetterOneMayStillCome() {
        open.arrived(THE_CAKE, at("04T10:00"), "cake-1", iced(false), "it has no icing");

        assertThat(cake("04T11:00").state()).isEqualTo(State.WAITING);
        assertThat(cake("04T11:00").reasons().get(0)).isEqualTo("what came was refused: it has no icing");
        open.arrived(THE_CAKE, at("05T10:00"), "cake-2", iced(true), null);
        assertThat(cake("05T11:00").state()).isEqualTo(State.MET);
        assertThat(open.arrived(THE_CAKE, at("05T11:00"), "cake-2", iced(true), null)).as("it arrives once").isFalse();
    }

    @Test
    void whatComesTooLateDoesNotMeetIt() {
        open.look(at("06T10:00"));
        open.arrived(THE_CAKE, at("06T15:00"), "cake-1", iced(true), null);

        assertThat(cake("06T16:00").state()).isEqualTo(State.BREACHED);
        assertThat(cake("06T16:00").reasons()).containsExactly("arrived at Saturday 6 March 15:00, after Saturday 6 March 10:00");
        assertThat(cake("06T16:00").open()).isFalse();
    }

    @Test
    void itIsAllThereAfterARestartAndNothingIsOpenedOrSaidTwice() throws Exception {
        open.look(at("05T12:00"));
        List<String> lines = Files.readAllLines(dir.resolve("open.jsonl"));

        OpenExpectations again = new OpenExpectations(dir.resolve("open.jsonl"));
        assertThat(again.events()).isEqualTo(open.events());
        assertThat(again.open(opening(CAKE, "the baker", "the cake", PLAIN, THE_PARTY), at("05T13:00")))
                .as("on the terms it was opened with").isFalse();
        assertThat(again.look(at("05T13:00"))).isEmpty();
        assertThat(Files.readAllLines(dir.resolve("open.jsonl"))).isEqualTo(lines);
        assertThat(again.all(at("05T13:00"))).singleElement().satisfies(s -> assertThat(s.parts()).hasSize(2));
        assertThat(again.all(at("03T08:00"))).as("before it was opened").isEmpty();
    }

    @Test
    void everythingExpectedHasATimeBoundaryAndWasExpected() {
        assertThatThrownBy(() -> opening(CAKE, "the baker", "the cake", json("{ \"evals\": { \"chance\": 0.05 } }"), null))
                .hasMessageContaining("for ever");
        assertThatThrownBy(() -> open.arrived("pkg:expectation/clown?id=1", at("04T10:00"), "clown", Quality.NONE, null))
                .hasMessageContaining("nothing is expected");
    }

    @Test
    void aDeadlineOfDaysReadsBackAsItWasWritten() {
        assertThat(Expectation.read(TERMS).json().path("deadline")).isEqualTo(TERMS.path("deadline"));
        assertThatThrownBy(() -> Expectation.read(json("{ \"deadline\": { \"chase\": \"soon\", \"give-up\": \"06:00\" } }")))
                .hasMessageContaining("P1DT6H");
        Asked asked = Asked.read(json("{ \"of\": \"the baker\", \"every\": \"friday\", \"for\": \"pkg:outcome/party@1.0\" }"));
        assertThat(asked).isEqualTo(new Asked("the baker", java.time.DayOfWeek.FRIDAY, PARTY));
    }
}

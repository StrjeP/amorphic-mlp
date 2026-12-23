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
        assertThat(cake("04T11:00").reasons().get(0)).isEqualTo("what came doesn't meet it: it has no icing");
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

    /** The cake again, with what the baker should have said by when, worked back from Saturday. */
    static final JsonNode WITH_WORD = json("""
            { "quality": ["iced"], "deadline": { "chase": "PT9H", "give-up": "PT12H" },
              "milestones": [{ "name": "agreed", "before": "P2D" }, { "name": "baked", "before": "PT12H" }] }""");

    static final String BIG_CAKE = "pkg:expectation/cake?id=big";

    void orderTheBigCake() {
        open.open(new Opening(BIG_CAKE, CAKE.toString(), "the baker", "the big cake", at("06T00:00"), "UTC", WITH_WORD, null),
                at("03T09:00"));
    }

    Standing bigCake(String when) {
        return open.standing(BIG_CAKE, at(when)).orElseThrow();
    }

    @Test
    void datesAreWorkedBackFromTheDayAndSilenceIsNoticedBeforeItIsLate() {
        orderTheBigCake();
        assertThat(bigCake("03T10:00").steps()).extracting(OpenExpectations.Step::by)
                .containsExactly(at("04T00:00"), at("05T12:00"));
        assertThat(bigCake("03T10:00").state()).isEqualTo(State.WAITING);
        assertThat(bigCake("03T10:00").since()).isEqualTo(at("03T09:00"));

        assertThat(open.look(at("04T06:00"))).singleElement().satisfies(e -> {
            assertThat(e.step()).isEqualTo("agreed");
            assertThat(e.why()).isEqualTo("not agreed by Thursday 4 March 00:00; the owners are told");
        });
        assertThat(open.look(at("04T07:00"))).isEmpty();

        open.told(BIG_CAKE, at("04T08:00"), "agreed", "note-1", "two tiers, by Saturday");
        assertThat(bigCake("04T09:00").state()).as("told, so it is on its way again").isEqualTo(State.WAITING);
        assertThat(open.look(at("05T12:00"))).extracting(Event::step).as("each silence is its own").contains("baked");
    }

    @Test
    void beingToldIsNotTheSameAsKnowing() {
        orderTheBigCake();
        open.told(BIG_CAKE, at("05T09:00"), "baked", "note-2", "two tiers, iced");

        Standing told = bigCake("05T13:00");
        assertThat(told.state()).as("their word doesn't meet it, though it covers what came before").isEqualTo(State.WAITING);
        assertThat(told.steps().get(1).says()).isEqualTo("two tiers, iced");
        assertThat(bigCake("06T12:00").state()).isEqualTo(State.BREACHED);

        open.arrived(BIG_CAKE, at("06T08:00"), "cake", iced(true), "one tier, where they said two");
        assertThat(bigCake("06T12:00").state()).isEqualTo(State.MET);
        assertThat(bigCake("06T12:00").found()).isEqualTo("one tier, where they said two");
        assertThat(open.told(BIG_CAKE, at("06T09:00"), "baked", "note-2", "again")).as("a message tells us once").isFalse();
        assertThatThrownBy(() -> open.told(BIG_CAKE, at("06T09:00"), "eaten", "note-3", "all of it"))
                .hasMessageContaining("isn't a milestone");
    }

    /** The baker agrees to one tier for Saturday, and the other on Monday, when two were ordered. */
    void theBakerCanDoHalf() {
        open.open(new Opening(BIG_CAKE, CAKE.toString(), "the baker", "two tiers", at("06T00:00"), "UTC", WITH_WORD, THE_PARTY),
                at("03T09:00"));
        open.told(BIG_CAKE, at("03T17:00"), "agreed", "note-1", "one tier on Saturday, one on Monday",
                "one tier of the two by Saturday");
    }

    @Test
    void whatWeAreToldCanPutItInDangerWhileThereIsStillTime() {
        theBakerCanDoHalf();

        assertThat(bigCake("03T16:00").danger()).isNull();
        assertThat(bigCake("03T18:00").danger()).isEqualTo("one tier of the two by Saturday");
        assertThat(bigCake("03T18:00").state()).isEqualTo(State.IN_DANGER);
        assertThat(party("03T18:00").danger()).as("and trouble travels up").isEqualTo("one tier of the two by Saturday");
        assertThat(open.look(at("03T18:00"))).singleElement()
                .satisfies(e -> assertThat(e.happened()).isEqualTo(OpenExpectations.IN_DANGER));
        assertThat(open.look(at("03T19:00"))).as("said once").isEmpty();

        open.told(BIG_CAKE, at("03T20:00"), "agreed", "note-2", "two tiers after all");
        assertThat(bigCake("03T21:00").danger()).as("the latest word stands").isNull();
    }

    @Test
    void splitItIsTwoThatServeTheSamePartyAndTheRecordShowsHow() {
        theBakerCanDoHalf();
        Opening half = open.standing(BIG_CAKE, at("03T18:00")).orElseThrow().opening().changed("one tier", at("06T00:00"));
        assertThat(open.revise(half, at("03T18:00"), "the baker can do one", "Sam")).isTrue();
        assertThat(open.revise(half, at("03T18:00"), "the baker can do one", "Sam")).as("once").isFalse();
        String rest = "pkg:expectation/cake?id=rest";
        open.open(new Opening(rest, CAKE.toString(), "another baker", "the other tier", at("06T00:00"), "UTC", WITH_WORD,
                THE_PARTY, BIG_CAKE), at("03T18:00"));

        assertThat(bigCake("03T18:00").danger()).isNull();
        assertThat(bigCake("03T18:00").revised()).containsExactly(new OpenExpectations.Revision(at("03T18:00"), "Sam",
                "the baker can do one", "two tiers", at("06T00:00")));
        assertThat(bigCake("03T17:30").opening().what()).as("what was expected then").isEqualTo("two tiers");
        assertThat(open.standing(rest, at("04T09:00")).orElseThrow().opening().from()).isEqualTo(BIG_CAKE);

        open.arrived(THE_CAKE, at("05T10:00"), "small", iced(true), null);
        open.arrived(THE_MUSIC, at("05T10:00"), "records", Quality.NONE, null);
        open.told(rest, at("05T10:00"), "baked", "note-3", "one tier");
        open.arrived(BIG_CAKE, at("06T08:00"), "tier-1", iced(true), null);
        assertThat(party("06T08:30").state()).as("half a cake isn't the cake").isEqualTo(State.WAITING);
        open.arrived(rest, at("06T08:30"), "tier-2", iced(true), null);
        assertThat(party("06T08:30").state()).isEqualTo(State.MET);
        assertThat(new OpenExpectations(dir.resolve("open.jsonl")).all(at("06T08:30"))).isEqualTo(open.all(at("06T08:30")));
    }

    @Test
    void aNewDateMovesItsMilestonesAndWhatIsOverIsNotRevised() {
        orderTheBigCake();
        assertThat(open.look(at("04T06:00"))).hasSize(1);
        Opening later = bigCake("04T06:00").opening().changed("the big cake", at("13T00:00"));
        open.revise(later, at("04T07:00"), "the party has moved", "Sam");

        assertThat(bigCake("04T08:00").state()).isEqualTo(State.WAITING);
        assertThat(bigCake("04T08:00").steps().get(0).by()).isEqualTo(at("11T00:00"));
        assertThat(open.look(at("11T00:00"))).filteredOn(e -> e.expectation().equals(BIG_CAKE)).as("chased again")
                .extracting(Event::step).containsExactly("agreed");
        assertThat(bigCake("13T12:00").state()).isEqualTo(State.BREACHED);
        assertThatThrownBy(() -> open.revise(later.changed("the big cake", at("20T00:00")), at("13T13:00"), "again", "Sam"))
                .hasMessageContaining("is over");
    }

    /** The baker has a day to agree, however late we ask. */
    static final JsonNode TIME_TO_AGREE = json("""
            { "deadline": { "chase": "PT9H", "give-up": "PT12H" },
              "milestones": [{ "name": "agreed", "before": "P2D", "at-least": "P1D" }] }""");

    void orderWithTimeToAgree(String asked) {
        open.open(new Opening(BIG_CAKE, CAKE.toString(), "the baker", "the big cake", at("06T00:00"), "UTC", TIME_TO_AGREE, null),
                at(asked));
    }

    @Test
    void askedLateTheyStillHaveTimeToAnswer() {
        orderWithTimeToAgree("04T15:00");
        assertThat(bigCake("04T16:00").state()).as("the day to agree by was over before we asked").isEqualTo(State.WAITING);
        assertThat(open.look(at("05T14:00"))).extracting(Event::expectation).doesNotContain(BIG_CAKE);

        assertThat(open.look(at("05T15:00"))).filteredOn(e -> e.expectation().equals(BIG_CAKE)).singleElement()
                .satisfies(e -> assertThat(e.step()).isEqualTo("agreed"));
        assertThat(bigCake("05T15:00").reasons()).singleElement().asString().startsWith("not agreed by");
    }

    @Test
    void askedInGoodTimeTheDayDecides() {
        orderWithTimeToAgree("02T09:00");
        assertThat(bigCake("02T10:00").steps()).extracting(OpenExpectations.Step::by).containsExactly(at("04T00:00"));
        assertThat(Expectation.read(TIME_TO_AGREE).json().path("milestones")).isEqualTo(TIME_TO_AGREE.path("milestones"));
        assertThatThrownBy(() -> Expectation.read(json("""
                { "deadline": { "chase": "PT9H", "give-up": "PT12H" },
                  "milestones": [{ "name": "agreed", "before": "P2D", "at-least": "PT0S" }] }""")))
                .hasMessageContaining("some time");
    }

    @Test
    void milestonesReadBackAsWrittenAndComeInOrder() {
        assertThat(Expectation.read(WITH_WORD).json().path("milestones")).isEqualTo(WITH_WORD.path("milestones"));
        assertThatThrownBy(() -> Expectation.read(json("""
                { "deadline": { "chase": "PT9H", "give-up": "PT12H" },
                  "milestones": [{ "name": "baked", "before": "PT12H" }, { "name": "agreed", "before": "P2D" }] }""")))
                .hasMessageContaining("'agreed' is not after 'baked'");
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

    @Test
    void whatIsNoLongerWantedIsCalledOffAndThePartyRestsOnTheOthers() {
        assertThat(open.callOff(THE_CAKE, at("04T09:00"), "nobody is eating cake", "Sam")).isTrue();
        assertThat(open.callOff(THE_CAKE, at("04T10:00"), "again", "Sam")).as("once is enough").isFalse();
        Standing off = cake("06T12:00");
        assertThat(off.state()).isEqualTo(State.CALLED_OFF);
        assertThat(off.open()).isFalse();
        assertThat(off.since()).isEqualTo(at("04T09:00"));
        assertThat(off.reasons()).containsExactly("nobody is eating cake");
        assertThat(cake("03T12:00").state()).as("it was wanted then").isEqualTo(State.WAITING);

        open.arrived(THE_MUSIC, at("05T09:00"), "speakers", Quality.NONE, null);
        assertThat(open.standing(THE_PARTY, at("05T10:00")).orElseThrow().state()).as("without the cake").isEqualTo(State.MET);
        assertThat(open.look(at("07T09:00"))).as("nobody is chased for it").isEmpty();
        assertThatThrownBy(() -> open.callOff(THE_MUSIC, at("07T09:00"), "late", "Sam")).hasMessageContaining("is over");
        assertThat(open.events()).filteredOn(e -> e.happened().equals(OpenExpectations.CALLED_OFF)).singleElement()
                .extracting(Event::by).isEqualTo("Sam");
    }

    @Test
    void thePartyIsOffOnceEverythingItRestsOnIs() {
        open.callOff(THE_CAKE, at("04T09:00"), "no party", "Sam");
        open.callOff(THE_MUSIC, at("04T11:00"), "no party", "Sam");
        Standing party = open.standing(THE_PARTY, at("04T12:00")).orElseThrow();
        assertThat(party.state()).isEqualTo(State.CALLED_OFF);
        assertThat(party.since()).isEqualTo(at("04T11:00"));
        assertThat(party.actions()).isEmpty();
    }

    static final JsonNode SAYS_BAKED = json("""
            { "quality": ["iced"], "deadline": { "chase": "PT9H", "give-up": "PT12H" },
              "milestones": [{ "name": "agreed", "before": "P2D" }, { "name": "baked", "before": "PT12H", "done": true }] }""");

    void orderACakeWhoseBakerSaysWhenItIsDone() {
        open.open(new Opening(BIG_CAKE, CAKE.toString(), "the baker", "the big cake", at("06T00:00"), "UTC", SAYS_BAKED, null),
                at("03T09:00"));
    }

    static List<Work.State> seen(Standing s) {
        return s.work().reached().stream().map(Work.Reached::state).toList();
    }

    @Test
    void theWorkIsFollowedApartFromTheExpectation() {
        orderACakeWhoseBakerSaysWhenItIsDone();
        assertThat(bigCake("03T10:00").work().state()).as("asked").isEqualTo(Work.State.STARTED);

        open.told(BIG_CAKE, at("03T17:00"), "agreed", "note-1", "one tier on Saturday", "one tier of the two");
        assertThat(bigCake("03T18:00").work().state()).as("in hand").isEqualTo(Work.State.RUNNING);
        assertThat(bigCake("03T18:00").state()).as("and not all of it in time").isEqualTo(State.IN_DANGER);
        assertThat(bigCake("03T18:00").since()).isEqualTo(at("03T17:00"));

        open.told(BIG_CAKE, at("05T09:00"), "baked", "note-2", "two tiers after all");
        assertThat(bigCake("05T10:00").work().state()).as("done, by their word").isEqualTo(Work.State.COMPLETE);
        assertThat(bigCake("05T10:00").state()).as("which meets nothing").isEqualTo(State.WAITING);

        open.arrived(BIG_CAKE, at("06T08:00"), "cake", iced(true), "two tiers");
        assertThat(bigCake("06T09:00").work().state()).isEqualTo(Work.State.SUCCESS);
        assertThat(bigCake("06T09:00").state()).isEqualTo(State.MET);
        assertThat(seen(bigCake("06T09:00"))).containsExactly(Work.State.NEW, Work.State.STARTED, Work.State.RUNNING,
                Work.State.COMPLETE, Work.State.SUCCESS);
        assertThat(bigCake("03T18:00").work().state()).as("and what was true then still is").isEqualTo(Work.State.RUNNING);
    }

    @Test
    void doneWithADoubtIsOnlySomeOfItDone() {
        orderACakeWhoseBakerSaysWhenItIsDone();
        open.told(BIG_CAKE, at("05T09:00"), "baked", "note-1", "one tier", "one tier of the two");
        assertThat(bigCake("05T10:00").work().state()).isEqualTo(Work.State.RUNNING);
    }

    @Test
    void workCanFailWhileThereIsTimeToDoItAgain() {
        open.arrived(THE_CAKE, at("04T10:00"), "cake-1", iced(false), "it has no icing");
        assertThat(cake("04T11:00").work().state()).isEqualTo(Work.State.FAILED);
        assertThat(cake("04T11:00").work().reached().get(3).why()).isEqualTo("it has no icing");
        assertThat(cake("04T11:00").state()).as("the expectation can still be met").isEqualTo(State.WAITING);
        assertThat(party("04T11:00").work().state()).as("and the party's work isn't right yet").isEqualTo(Work.State.FAILED);

        open.arrived(THE_CAKE, at("05T10:00"), "cake-2", iced(true), null);
        assertThat(cake("05T11:00").work().state()).isEqualTo(Work.State.SUCCESS);
        assertThat(cake("05T11:00").work().tries()).isEqualTo(2);
    }

    @Test
    void workCanSucceedTooLateToMeetTheExpectation() {
        open.arrived(THE_CAKE, at("06T15:00"), "cake-1", iced(true), null);
        assertThat(cake("06T16:00").work().state()).isEqualTo(Work.State.SUCCESS);
        assertThat(cake("06T16:00").state()).isEqualTo(State.BREACHED);
    }

    @Test
    void onlyWhatWasSeenIsShown() {
        open.arrived(THE_CAKE, at("05T10:00"), "cake", iced(true), null);
        assertThat(seen(cake("05T11:00"))).as("nobody told us they had it in hand").containsExactly(Work.State.NEW,
                Work.State.STARTED, Work.State.COMPLETE, Work.State.SUCCESS);
        assertThat(party("05T11:00").work().state()).as("as far as the one furthest behind").isEqualTo(Work.State.STARTED);
    }

    @Test
    void whatIsOursIsNewUntilSomethingIsAskedForIt() {
        String tea = OpenExpectations.id(Address.parse("pkg:outcome/tea@1.0"), SATURDAY);
        open.open(opening(Address.parse("pkg:outcome/tea@1.0"), null, "tea", PLAIN, null), at("03T09:00"));
        assertThat(open.standing(tea, at("04T09:00")).orElseThrow().work().state()).isEqualTo(Work.State.NEW);
        open.open(opening(Address.parse("pkg:outcome/milk@1.0"), "Ash", "the milk", PLAIN, tea), at("04T10:00"));
        assertThat(open.standing(tea, at("04T11:00")).orElseThrow().work().state()).isEqualTo(Work.State.STARTED);
    }

    @Test
    void workWeCanSeeInsideCanStopHalfWay() {
        Work w = Work.wanted(at("03T09:00")).asked(at("03T09:00")).told(at("03T10:00"), null, false)
                .stopped(at("03T11:00"), "the oven went out");
        assertThat(w.state()).isEqualTo(Work.State.FAILED);
        assertThat(w.reached()).extracting(Work.Reached::state).doesNotContain(Work.State.COMPLETE);
        assertThat(w.told(at("03T12:00"), "baking again", false).tries()).isEqualTo(2);
    }

    @Test
    void onlyTheLastMilestoneCanSayItIsDone() {
        assertThat(Expectation.read(SAYS_BAKED).json().path("milestones")).isEqualTo(SAYS_BAKED.path("milestones"));
        assertThatThrownBy(() -> Expectation.read(json("""
                { "deadline": { "chase": "PT9H", "give-up": "PT12H" },
                  "milestones": [{ "name": "agreed", "before": "P2D", "done": true }, { "name": "baked", "before": "PT12H" }] }""")))
                .hasMessageContaining("nothing is left to hear");
    }

    @Test
    void theCakeBeingLatePutsThePhotographInDangerUntilTheBakerSaysWhen() {
        String photo = "pkg:expectation/photograph?id=" + SATURDAY;
        open = new OpenExpectations(dir.resolve("photograph.jsonl"));
        Instant wednesday = at("03T00:00");
        open.open(new Opening(THE_CAKE, CAKE.toString(), "Baker", "The cake", wednesday, "UTC", TERMS, null), at("01T09:00"));
        open.open(new Opening(photo, "pkg:outcome/photograph@1.0", null, "The photograph", wednesday, "UTC",
                json("{ \"deadline\": { \"chase\": \"P3DT8H\", \"give-up\": \"P3DT9H\" } }"), null), at("01T09:00"));
        Rests rests = new Rests(java.time.Duration.ofHours(1), List.of(new Rests.On(CAKE, Rests.Cycles.SAME, null)));
        java.time.ZoneId utc = java.time.ZoneId.of("UTC");
        open.restingOn((o, now) -> !o.expectation().equals(photo) ? java.util.Optional.empty()
                : rests.heldUp(o.giveUp(), utc, open.delay(THE_CAKE, now).stream().toList())
                        .map(d -> new OpenExpectations.Held("the cake is late", d.expectation())));

        assertThat(open.delay(THE_CAKE, at("05T11:00"))).as("not late yet").isEmpty();
        assertThat(open.look(at("05T11:00"))).isEmpty();
        assertThat(open.delay(THE_CAKE, at("05T12:00")).orElseThrow().until()).as("with no word, until it is given up")
                .isEqualTo(at("06T10:00"));
        assertThat(open.look(at("05T12:00"))).extracting(Event::happened).containsExactly(OpenExpectations.CHASED,
                OpenExpectations.IN_DANGER);
        assertThat(open.look(at("05T12:30"))).as("noticed once").isEmpty();
        Standing s = open.standing(photo, at("05T13:00")).orElseThrow();
        assertThat(s.state()).isEqualTo(State.IN_DANGER);
        assertThat(s.since()).isEqualTo(at("05T12:00"));

        assertThat(open.willCome(THE_CAKE, at("05T14:00"), "note-1", "it will be there by seven", at("06T07:00"))).isTrue();
        assertThat(open.willCome(THE_CAKE, at("05T14:00"), "note-1", "it will be there by seven", at("06T07:00"))).isFalse();
        assertThat(open.standing(THE_CAKE, at("05T15:00")).orElseThrow().state()).as("still late").isEqualTo(State.CHASING);
        assertThat(open.look(at("05T15:00"))).singleElement().satisfies(e -> {
            assertThat(e.happened()).isEqualTo(OpenExpectations.CLEARED);
            assertThat(e.why()).isEqualTo("it will be there by seven");
            assertThat(e.cause()).isEqualTo(THE_CAKE);
        });
        assertThat(open.standing(photo, at("05T15:00")).orElseThrow().state()).isEqualTo(State.WAITING);
        assertThat(open.standing(photo, at("05T13:00")).orElseThrow().state()).as("as it was then").isEqualTo(State.IN_DANGER);

        // Seven comes and goes: their word is worth nothing now, so it is in danger again, and that is noticed again.
        assertThat(open.look(at("06T07:00"))).extracting(Event::happened).containsExactly(OpenExpectations.IN_DANGER);
        open.arrived(THE_CAKE, at("06T07:30"), "a cake", iced(true), null);
        assertThat(open.look(at("06T07:30"))).singleElement().satisfies(e -> assertThat(e.why()).isEqualTo("The cake has come"));
        assertThat(open.delay(THE_CAKE, at("06T07:30"))).isEmpty();
        assertThat(new OpenExpectations(dir.resolve("photograph.jsonl")).events()).isEqualTo(open.events());
    }
}

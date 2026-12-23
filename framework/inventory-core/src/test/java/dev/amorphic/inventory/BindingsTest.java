package dev.amorphic.inventory;

import static dev.amorphic.inventory.Binding.State.CONFIRMED;
import static dev.amorphic.inventory.Binding.State.ENDED;
import static dev.amorphic.inventory.Binding.State.EXPECTED;
import static dev.amorphic.inventory.Binding.State.FAILED;
import static dev.amorphic.inventory.Binding.State.LOST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.Action;
import dev.amorphic.expectation.Expectation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A kitchen's oven is replaced, lost, switched off and moved (spec 07, section 5). */
class BindingsTest {

    static final Address OLD = Address.parse("pkg:kitchen/bake@1.0");
    static final Address NEW = Address.parse("pkg:kitchen/bake@1.1");
    static final Address NEXT = Address.parse("pkg:kitchen/bake@1.2");
    static final String WALL = "http://oven";
    static final String CORNER = "http://corner-oven";

    /** An oven may take three minutes to warm up, and one to come back. */
    static final Bindings.Terms OVEN = new Bindings.Terms(
            expects("PT1M", "PT3M", "tell-owners", "fall-back"), expects("PT15S", "PT1M", "hand-to-person"));

    @TempDir
    Path dir;

    Path file;
    Bindings kitchen;

    static Expectation expects(String chase, String giveUp, String... unhappy) {
        try {
            return Expectation.read(new ObjectMapper().readTree("{\"quality\":[\"healthy\",\"right-version\"],\"deadline\":{\"chase\":\""
                    + chase + "\",\"give-up\":\"" + giveUp + "\"},\"unhappy\":[\"" + String.join("\",\"", unhappy) + "\"]}"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** So many seconds after the kitchen opens. */
    static Instant at(long seconds) {
        return Instant.parse("2026-12-23T09:00:00Z").plusSeconds(seconds);
    }

    @BeforeEach
    void theOldOvenIsWorking() {
        file = dir.resolve("bindings.jsonl");
        kitchen = new Bindings(file, (where, version) -> OVEN);
        kitchen.answered(WALL, OLD, "oven-1", "look", at(0));
    }

    Binding.State state(Address version, String where, long seconds) {
        return kitchen.binding(version, where, at(seconds)).orElseThrow().state();
    }

    Binding binding(Address version, long seconds) {
        return kitchen.binding(version, WALL, at(seconds)).orElseThrow();
    }

    @Test
    void anOvenIsReplacedAsTheSpecsTableSays() {
        assertThat(state(OLD, WALL, 5)).isEqualTo(CONFIRMED);
        assertThat(kitchen.binding(NEW, WALL, at(5))).isEmpty();

        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.answered(WALL, OLD, "oven-1", "look", at(12));
        assertThat(state(OLD, WALL, 15)).isEqualTo(CONFIRMED);
        assertThat(state(NEW, WALL, 15)).isEqualTo(EXPECTED);

        kitchen.silent(WALL, "no answer", "look", at(20));
        assertThat(state(OLD, WALL, 25)).isEqualTo(LOST);
        assertThat(state(NEW, WALL, 25)).isEqualTo(EXPECTED);

        kitchen.answered(WALL, NEW, "oven-2", "look", at(60));
        assertThat(state(OLD, WALL, 65)).isEqualTo(ENDED);
        assertThat(state(NEW, WALL, 65)).isEqualTo(CONFIRMED);
        assertThat(binding(NEW, 65).instance()).isEqualTo("oven-2");
        assertThat(binding(OLD, 65).why()).isEqualTo("pkg:kitchen/bake@1.1 answers there now");
    }

    @Test
    void aDeploymentFailsIfTheOldOvenStillAnswersWhenTimeRunsOut() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.answered(WALL, OLD, "oven-1", "look", at(15));

        assertThat(binding(NEW, 69).actions()).isEmpty();
        assertThat(binding(NEW, 70).state()).isEqualTo(EXPECTED);
        assertThat(binding(NEW, 70).actions()).containsExactly(Action.TELL_OWNERS);
        assertThat(binding(NEW, 189).state()).isEqualTo(EXPECTED);

        Binding failed = binding(NEW, 190);
        assertThat(failed.state()).isEqualTo(FAILED);
        assertThat(failed.since()).isEqualTo(at(190));
        assertThat(failed.why()).isEqualTo("it didn't answer as itself within 3 minutes of being deployed");
        assertThat(failed.actions()).containsExactly(Action.TELL_OWNERS, Action.FALL_BACK);
        assertThat(state(OLD, WALL, 190)).isEqualTo(CONFIRMED);
    }

    @Test
    void anOvenThatComesUpLateIsThereAllTheSame() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        assertThat(state(NEW, WALL, 200)).isEqualTo(FAILED);
        kitchen.answered(WALL, NEW, "oven-2", "look", at(210));
        assertThat(state(NEW, WALL, 210)).isEqualTo(CONFIRMED);
        assertThat(state(OLD, WALL, 210)).isEqualTo(ENDED);
    }

    @Test
    void aLostOvenMayComeBackOrFail() {
        kitchen.silent(WALL, "no answer", "look", at(10));
        assertThat(binding(OLD, 11).state()).isEqualTo(LOST);
        assertThat(binding(OLD, 11).why()).isEqualTo("no answer");
        assertThat(binding(OLD, 25).actions()).containsExactly(Action.TELL_OWNERS);
        assertThat(binding(OLD, 70).state()).isEqualTo(FAILED);
        assertThat(binding(OLD, 70).why()).isEqualTo("it didn't come back within 1 minute: no answer");
        assertThat(binding(OLD, 70).actions()).containsExactly(Action.HAND_TO_PERSON);

        kitchen.answered(WALL, OLD, "oven-1", "reply", at(80));
        assertThat(state(OLD, WALL, 80)).isEqualTo(CONFIRMED);
    }

    @Test
    void anOvenBeingReplacedIsNotAskedToComeBack() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.silent(WALL, "no answer", "look", at(20));
        assertThat(binding(OLD, 180).state()).isEqualTo(LOST);
        assertThat(binding(OLD, 180).actions()).isEmpty();

        // The new one never came, so from then on the old one is missed.
        assertThat(state(NEW, WALL, 190)).isEqualTo(FAILED);
        assertThat(state(OLD, WALL, 190)).isEqualTo(LOST);
        assertThat(state(OLD, WALL, 250)).isEqualTo(FAILED);
    }

    @Test
    void anOvenSwitchedOffOnPurposeIsEndedAndNotLost() {
        kitchen.stopping(WALL, OLD, "the new kitchen is ready", "Sam", at(10));
        assertThat(state(OLD, WALL, 10)).isEqualTo(ENDED);

        // It is still cooling down: that doesn't bring it back.
        kitchen.answered(WALL, OLD, "oven-1", "look", at(12));
        assertThat(state(OLD, WALL, 12)).isEqualTo(ENDED);
        kitchen.silent(WALL, "no answer", "look", at(20));
        assertThat(state(OLD, WALL, 500)).isEqualTo(ENDED);
        assertThat(binding(OLD, 500).why()).isEqualTo("stopped on purpose: the new kitchen is ready");
        assertThat(binding(OLD, 500).actions()).isEmpty();

        // Somebody switched it on again.
        kitchen.answered(WALL, OLD, "oven-1", "look", at(600));
        assertThat(state(OLD, WALL, 600)).isEqualTo(CONFIRMED);
    }

    @Test
    void anOvenMovesToTheCornerWithoutBeingLost() {
        kitchen.started(CORNER, OLD, "Sam", at(10));
        kitchen.answered(CORNER, OLD, "oven-3", "look", at(40));
        kitchen.stopping(WALL, OLD, "moved to the corner", "Sam", at(50));
        kitchen.silent(WALL, "no answer", "look", at(55));
        assertThat(state(OLD, CORNER, 60)).isEqualTo(CONFIRMED);
        assertThat(state(OLD, WALL, 60)).isEqualTo(ENDED);
    }

    @Test
    void anOvenPutBackByHandIsSeenForWhatItIs() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.answered(WALL, NEW, "oven-2", "look", at(20));
        kitchen.answered(WALL, OLD, "oven-1", "look", at(100));
        assertThat(state(NEW, WALL, 100)).isEqualTo(ENDED);
        assertThat(state(OLD, WALL, 100)).isEqualTo(CONFIRMED);
    }

    @Test
    void goingBackFollowsTheSamePath() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.answered(WALL, NEW, "oven-2", "look", at(20));
        kitchen.started(WALL, OLD, "Sam", at(30));
        assertThat(state(OLD, WALL, 30)).isEqualTo(EXPECTED);
        assertThat(state(NEW, WALL, 30)).isEqualTo(CONFIRMED);
    }

    @Test
    void aNewerDeploymentTakesThePlaceOfOneStillWaited() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.started(WALL, NEXT, "Sam", at(20));
        assertThat(state(NEW, WALL, 20)).isEqualTo(ENDED);
        assertThat(state(NEXT, WALL, 20)).isEqualTo(EXPECTED);
    }

    @Test
    void theLostOvensTimeRunsFromWhenADeploymentIsCalledOff() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        kitchen.silent(WALL, "no answer", "look", at(20));
        kitchen.stopping(WALL, NEW, "it is the wrong oven", "Sam", at(120));
        assertThat(state(OLD, WALL, 130)).isEqualTo(LOST);
        assertThat(state(OLD, WALL, 180)).isEqualTo(FAILED);
    }

    @Test
    void onlyWhatChangesIsRecorded() throws IOException {
        for (int i = 5; i < 60; i += 5) {
            assertThat(kitchen.answered(WALL, OLD, "oven-1", "look", at(i))).isFalse();
        }
        assertThat(kitchen.silent(CORNER, "no answer", "look", at(60))).isFalse();
        assertThat(kitchen.silent(WALL, "no answer", "look", at(60))).isTrue();
        assertThat(kitchen.silent(WALL, "no answer", "look", at(65))).isFalse();
        assertThat(Files.readAllLines(file)).hasSize(2);
        assertThat(kitchen.all(at(65))).hasSize(1);
    }

    @Test
    void whatWasSeenEarlierDoesntUndoWhatWasSeenSince() {
        kitchen.silent(WALL, "no answer", "look", at(20));
        assertThat(kitchen.answered(WALL, OLD, "oven-1", "reply", at(19))).isFalse();
        assertThat(state(OLD, WALL, 21)).isEqualTo(LOST);
    }

    @Test
    void theRecordIsReadBackAndItsTermsStay() {
        kitchen.started(WALL, NEW, "Sam", at(10));
        BiFunction<String, Address, Bindings.Terms> hasty = (where, v) -> new Bindings.Terms(expects("PT1S", "PT2S", "hold"),
                expects("PT1S", "PT2S", "hold"));
        Bindings again = new Bindings(file, hasty);
        assertThat(again.all(at(100))).isEqualTo(kitchen.all(at(100)));
        assertThat(again.binding(NEW, WALL, at(100)).orElseThrow().state()).isEqualTo(EXPECTED);

        // What a moment looked like can still be asked.
        again.answered(WALL, NEW, "oven-2", "look", at(110));
        assertThat(again.binding(NEW, WALL, at(100)).orElseThrow().state()).isEqualTo(EXPECTED);
        assertThat(again.binding(NEW, WALL, at(110)).orElseThrow().usable()).isTrue();
    }

    @Test
    void termsItCantKeepAreRefused() {
        assertThatThrownBy(() -> new Bindings.Terms(expects("12:00", "15:00", "hold"), OVEN.comingBack()))
                .hasMessageContaining("a length of time");
        var tastyJson = OVEN.starting().json();
        tastyJson.putArray("quality").add("tasty");
        Expectation tasty = Expectation.read(tastyJson);
        assertThatThrownBy(() -> new Bindings.Terms(tasty, OVEN.comingBack())).hasMessageContaining("tasty");
        assertThatThrownBy(() -> kitchen.started(WALL, Address.parse("pkg:kitchen/bake"), "Sam", at(1)))
                .hasMessageContaining("exactly one version");
    }

    @Test
    void anotherInventoryGoesOnFromTheSameRecordAndBackAgain() {
        Bindings moved = new Bindings(file, (where, version) -> OVEN);
        kitchen.answered(CORNER, NEW, "oven-3", "look", at(10));
        assertThat(moved.binding(NEW, CORNER, at(11))).isPresent();

        moved.stopping(CORNER, NEW, "we need the corner", "Sam", at(20));
        assertThat(state(NEW, CORNER, 21)).isEqualTo(ENDED);
        assertThat(kitchen.answered(CORNER, NEXT, "oven-4", "look", at(30))).isTrue();
        assertThat(moved.binding(NEXT, CORNER, at(31)).orElseThrow().state()).isEqualTo(CONFIRMED);
    }
}

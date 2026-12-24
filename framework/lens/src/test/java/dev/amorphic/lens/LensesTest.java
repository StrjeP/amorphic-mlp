package dev.amorphic.lens;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals.Answer;
import dev.amorphic.approval.Decisions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Who may look, who has to agree first, and what is kept. */
class LensesTest {

    private static final Address WARD = Address.parse("pkg:lens/ward-patient@1.0");

    @TempDir
    Path dir;

    Path looks;

    @BeforeEach
    void setUp() {
        looks = dir.resolve("looks.jsonl");
    }

    private Lenses with(Decisions decisions, String... texts) {
        return new Lenses(java.util.Arrays.stream(texts).map(Lens::parse).toList(), a -> Optional.of(Ana.ana()),
                decisions, looks, Ana.NOON);
    }

    @Test
    void theSamePersonSeesWhatTheyAreDoingNow() {
        Lenses lenses = Ana.agreed(Ana.ana(), looks);
        assertThat(Ana.said(lenses.look("Tom", Ana.ANA, "keep-in-touch"))).isEqualTo("called Ana, born-in Porto");
        assertThat(Ana.said(lenses.look("Tom", Ana.ANA, "advise-on-money"))).isEqualTo("age 34, savings 8200, owes 0");
        assertThat(Ana.said(lenses.look("Joe", Ana.ANA, "check-awake"))).isEqualTo("call-them Ana");
    }

    @Test
    void aRefusalSoundsTheSameWhateverTheReason() {
        Lenses lenses = Ana.lenses(Ana.ana(), Decisions.inMemory(), looks);
        assertThat(List.of(
                lenses.look("Dr Shah", Ana.ANA, "treat"),
                lenses.look("Dr Shah", Ana.ANA, "write-her-life-story"),
                lenses.look("A stranger", Ana.ANA, "treat"),
                lenses.look("Dr Shah", Address.parse("pkg:person/nobody"), "treat")))
                .containsOnly(new View.Nothing("there is no lens for this"));
        assertThat(lenses.looks()).extracting(Looked::cameTo).containsExactly(
                "no lens is agreed for treating-doctor and this purpose",
                "no lens is agreed for treating-doctor and this purpose",
                "the viewer has no relationship with it", "no such item");
    }

    @Test
    void nothingIsSeenUntilTwoPeopleAgree() {
        Lenses lenses = Ana.lenses(Ana.ana(), Decisions.inMemory(), looks);
        Evidence evidence = Ana.evidenceFor("ward-patient");
        assertThat(lenses.agree(WARD, Ana.ANA, evidence, "Priya", "ward records")).isInstanceOf(Answer.Waiting.class);
        assertThat(lenses.look("Dr Shah", Ana.ANA, "treat")).isInstanceOf(View.Nothing.class);
        assertThat(lenses.agree(WARD, Ana.ANA, evidence, "Priya", "Ana"))
                .isEqualTo(new Answer.Refused("Priya has already agreed, and somebody else has to as well"));
        assertThat(lenses.agree(WARD, Ana.ANA, evidence, "Joe", "ward nurses")).isInstanceOf(Answer.Refused.class);
        assertThat(lenses.agree(WARD, Ana.ANA, evidence, "Ana", "Ana")).isInstanceOf(Answer.Complete.class);
        assertThat(lenses.look("Dr Shah", Ana.ANA, "treat")).isInstanceOf(View.Through.class);
    }

    @Test
    void evidenceThatFailsCantBeAgreedTo() {
        Lenses lenses = Ana.lenses(Ana.ana(), Decisions.inMemory(), looks);
        assertThat(lenses.agree(WARD, Ana.ANA, Ana.evidence(List.of()), "Priya", "ward records"))
                .isInstanceOfSatisfying(Answer.Refused.class, r -> assertThat(r.why()).contains("no example shows"));
    }

    @Test
    void anAgreementCanBeTakenBack() {
        Lenses lenses = Ana.agreed(Ana.ana(), looks);
        lenses.takeBack(WARD, Ana.ANA, "Ana", "Ana", "I have gone home");
        assertThat(lenses.look("Dr Shah", Ana.ANA, "treat")).isInstanceOf(View.Nothing.class);
        assertThat(lenses.look("Joe", Ana.ANA, "check-awake")).isInstanceOf(View.Through.class);
    }

    @Test
    void anEditedLensHasToBeAgreedToAgain() {
        Decisions decisions = Decisions.inMemory();
        Ana.agree(with(decisions, Ana.text("wake-check")), "wake-check");
        assertThat(with(decisions, Ana.text("wake-check")).look("Joe", Ana.ANA, "check-awake"))
                .isInstanceOf(View.Through.class);
        String edited = Ana.text("wake-check").replace("      call-them: { copy: name.known-as }\n",
                "      call-them: { copy: name.known-as }\n      family: { copy: name.family }\n")
                .replaceAll("(?s)leaves-out:.*", "");
        assertThat(with(decisions, edited).look("Joe", Ana.ANA, "check-awake")).isInstanceOf(View.Nothing.class);
    }

    @Test
    void theNewestAgreedVersionIsUsed() {
        Decisions decisions = Decisions.inMemory();
        String newer = Ana.text("wake-check").replace("wake-check@1.0", "wake-check@1.1");
        Lenses lenses = with(decisions, Ana.text("wake-check"), newer);
        Ana.agree(lenses, "wake-check");
        assertThat(lenses.look("Joe", Ana.ANA, "check-awake"))
                .isInstanceOfSatisfying(View.Through.class, t -> assertThat(t.lens()).hasToString("pkg:lens/wake-check@1.0"));
        Address next = Address.parse("pkg:lens/wake-check@1.1");
        lenses.agree(next, Ana.ANA, Ana.evidenceFor("wake-check"), "Priya", "ward records");
        lenses.agree(next, Ana.ANA, Ana.evidenceFor("wake-check"), "Ana", "Ana");
        assertThat(lenses.look("Joe", Ana.ANA, "check-awake"))
                .isInstanceOfSatisfying(View.Through.class, t -> assertThat(t.lens()).isEqualTo(next));
    }

    @Test
    void twoLensesAreNeverPutTogether() {
        String other = Ana.text("wake-check").replace("pkg:lens/wake-check", "pkg:lens/wake-gently");
        Lenses lenses = with(Decisions.inMemory(), Ana.text("wake-check"), other);
        Ana.agree(lenses, "wake-check");
        Address gently = Address.parse("pkg:lens/wake-gently@1.0");
        lenses.agree(gently, Ana.ANA, Ana.evidenceFor("wake-check"), "Priya", "ward records");
        lenses.agree(gently, Ana.ANA, Ana.evidenceFor("wake-check"), "Ana", "Ana");
        assertThat(lenses.look("Joe", Ana.ANA, "check-awake")).isInstanceOf(View.Nothing.class);
        assertThat(lenses.looks().getLast().cameTo()).startsWith("more than one lens fits");
    }

    @Test
    void anOwnerCantSpeakForTheItemToo() {
        Lenses lenses = with(Decisions.inMemory(), Ana.text("wake-check").replace("ward records", "Ana"));
        assertThatThrownBy(() -> lenses.agree(Address.parse("pkg:lens/wake-check@1.0"), Ana.ANA,
                Ana.evidenceFor("wake-check"), "Ana", "Ana")).hasMessageContaining("nobody else would have to agree");
        assertThat(lenses.look("Joe", Ana.ANA, "check-awake")).isInstanceOf(View.Nothing.class);
    }

    @Test
    void notEnoughIsSaid() {
        Lenses lenses = Ana.agreed(Ana.with("allergies", null), looks);
        assertThat(lenses.look("Dr Shah", Ana.ANA, "treat")).isInstanceOfSatisfying(View.Through.class, t -> {
            assertThat(t.enough()).isFalse();
            assertThat(t.missing()).containsExactly("allergies.allergic-to");
        });
        assertThat(lenses.looks().getLast().cameTo()).isEqualTo("seen, but not enough");
    }

    @Test
    void theRecordSaysWhoLookedAndNothingTheySaw() throws IOException {
        Ana.agreed(Ana.ana(), looks).look("Dr Shah", Ana.ANA, "treat");
        assertThat(Files.readString(looks)).contains("Dr Shah", "pkg:person/ana", "treat", "pkg:lens/ward-patient@1.0")
                .doesNotContain("penicillin", "negative", "34");
    }

    @Test
    void aLookThatCantBeRecordedShowsNothing() throws IOException {
        Files.createDirectory(looks);
        assertThat(Ana.agreed(Ana.ana(), looks).look("Dr Shah", Ana.ANA, "treat"))
                .isEqualTo(new View.Nothing("this look couldn't be recorded, so nothing is shown"));
    }

    private static final Item.Group WARD_7 = new Item.Group(Address.parse("pkg:person/*?ward=7"), "ward sister");

    /** Somebody on ward 7, with Ana's details. */
    private static Item onTheWard(String name) {
        return new Item(Address.parse("pkg:person/" + name), Ana.ana().aspects(), WARD_7);
    }

    @Test
    void aLensCanBeAgreedOnceForManyThatComeAndGo() {
        Map<Address, Item> ward = new HashMap<>();
        Item first = onTheWard("bea");
        ward.put(first.address(), first);
        ward.put(Ana.ANA, Ana.ana());
        Lenses lenses = new Lenses(List.of(Ana.lens("wake-check")), a -> Optional.ofNullable(ward.get(a)),
                Decisions.inMemory(), looks, Ana.NOON);
        Address wake = Ana.lens("wake-check").address();
        Evidence evidence = Ana.evidenceFor("wake-check");

        assertThatThrownBy(() -> lenses.agree(wake, first.address(), evidence, "Priya", "ward records"))
                .hasMessage("pkg:person/bea is one of pkg:person/*?ward=7, so a lens is agreed for all of them");
        assertThat(lenses.agreeForAll(wake, WARD_7, evidence, "Priya", "ward records")).isInstanceOf(Answer.Waiting.class);
        assertThat(lenses.look("Joe", first.address(), "check-awake")).isInstanceOf(View.Nothing.class);
        assertThat(lenses.agreeForAll(wake, WARD_7, evidence, "Sam", "ward sister")).isInstanceOf(Answer.Complete.class);
        assertThat(lenses.look("Joe", first.address(), "check-awake")).isInstanceOf(View.Through.class);

        // Somebody who came later is covered too, and Ana, who isn't on that ward, isn't.
        Item later = onTheWard("cal");
        ward.put(later.address(), later);
        Map<Address, View> seen = lenses.lookAtEach("Joe", WARD_7, List.of(first.address(), later.address(), Ana.ANA), "check-awake");
        assertThat(seen.get(later.address())).isInstanceOf(View.Through.class);
        assertThat(seen.get(Ana.ANA)).isEqualTo(new View.Nothing("there is no lens for this"));
        assertThat(lenses.looks()).hasSize(3);
        assertThat(lenses.looks().getLast()).satisfies(l -> {
            assertThat(l.item()).isEqualTo("pkg:person/*?ward=7");
            assertThat(l.lens()).isEqualTo("pkg:lens/wake-check@1.0");
            assertThat(l.cameTo()).isEqualTo("1: not one of pkg:person/*?ward=7; 2: seen");
        });

        lenses.takeBackForAll(wake, WARD_7, "Sam", "ward sister", "the ward is closing");
        assertThat(lenses.look("Joe", first.address(), "check-awake")).isInstanceOf(View.Nothing.class);
    }

    @Test
    void manyThatCantBeRecordedAreNotShown() throws IOException {
        Files.createDirectory(looks);
        Lenses lenses = new Lenses(List.of(Ana.lens("wake-check")), a -> Optional.of(onTheWard("bea")), Decisions.inMemory(),
                looks, Ana.NOON);
        lenses.agreeForAll(Ana.lens("wake-check").address(), WARD_7, Ana.evidenceFor("wake-check"), "Priya", "ward records");
        lenses.agreeForAll(Ana.lens("wake-check").address(), WARD_7, Ana.evidenceFor("wake-check"), "Sam", "ward sister");
        Address bea = Address.parse("pkg:person/bea");
        assertThat(lenses.lookAtEach("Joe", WARD_7, List.of(bea), "check-awake").get(bea))
                .isEqualTo(new View.Nothing("this look couldn't be recorded, so nothing is shown"));
    }

    @Test
    void oneThatSomebodyElseSpeaksForCantBeAgreedWithTheRest() {
        assertThatThrownBy(() -> new Item(Ana.ANA, "Ana", Ana.ana().aspects(), WARD_7))
                .hasMessageContaining("so it can't be agreed with the rest");
    }

    @Test
    void aRelationshipThatCantBeReadCountsForNothing() {
        Lenses lenses = Ana.agreed(Ana.with("relationships", "{ who: Dr Shah, is: treating-doctor }"), looks);
        assertThat(lenses.look("Dr Shah", Ana.ANA, "treat")).isInstanceOf(View.Nothing.class);
    }
}

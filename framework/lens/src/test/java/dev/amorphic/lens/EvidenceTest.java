package dev.amorphic.lens;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A lens has to show enough, and no more. */
class EvidenceTest {

    private static final Lens WARD = Ana.lens("ward-patient");
    private static final Evidence GOOD = Ana.evidenceFor("ward-patient");

    private static Evidence pairs(Evidence.Pair... pairs) {
        return new Evidence(Ana.TODAY, GOOD.examples(), List.of(pairs));
    }

    @Test
    void everyLensOverAnaPasses() {
        assertThat(Ana.LENSES).allSatisfy(name -> assertThat(Ana.evidenceFor(name).faults(Ana.lens(name))).isEmpty());
    }

    @Test
    void aLensThatLetsSomethingThroughIsCaught() {
        // Two people born a year apart have different ages, so the ward's lens does tell them apart.
        assertThat(pairs(Ana.pair("birth.date", "1991-03-14"), Ana.pair("birth.place", "Leeds")).faults(WARD))
                .containsExactly("changing birth.date changes what is seen, so the lens lets something through");
    }

    @Test
    void everythingLeftOutHasToBeTried() {
        assertThat(pairs(Ana.pair("birth.date", "1992-03-15")).faults(WARD))
                .containsExactly("no pair shows that birth.place is left out");
    }

    @Test
    void aPairThatDoesntDifferProvesNothing() {
        assertThat(pairs(Ana.pair("birth.date", "1992-03-15"), Ana.pair("birth.place", "Porto")).faults(WARD))
                .containsExactly("a pair is meant to differ in birth.place, and doesn't");
    }

    @Test
    void aPairCantDifferInSomethingThatIsShown() {
        assertThat(pairs(Ana.pair("birth.date", "1992-03-15"), Ana.pair("birth.place", "Leeds"),
                Ana.pair("blood.group", "A")).faults(WARD))
                .containsExactly("a pair differs in blood.group, which the lens doesn't say that it leaves out");
    }

    @Test
    void theExamplesHaveToCoverWhatIsNeeded() {
        Evidence noRhesus = Ana.evidence(List.of(Ana.sees("patient.age", "34", "patient.blood-group", "O",
                "allergies.allergic-to", "[penicillin]")), GOOD.pairs().toArray(Evidence.Pair[]::new));
        assertThat(noRhesus.faults(WARD))
                .containsExactly("no example shows patient.rhesus-factor, which the purpose needs");
    }

    @Test
    void whatIsSeenHasToBeRight() {
        Evidence wrong = new Evidence(Ana.TODAY, List.of(GOOD.examples().getFirst(), Ana.sees("patient.blood-group", "A")),
                GOOD.pairs());
        assertThat(wrong.faults(WARD)).containsExactly("patient.blood-group isn't seen as it should be for pkg:person/ana");
    }

    @Test
    void anExampleCanAskForNotRecorded() {
        Map<String, com.fasterxml.jackson.databind.JsonNode> nothing = new HashMap<>();
        nothing.put("allergies.allergic-to", null);
        assertThat(new Evidence(Ana.TODAY, List.of(GOOD.examples().getFirst(),
                new Evidence.Example(Ana.with("allergies", null), nothing)), GOOD.pairs()).faults(WARD)).isEmpty();
        assertThat(new Evidence(Ana.TODAY, List.of(GOOD.examples().getFirst(),
                new Evidence.Example(Ana.with("allergies", "{ list: [] }"), nothing)), GOOD.pairs()).faults(WARD))
                .containsExactly("allergies.allergic-to isn't recorded for pkg:person/ana, and the lens doesn't say so");
    }

    @Test
    void somethingReadAndNeverMentionedIsCaught() {
        Item donor = Ana.with("blood", "{ group: O, rhesus: negative, donor: true }");
        Evidence evidence = new Evidence(Ana.TODAY,
                List.of(new Evidence.Example(donor, GOOD.examples().getFirst().expected())), GOOD.pairs());
        assertThat(evidence.faults(WARD))
                .containsExactly("the lens reads blood, but doesn't say that it leaves out blood.donor");
    }
}

package dev.amorphic.concierge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Answer.Directions;
import dev.amorphic.concierge.Answer.NoMatch;
import dev.amorphic.concierge.Answer.Reason;
import dev.amorphic.inventory.Binding;
import dev.amorphic.inventory.Whereabouts;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which instance a caller is sent to, when one version runs in several places (spec 07, section 4). */
class NearestTest {

    static final String LASAGNE = "pkg:kitchen/lasagne";
    static final String OLD = LASAGNE + "@1.0";
    static final String NOW = LASAGNE + "@1.1";
    static final String LONDON = "http://london";
    static final String PARIS = "http://paris";
    static final String LYON = "http://lyon";
    static final String IN_LONDON = "pkg:place.region/london";
    static final String IN_PARIS = "pkg:place.region/paris";
    static final String IN_LYON = "pkg:place.region/lyon";
    static final String IN_FRANCE = "pkg:place.country/france";
    static final String MARAIS = "pkg:place.zone/marais?region=paris";
    static final String PIGALLE = "pkg:place.zone/pigalle?region=paris";
    static final String CHAIN = "pkg:place.chain/red";
    static final String PLACES = """
            - entry: pkg:kitchen/lasagne
              about: { kind: capability, description: Makes lasagne. }
            - entry: pkg:definition/place.country@1.0
              place: { description: A country., close: false }
            - entry: pkg:definition/place.chain@1.0
              place: { description: Restaurants with one owner., close: false }
            - entry: pkg:place.country/france
              about: { description: France. }
            - entry: pkg:place.region/london
              about: { description: London. }
            - entry: pkg:place.region/paris
              about: { description: Paris. }
              inside: { places: [pkg:place.country/france] }
            - entry: pkg:place.region/lyon
              about: { description: Lyon. }
              inside: { places: [pkg:place.country/france] }
            - entry: pkg:place.zone/marais?region=paris
              about: { description: One side of the river. }
            - entry: pkg:place.zone/pigalle?region=paris
              about: { description: The other. }
            - entry: pkg:place.chain/red
              about: { description: Everywhere with a red door. }
            - entry: pkg:definition/place.row@1.0
              place: { description: Several kitchens run as one., close: false }
            - entry: pkg:place.row/long
              about: { description: On both sides of the river. }
              inside: { places: ["pkg:place.zone/marais?region=paris", "pkg:place.zone/pigalle?region=paris"] }
            """;

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void open() {
        kitchen = new Kitchen(dir.resolve("asked.jsonl")).says(PLACES);
    }

    /** One recipe, made in London and in Paris. The table names only London. */
    Kitchen both() {
        return kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, LONDON).declares(NOW, PARIS)
                .runs(NOW, LONDON).runs(NOW, PARIS).isIn("oven-at-london", IN_LONDON).isIn("oven-at-paris", IN_PARIS);
    }

    static Directions to(Answer a) {
        assertThat(a).isInstanceOf(Directions.class);
        return (Directions) a;
    }

    static NoMatch no(Answer a) {
        assertThat(a).isInstanceOf(NoMatch.class);
        return (NoMatch) a;
    }

    @Test
    void eachIsSentToTheOneInTheirOwnCity() {
        both();
        Directions london = to(kitchen.askedFrom(IN_LONDON, null, LASAGNE));
        assertThat(london.where()).isEqualTo(LONDON);
        assertThat(london.why()).isEqualTo("it is the one serving now, and it is near, in " + IN_LONDON);
        Directions paris = to(kitchen.askedFrom(IN_PARIS, null, LASAGNE));
        assertThat(paris.where()).isEqualTo(PARIS);
        assertThat(paris.instance()).isEqualTo("oven-at-paris");
        assertThat(paris.why()).isEqualTo("it is the one serving now, and it is near, in " + IN_PARIS);
        assertThat(paris.others()).isEmpty();
        assertThat(paris.warnings()).isEmpty();
    }

    @Test
    void whoeverDoesntMindIsSentWhereTheTableSays() {
        assertThat(to(both().ask(LASAGNE)).where()).isEqualTo(LONDON);
        assertThat(to(kitchen.ask(LASAGNE)).why()).isEqualTo("it is the one serving now");
    }

    @Test
    void ifLondonClosesTheyAreSentToParisUnlessOnlyLondonWillDo() {
        kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, LONDON).declares(NOW, PARIS)
                .stands(NOW, LONDON, Binding.State.LOST, "no answer").runs(NOW, PARIS).isIn("oven-at-paris", IN_PARIS);

        Directions d = to(kitchen.askedFrom(IN_LONDON, null, LASAGNE));
        assertThat(d.where()).isEqualTo(PARIS);
        assertThat(d.why()).isEqualTo("it is the one serving now, though it isn't near");

        NoMatch no = no(kitchen.askedFrom(IN_LONDON, IN_LONDON, LASAGNE));
        assertThat(no.why()).isEqualTo("nothing that can be used now meets " + LASAGNE + ", in " + IN_LONDON);
        assertThat(no.others()).singleElement().satisfies(o -> {
            assertThat(o.reason()).isEqualTo(Reason.SOMEWHERE_ELSE);
            assertThat(o.failed()).containsExactly(IN_LONDON);
            assertThat(o.why()).isEqualTo("is the one serving now, but isn't in " + IN_LONDON);
        });
    }

    @Test
    void theVersionIsChosenFirstSoAnOlderOneNearbyIsNot() {
        both().knows(OLD).runs(OLD, LYON).hasServed(OLD, LYON).isIn("oven-at-lyon", IN_LYON);

        assertThat(to(kitchen.askedFrom(IN_LYON, null, LASAGNE)).version()).hasToString(NOW);
        // A rule comes before that: only the older one is there.
        Directions d = to(kitchen.askedFrom(null, IN_LYON, LASAGNE));
        assertThat(d.version()).hasToString(OLD);
        assertThat(d.why()).isEqualTo("it is the only one running that meets the request");
    }

    @Test
    void onlyInFranceIsMetByOneInParis() {
        assertThat(to(both().askedFrom(null, IN_FRANCE, LASAGNE)).where()).isEqualTo(PARIS);
        // Being near is only a preference, so the rule decides.
        Directions d = to(kitchen.askedFrom(IN_LONDON, IN_FRANCE, LASAGNE));
        assertThat(d.where()).isEqualTo(PARIS);
        assertThat(d.why()).endsWith("though it isn't near");
    }

    @Test
    void theSmallestSharedPlaceIsTheNearest() {
        kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, LONDON).declares(NOW, PARIS).runs(NOW, LONDON).runs(NOW, PARIS)
                .isIn("oven-at-london", PIGALLE).isIn("oven-at-paris", MARAIS);

        Directions d = to(kitchen.askedFrom(MARAIS, null, LASAGNE));
        assertThat(d.where()).isEqualTo(PARIS);
        assertThat(d.why()).endsWith("it is near, in " + MARAIS);
        // Both are as near to somebody who only says that they are in Paris, so the table decides.
        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).where()).isEqualTo(LONDON);
    }

    @Test
    void sharingAnOwnerOrACountryIsntBeingNear() {
        kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, LONDON).declares(NOW, LYON).runs(NOW, LONDON).runs(NOW, LYON)
                .isIn("oven-at-london", IN_LONDON).isIn("oven-at-lyon", IN_LYON, CHAIN);

        assertThat(to(kitchen.askedFrom(CHAIN, null, LASAGNE)).where()).isEqualTo(LONDON);
        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).where()).isEqualTo(LONDON);
        // It is still somewhere that a caller can insist on.
        assertThat(to(kitchen.askedFrom(null, CHAIN, LASAGNE)).where()).isEqualTo(LYON);
    }

    @Test
    void oneThatNobodyKnowsThePlaceOfIsOfferedLastAndNeverMeetsARule() {
        kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, LONDON).declares(NOW, PARIS).runs(NOW, LONDON).runs(NOW, PARIS)
                .isIn("oven-at-paris", IN_PARIS);

        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).where()).isEqualTo(PARIS);
        assertThat(to(kitchen.askedFrom(IN_LONDON, null, LASAGNE)).why())
                .isEqualTo("it is the one serving now, though nobody knows where it is");
        assertThat(no(kitchen.askedFrom(null, IN_LONDON, LASAGNE)).others().getFirst().why())
                .isEqualTo("is the one serving now, but nobody knows whether it is in " + IN_LONDON);
    }

    @Test
    void whereSomethingWasOrMayBeIsntWhereItIs() {
        for (Whereabouts.State state : List.of(Whereabouts.State.NOT_KNOWN, Whereabouts.State.NOT_THERE)) {
            open();
            kitchen.knows(NOW).table("serve", NOW, PARIS).runs(NOW, PARIS).isIn(state, true, "oven-at-paris", IN_PARIS);
            assertThat(no(kitchen.askedFrom(null, IN_PARIS, LASAGNE)).others().getFirst().why()).contains("nobody knows");
        }
        // Two say that they are the same one. Either way, it is in France.
        open();
        kitchen.knows(NOW).table("serve", NOW, PARIS).runs(NOW, PARIS).isIn("oven-at-paris", IN_PARIS).isIn("oven-at-paris", IN_LYON)
                .isIn(Whereabouts.State.THERE, false, "oven-at-paris", IN_LONDON);
        assertThat(no(kitchen.askedFrom(null, IN_PARIS, LASAGNE)).others().getFirst().why()).contains("nobody knows whether");
        assertThat(to(kitchen.askedFrom(null, IN_FRANCE, LASAGNE)).where()).isEqualTo(PARIS);
    }

    /** What runs in a row of kitchens on both sides of the river is on one side of it, and nobody has said which. */
    @Test
    void somethingInAPlaceThatCoversTwoOthersIsntTakenToBeInBoth() {
        kitchen.knows(NOW).table("serve", NOW, PARIS).runs(NOW, PARIS).isIn("oven-at-paris", "pkg:place.row/long");

        assertThat(no(kitchen.askedFrom(null, MARAIS, LASAGNE)).others().getFirst().why())
                .isEqualTo("is the one serving now, but nobody knows whether it is in " + MARAIS);
        assertThat(to(kitchen.askedFrom(null, IN_PARIS, LASAGNE)).where()).isEqualTo(PARIS);
        assertThat(to(kitchen.askedFrom(MARAIS, null, LASAGNE)).why()).endsWith("it is near, in " + IN_PARIS);
    }

    @Test
    void aCallerCanBeAnInstanceAndAPartIsWhereItsHostIs() {
        both().isIn("waiter", IN_PARIS);
        assertThat(to(kitchen.askedFrom("pkg:instance/waiter", null, LASAGNE)).where()).isEqualTo(PARIS);
        assertThat(to(kitchen.askedFrom("pkg:instance/tray?host=waiter", null, LASAGNE)).where()).isEqualTo(PARIS);

        Directions lost = to(kitchen.askedFrom("pkg:instance/stranger", null, LASAGNE));
        assertThat(lost.where()).isEqualTo(LONDON);
        assertThat(lost.why()).isEqualTo("it is the one serving now");
        assertThat(lost.warnings()).containsExactly(
                "nobody can say which is the nearest: nobody knows where pkg:instance/stranger is");
    }

    @Test
    void aPlaceNobodyHasHeardOfIsSaidToBeOne() {
        both();
        NoMatch no = no(kitchen.askedFrom(null, "pkg:place.region/pairs", LASAGNE));
        assertThat(no.why()).isEqualTo("nobody has heard of pkg:place.region/pairs");
        assertThat(no.others()).isEmpty();
        assertThat(no(kitchen.askedFrom(null, "pkg:place.zone/marais", LASAGNE)).why()).contains("doesn't say its region");
        assertThat(to(kitchen.askedFrom("pkg:place.region/pairs", null, LASAGNE)).warnings())
                .containsExactly("nobody can say which is the nearest: nobody has heard of pkg:place.region/pairs");

        assertThatThrownBy(() -> kitchen.askedFrom(null, "pkg:instance/waiter", LASAGNE)).hasMessageContaining("isn't a place");
        assertThatThrownBy(() -> kitchen.askedFrom(LASAGNE, null, LASAGNE)).hasMessageContaining("is neither");
    }

    @Test
    void withNoPlatformNobodyKnowsWhereAnythingIs() {
        kitchen.knows(NOW).table("serve", NOW, LONDON).runs(NOW, LONDON);
        assertThat(to(kitchen.askedFrom(IN_LONDON, null, LASAGNE)).why()).endsWith("though nobody knows where it is");
        assertThat(to(kitchen.askedFrom("pkg:instance/waiter", null, LASAGNE)).warnings()).hasSize(1);
        assertThat(no(kitchen.askedFrom(null, IN_LONDON, LASAGNE)).others().getFirst().reason()).isEqualTo(Reason.SOMEWHERE_ELSE);
    }

    @Test
    void anotherInstanceOfTheOneServingNeedsNoApprovalOfItsOwnIfItWasDeclared() {
        // Nobody declared this one, so nobody has said that it is meant to be there.
        kitchen.knows(NOW).table("serve", NOW, LONDON).runs(NOW, PARIS);
        assertThat(no(kitchen.ask(LASAGNE)).others().getFirst().reason()).isEqualTo(Reason.NEVER_SERVED);
        kitchen.declares(NOW, PARIS + "/");
        assertThat(to(kitchen.ask(LASAGNE)).why()).isEqualTo("it is the one serving now");

        // On trial there, or serving only inside the program, which isn't the same thing.
        for (String[] table : new String[][] {{"shadow", PARIS, LONDON}, {"other", null, null}}) {
            open();
            kitchen.knows(NOW).table("serve", NOW, table[2]).declares(NOW, PARIS).runs(NOW, PARIS);
            if (table[1] != null) {
                kitchen.table("shadow", NOW, table[1]);
                assertThat(no(kitchen.ask(LASAGNE)).others().getFirst().reason()).isEqualTo(Reason.NEVER_SERVED);
            } else {
                assertThat(to(kitchen.ask(LASAGNE)).where()).isNull();
            }
        }
        // Somebody else answers where it was declared.
        open();
        kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, PARIS).knows(OLD).runs(OLD, PARIS);
        assertThat(kitchen.ask(LASAGNE)).isInstanceOf(NoMatch.class);
    }

    @Test
    void anotherInstanceCountsOnlyIfItIsTheOneDeclaredAndTheVersionServesElsewhere() {
        // Another instance answers there, or one with a name that can't be read.
        for (String name : List.of("somebody-else", "a/b/c")) {
            open();
            kitchen.knows(NOW).table("serve", NOW, LONDON).declares(NOW, PARIS).runsAs(NOW, PARIS, name).isIn("oven-at-paris", IN_PARIS);
            assertThat(no(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).others().getFirst().reason()).isEqualTo(Reason.NEVER_SERVED);
        }
        // The version is on trial elsewhere, and serves nowhere.
        open();
        kitchen.knows(NOW).table("shadow", NOW, LONDON).declares(NOW, PARIS).runs(NOW, PARIS);
        assertThat(no(kitchen.ask(LASAGNE)).others().getFirst().reason()).isEqualTo(Reason.NEVER_SERVED);
        // It serves only inside the program, which says nothing of how it does as a service.
        open();
        kitchen.knows(NOW).table("serve", NOW, null).declares(NOW, PARIS).runs(NOW, PARIS).isIn("oven-at-paris", IN_PARIS);
        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).where()).isNull();
    }

    @Test
    void oneWithANameThatCantBeReadIsNowhereAnybodyKnows() {
        kitchen.knows(NOW).table("serve", NOW, PARIS).runsAs(NOW, PARIS, "a/b/c").isIn("oven-at-paris", IN_PARIS);
        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).why()).endsWith("though nobody knows where it is");
    }

    @Test
    void ofTwoAsNearAsEachOtherItIsTheOneTheTableNames() {
        kitchen.knows(NOW).table("serve", NOW, PARIS).declares(NOW, LONDON).runs(NOW, LONDON).runs(NOW, PARIS);
        assertThat(to(kitchen.ask(LASAGNE)).where()).isEqualTo(PARIS);
        kitchen.isIn("oven-at-london", IN_PARIS).isIn("oven-at-paris", IN_PARIS);
        assertThat(to(kitchen.askedFrom(IN_PARIS, null, LASAGNE)).where()).isEqualTo(PARIS);
    }

    @Test
    void anotherInstanceOfOneThatHasServedIsOfferedToo() {
        both().knows(OLD).declares(OLD, LYON).declares(OLD, "http://bath").runs(OLD, LYON);
        assertThat(no(kitchen.ask(OLD)).others()).anyMatch(o -> o.reason() == Reason.NEVER_SERVED);
        kitchen.hasServed(OLD, "http://bath");
        Directions d = to(kitchen.ask(OLD));
        assertThat(d.where()).isEqualTo(LYON);
        assertThat(d.why()).isEqualTo("it is the only one running that meets the request");
        assertThat(to(kitchen.ask(LASAGNE)).version()).hasToString(NOW);
    }

    @Test
    void whatCouldStandInFrontHasToBeInTheRightPlaceToo() {
        String envelope = "access: { via: envelope }";
        kitchen.knows(NOW, envelope).table("serve", NOW, LONDON).declares(NOW, PARIS).runs(NOW, LONDON).runs(NOW, PARIS)
                .isIn("oven-at-london", IN_LONDON).isIn("oven-at-paris", IN_PARIS);
        NoMatch no = no(kitchen.concierge().ask(new Request(Address.parse(LASAGNE), null, "rest", null,
                Address.parse(IN_PARIS)), java.time.Duration.ofSeconds(3)));
        assertThat(no.why()).endsWith(", asked over REST, in " + IN_PARIS);
        assertThat(no.couldBe()).singleElement().extracting(Answer.Suggestion::where).isEqualTo(PARIS);
    }

    @Test
    void whereTheyWereAndWhereItHadToBeAreKeptInTheRecord() {
        both().askedFrom(IN_LONDON, IN_FRANCE, LASAGNE);
        kitchen.ask(LASAGNE);
        assertThat(kitchen.concierge().asked()).extracting(Asked::near, Asked::only, Asked::where).containsExactly(
                org.assertj.core.groups.Tuple.tuple(IN_LONDON, IN_FRANCE, PARIS),
                org.assertj.core.groups.Tuple.tuple(null, null, LONDON));
    }
}

package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals.Answer.Complete;
import dev.amorphic.approval.Approvals.Answer.Declined;
import dev.amorphic.approval.Approvals.Answer.Refused;
import dev.amorphic.approval.Approvals.Answer.Waiting;
import dev.amorphic.approval.Decision;
import dev.amorphic.concierge.Accept;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The head waiter wants to ask the larder over REST. Nothing running can be, and there is a recipe for it. */
class MakingTest {

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
    }

    private static String why(Object refused) {
        return ((Refused) refused).why();
    }

    private Reply.Proposed proposed() {
        return (Reply.Proposed) kitchen.asks(Accept.NEW);
    }

    private void bothAgree() {
        proposed();
        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter")).isInstanceOf(Waiting.class);
        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")).isInstanceOf(Complete.class);
    }

    @Test
    void whoeverSaysNothingIsToldWhatIsPossibleAndNothingIsDone() throws IOException {
        for (Accept accept : List.of(Accept.SINGLE, Accept.RUNNING, Accept.KNOWN)) {
            Reply.No no = (Reply.No) kitchen.asks(accept);

            assertThat(no.next()).containsExactly("it could be pkg:kitchen/larder@1.0?lang=java, made into something that is asked"
                    + " over REST by following pkg:recipe/over-rest@1.0", "to have that, ask again and accept new");
        }
        assertThat(kitchen.asks(null)).isInstanceOf(Reply.No.class);
        assertThat(kitchen.tests).isZero();
        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(dir.resolve("wanted.jsonl")).doesNotExist();
        assertThat(kitchen.decisions.all()).isEmpty();
    }

    @Test
    void whoeverAcceptsSomethingNewGetsAProposalThatWasTested() {
        Reply.Proposed p = proposed();

        assertThat(p.proposal().id()).isEqualTo(Kitchen.PROPOSED);
        assertThat(p.proposal().subject()).isEqualTo(Kitchen.LARDER_OVER_REST);
        assertThat(p.proposal().why()).isEqualTo("head-waiter asked for pkg:kitchen/larder, over REST, and nothing running can answer");
        assertThat(p.proposal().evidence()).containsExactly("the same questions, asked both ways: 3 of 3 the same",
                "it would be asked with GET /larder?shelf=...", "it needs 128 MB of memory and 0.35 of a processor", "it may take up to 3 minutes to start");
        assertThat(p.standing().left()).containsExactly("head-waiter", "larder-team");
        assertThat(kitchen.tests).isEqualTo(1);
        assertThat(kitchen.now().recipesOfParts().addresses()).containsExactly(Kitchen.OVER_REST);
    }

    @Test
    void itTakesTwoPeopleAndThenItIsInTheCatalogue() {
        proposed();
        Waiting waiting = (Waiting) kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        assertThat(waiting.left()).containsExactly("larder-team");
        assertThat(kitchen.now().recipesOfParts().addresses()).doesNotContain(Kitchen.LARDER_OVER_REST);

        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")).isInstanceOf(Complete.class);
        assertThat(kitchen.now().recipesOfParts().filled(Kitchen.LARDER_OVER_REST).parts())
                .containsEntry("module", Kitchen.LARDER_1).containsEntry("rest-layer", Kitchen.REST_LAYER);
        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(kitchen.decisions.all()).extracting(Decision::how, Decision::by, Decision::as).containsExactly(
                org.assertj.core.groups.Tuple.tuple("approved", "Ana", "head-waiter"),
                org.assertj.core.groups.Tuple.tuple("approved", "Kim", "larder-team"),
                org.assertj.core.groups.Tuple.tuple("made", "governor", null));
        assertThat(kitchen.decisions.all().getLast().changes()).singleElement().asString().startsWith("pkg:catalogue/kitchen change ");
    }

    @Test
    void onePersonCantAgreeForBoth() {
        proposed();
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");

        for (String ana : List.of("Ana", "ana ", " ANA")) {
            assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, ana, "larder-team")))
                    .isEqualTo(ana + " has already agreed, and somebody else has to as well");
        }
        assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Sam", "head-waiter"))).contains("has already approved");
        assertThat(kitchen.now().recipesOfParts().addresses()).doesNotContain(Kitchen.LARDER_OVER_REST);
    }

    @Test
    void theSystemCantAgreeToWhatItProposedNorTurnItDown() {
        proposed();
        for (String as : new String[] {"head-waiter", "larder-team", null}) {
            assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "governor", as)))
                    .isEqualTo("the system proposed it, so it can't agree to it as well");
            assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Governor ", as))).startsWith("the system proposed it");
            assertThat(why(kitchen.making().decline(Kitchen.PROPOSED, "governor", as, "no"))).startsWith("the system proposed it");
            assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, " ", as))).startsWith("say who you are");
            assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, null, as))).startsWith("say who you are");
        }
        assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Lee", "platform-team"))).contains("isn't one of them");
        assertThat(why(kitchen.making().approve("something-else", "Ana", "head-waiter")))
                .isEqualTo("nothing is proposed as something-else now");
        assertThat(kitchen.decisions.all()).isEmpty();
    }

    @Test
    void whoeverAsksForSomethingNewSaysWhoTheyAre() {
        for (String nobody : new String[] {null, " ", "governor"}) {
            Reply no = kitchen.making().ask(Kitchen.over("rest", nobody, Accept.NEW), Duration.ofSeconds(3));
            assertThat(((Reply.No) no).next()).containsExactly(
                    "whoever asks for something new would own it, so it has to be somebody, by name");
        }
        assertThat(kitchen.tests).isZero();
    }

    /** One team has both reasons to be asked, and so one person can answer for it. */
    @Test
    void theModulesOwnTeamMayAskForItToo() {
        Reply.Proposed p = (Reply.Proposed) kitchen.making().ask(Kitchen.over("rest", "larder-team", Accept.NEW), Duration.ofSeconds(3));

        assertThat(p.standing().left()).containsExactly("larder-team");
        assertThat(Listing.of(p)).contains("would own what is made from it", "Nothing checks who is asking");
        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")).isInstanceOf(Complete.class);
    }

    @Test
    void onceItIsApprovedItIsReadyForWhoeverWillWaitForItToStart() {
        bothAgree();

        for (Accept accept : List.of(Accept.KNOWN, Accept.NEW)) {
            Reply.Ready ready = (Reply.Ready) kitchen.asks(accept);
            assertThat(ready.recipe()).isEqualTo(Kitchen.LARDER_OVER_REST);
            assertThat(ready.owner()).isEqualTo("head-waiter");
            assertThat(ready.needs()).isEqualTo("128 MB of memory and 0.35 of a processor");
            assertThat(ready.starts()).isEqualTo("it may take up to 3 minutes to start");
        }
        for (Accept accept : List.of(Accept.SINGLE, Accept.RUNNING)) {
            assertThat(((Reply.No) kitchen.asks(accept)).next()).containsExactly("it could be pkg:kitchen/larder@1.0?lang=java, as"
                    + " pkg:recipe/larder-over-rest@1.0, which is approved and has to be started",
                    "to have that, ask again and accept known");
        }
        assertThat(kitchen.tests).isEqualTo(1);
    }

    @Test
    void askingAgainGivesTheSameProposalAndTestsNothing() {
        proposed();
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");

        Reply.Proposed again = (Reply.Proposed) kitchen.making().ask(Kitchen.over("rest", "chef", Accept.NEW), Duration.ofSeconds(3));
        assertThat(again.standing().left()).containsExactly("larder-team");
        assertThat(again.proposal().why()).startsWith("head-waiter asked");
        assertThat(kitchen.tests).isEqualTo(1);
        assertThat(kitchen.making().proposals()).hasSize(1);
    }

    @Test
    void whatFailsItsTestIsntProposed() {
        kitchen.layer = larder -> request -> {
            Envelope reply = larder.handle(request);
            return reply.isError() ? reply : Envelope.reply(request, new Aspect(reply.primary().schema(), Envelope.body()));
        };
        Reply.No no = (Reply.No) kitchen.asks(Accept.NEW);

        assertThat(no.next()).singleElement().asString().startsWith("pkg:recipe/over-rest@1.0 with pkg:kitchen/larder@1.0?lang=java"
                + " was tried, and isn't proposed: 1 of 3 the same\n    asked {\"shelf\":\"top\"}");
        assertThat(kitchen.making().proposals()).isEmpty();

        // It is put right, and asked for again.
        kitchen.layer = larder -> larder;
        assertThat(kitchen.asks(Accept.NEW)).isInstanceOf(Reply.Proposed.class);
    }

    @Test
    void oneThatWasTurnedDownIsntProposedAgain() {
        proposed();
        assertThat(why(kitchen.making().decline(Kitchen.PROPOSED, "Kim", "larder-team", " "))).startsWith("say why");
        assertThat(why(kitchen.making().decline(Kitchen.PROPOSED, "Lee", "platform-team", "no")))
                .isEqualTo("larder-over-rest-1.0 concerns head-waiter and larder-team, and platform-team isn't one of them");
        assertThat(kitchen.making().decline(Kitchen.PROPOSED, "Kim", "larder-team", "the stock list isn't for guests"))
                .isInstanceOf(Declined.class);

        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(((Reply.No) kitchen.asks(Accept.NEW)).next())
                .containsExactly("pkg:recipe/larder-over-rest@1.0 was turned down by larder-team: the stock list isn't for guests");
        assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter"))).startsWith("nothing is proposed as");
        assertThat(why(kitchen.making().decline(Kitchen.PROPOSED, "Ana", "head-waiter", "no"))).startsWith("nothing is proposed as");
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", "no"))).startsWith("nothing is proposed as");
        assertThat(kitchen.tests).isEqualTo(1);
    }

    @Test
    void anApprovalCanBeTakenBack() {
        proposed();
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        assertThat(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", "too dear")).isInstanceOf(Waiting.class);

        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")).isInstanceOf(Waiting.class);
        assertThat(kitchen.now().recipesOfParts().addresses()).doesNotContain(Kitchen.LARDER_OVER_REST);
        assertThat(kitchen.making().proposals().getFirst().standing().left()).containsExactly("head-waiter");
        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter")).as("they may think again").isInstanceOf(Complete.class);
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", "too dear")))
                .isEqualTo("everybody agreed to larder-over-rest-1.0, and it is done, so it can't be taken back");
    }

    @Test
    void onlyATeamThatAgreedTakesItBackAndSaysWhy() {
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", "no")))
                .isEqualTo("nothing is proposed as larder-over-rest-1.0 now");
        proposed();
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", "no")))
                .isEqualTo("head-waiter hasn't agreed to larder-over-rest-1.0, so there is nothing to take back");
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Kim", "larder-team", "no"))).startsWith("larder-team hasn't agreed");
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "governor", "head-waiter", "no")))
                .isEqualTo("the system proposed it, so it can't take back an answer to it as well");
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, " ", "head-waiter", "no")))
                .isEqualTo("say who you are, to take back an answer to something");
        assertThat(why(kitchen.making().withdraw(Kitchen.PROPOSED, "Ana", "head-waiter", " "))).startsWith("say why");
        assertThat(kitchen.making().withdraw(Kitchen.PROPOSED, "Bo", "head-waiter", "Ana is away")).as("the team's answer, not Ana's")
                .isInstanceOf(Waiting.class);
        assertThat(kitchen.making().proposals().getFirst().standing().given()).isEmpty();
    }

    static final String ANOTHER_OWNER = """
              - entry: pkg:kitchen/larder@1.0?lang=java
                owner: { name: cellar-team }
            """;

    @Test
    void ifItConcernsSomebodyElseNowEverybodyIsAskedAgain() throws IOException {
        proposed();
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        kitchen.write(ANOTHER_OWNER);

        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team"))).startsWith("nothing is proposed as");

        Reply.Proposed again = (Reply.Proposed) kitchen.making().ask(Kitchen.over("rest", "chef", Accept.NEW), Duration.ofSeconds(3));
        assertThat(again.standing().left()).containsExactly("head-waiter", "cellar-team");
        assertThat(again.standing().earlier()).extracting(g -> g.by()).containsExactly("Ana");
        assertThat(kitchen.tests).isEqualTo(2);
        assertThat(kitchen.making().proposals()).hasSize(1);
    }

    @Test
    void ifItCantBeMadeAnyLongerItIsntProposed() throws IOException {
        proposed();
        kitchen.write("""
                  - entry: pkg:kitchen/rest-layer@1.0?lang=java
                    lifecycle: { withdrawn: It drops plates. }
                """);

        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(((Reply.No) kitchen.asks(Accept.NEW)).next()).containsExactly("it could be pkg:kitchen/larder@1.0?lang=java, behind"
                + " something that is asked over REST and runs it inside, but nobody has written a recipe for that");
    }

    @Test
    void anotherVersionOfTheLarderIsAnotherVersionOfTheRecipe() throws IOException {
        bothAgree();
        Address newer = Address.parse("pkg:kitchen/larder@1.1?lang=java");
        kitchen.write(Kitchen.larder("1.1"));
        kitchen.serves(newer);

        assertThat(proposed().proposal().subject()).isEqualTo(Address.parse("pkg:recipe/larder-over-rest@1.1"));
        assertThat(proposed().proposal().id()).isEqualTo("larder-over-rest-1.1");
    }

    /** The first isn't in the catalogue yet, so its name is only in what was asked for. */
    @Test
    void twoVersionsCanBeProposedAtOnce() throws IOException {
        proposed();
        kitchen.write(Kitchen.larder("1.1"));
        kitchen.serves(Address.parse("pkg:kitchen/larder@1.1?lang=java"));

        assertThat(proposed().proposal().id()).isEqualTo("larder-over-rest-1.1");
        assertThat(kitchen.making().proposals()).extracting(o -> o.proposal().id())
                .containsExactly(Kitchen.PROPOSED, "larder-over-rest-1.1");
        assertThat(kitchen.tests).isEqualTo(2);
    }

    @Test
    void aNameThatWasGivenToSomethingElseIsntUsedForTheLarder() throws IOException {
        kitchen.write("""
                  - entry: pkg:kitchen/jam
                    about: { kind: capability, description: Knows about jam. }
                """ + Kitchen.larder("1.0").replace("kitchen/larder@", "kitchen/jam@") + """
                  - entry: pkg:recipe/larder-over-rest@1.0
                    about: { description: Only the jam. }
                    fills: { recipe: pkg:recipe/over-rest@1.0, with: { module: "pkg:kitchen/jam@1.0?lang=java" } }
                """);

        assertThat(proposed().proposal().subject()).isEqualTo(Address.parse("pkg:recipe/kitchen-larder-over-rest@1.0"));
    }

    @Test
    void aNameThatAnOrdinaryRecipeHasIsntUsedEither() throws IOException {
        kitchen.write(Kitchen.FRONT.substring(Kitchen.FRONT.indexOf("  - entry: pkg:recipe/over-rest@1.0"))
                .replace("pkg:recipe/over-rest@1.0", "pkg:recipe/larder-over-rest@1.0").replace("asked: rest", "asked: envelope"));

        assertThat(proposed().proposal().subject()).isEqualTo(Address.parse("pkg:recipe/kitchen-larder-over-rest@1.0"));
    }

    @Test
    void oneThatWasApprovedAndThenWithdrawnHasToBeApprovedAfresh() throws IOException {
        bothAgree();
        kitchen.write("""
                  - entry: pkg:recipe/larder-over-rest@1.0
                    lifecycle: { withdrawn: It needed more room. }
                """);

        assertThat(kitchen.asks(Accept.KNOWN)).isInstanceOf(Reply.No.class);
        Reply.Proposed again = proposed();
        assertThat(again.proposal().subject()).isEqualTo(Address.parse("pkg:recipe/larder-over-rest@1.1"));
        assertThat(again.standing().left()).containsExactly("head-waiter", "larder-team");
        assertThat(kitchen.tests).isEqualTo(2);
    }

    @Test
    void howLongItTakesToStartIsSaidIfAnybodyHasSaid() throws IOException {
        Kitchen slow = new Kitchen(Files.createDirectory(dir.resolve("slow")), Kitchen.larder("1.0"), """
                  - entry: pkg:template/slow
                    about: { description: Something slow. }
                    starting: { quality: [healthy], deadline: { chase: PT1M, give-up: PT1H1M1S }, unhappy: [tell-owners] }
                    coming-back: { quality: [healthy], deadline: { chase: PT1M, give-up: PT2M }, unhappy: [tell-owners] }
                """, Kitchen.FRONT.replace("container-service", "slow"));
        assertThat(((Reply.Proposed) slow.asks(Accept.NEW)).proposal().evidence())
                .contains("it may take up to 1 hour and 1 minute and 1 second to start");

        Kitchen vague = new Kitchen(Files.createDirectory(dir.resolve("vague")), Kitchen.larder("1.0"),
                Kitchen.FRONT.replace("    template: { name: pkg:template/container-service }\n", ""));
        assertThat(((Reply.Proposed) vague.asks(Accept.NEW)).proposal().evidence())
                .contains("nobody has said how long it may take to start");
    }

    @Test
    void anApprovalIsForEverythingThatWasShown() {
        Wanted w = new Wanted(Wanted.SCHEMA, Kitchen.CLOCK.instant(), "a", "b", "why", null, "rest", "c", "d", java.util.Map.of(),
                null, "with GET", "kim", "64 MB",
                "soon", "e", List.of());

        assertThat(w.sameTerms(new Wanted.Terms("kim", "64 MB", "soon"))).isTrue();
        assertThat(w.sameTerms(new Wanted.Terms("ana", "64 MB", "soon"))).isFalse();
        assertThat(w.sameTerms(new Wanted.Terms("kim", "65 MB", "soon"))).isFalse();
        assertThat(w.sameTerms(new Wanted.Terms("kim", "64 MB", "later"))).isFalse();
    }

    /** Two kitchens may each have a larder, and they aren't two versions of one thing. */
    @Test
    void aLarderOfSomebodyElsesHasAnotherName() throws IOException {
        kitchen.write("""
                  - entry: pkg:cafe/larder
                    about: { kind: capability, description: Another one. }
                """ + Kitchen.larder("1.0").replace("pkg:kitchen/larder@", "pkg:cafe/larder@") + """
                  - entry: pkg:recipe/larder-over-rest@1.0
                    about: { description: The other larder. }
                    fills: { recipe: pkg:recipe/over-rest@1.0, with: { module: "pkg:cafe/larder@1.0?lang=java" } }
                """);

        assertThat(proposed().proposal().subject()).isEqualTo(Address.parse("pkg:recipe/kitchen-larder-over-rest@1.0"));
    }

    @Test
    void ifItCantBeWrittenItIsSaidAndCanBeTriedAgain() throws IOException {
        proposed();
        kitchen.making().approve(Kitchen.PROPOSED, "Ana", "head-waiter");
        kitchen.catalogue.writers(java.util.Set.of());
        assertThat(why(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")))
                .startsWith("everybody has agreed, but pkg:recipe/larder-over-rest@1.0 couldn't be written: pkg:catalogue/kitchen"
                        + " doesn't take changes from governor").endsWith("Agree again once that is put right");
        assertThat(kitchen.making().proposals()).singleElement().matches(o -> o.standing().complete());

        kitchen.catalogue.writers(java.util.Set.of("governor"));
        assertThat(kitchen.making().approve(Kitchen.PROPOSED, "Kim", "larder-team")).isInstanceOf(Complete.class);
        assertThat(kitchen.now().recipesOfParts().addresses()).contains(Kitchen.LARDER_OVER_REST);
    }

    @Test
    void withNoRecipeItSaysWhatSomebodyWouldHaveToWrite() throws IOException {
        Kitchen plain = new Kitchen(Files.createDirectory(dir.resolve("plain")), Kitchen.larder("1.0"));

        assertThat(((Reply.No) plain.asks(Accept.RUNNING)).next()).containsExactly("it could be pkg:kitchen/larder@1.0?lang=java,"
                + " behind something that is asked over REST and runs it inside");
        assertThat(((Reply.No) plain.asks(Accept.NEW)).next()).singleElement().asString()
                .endsWith("but nobody has written a recipe for that");
    }

    @Test
    void ifSomethingRunningSuitsNothingIsProposed() {
        Reply use = kitchen.making().ask(Kitchen.over(null, "head-waiter", Accept.NEW), Duration.ofSeconds(3));

        assertThat(((Reply.Use) use).directions().version()).isEqualTo(Kitchen.LARDER_1);
        assertThat(kitchen.tests).isZero();
    }

    @Test
    void whatTheModuleSaysBesidesItsAnswerIsShownToItsOwner() {
        proposedWith(recipe -> new Tests.Tested(true, "3 of 3 the same", java.util.Set.of("quality")));

        assertThat(kitchen.making().proposals()).singleElement().extracting(o -> Listing.of(o.proposal(), o.standing())).asString()
                .contains("and they aren't told its quality");
    }

    private void proposedWith(Tests tests) {
        assertThat(kitchen.making(tests).ask(Kitchen.over("rest", "head-waiter", Accept.NEW), Duration.ofSeconds(3)))
                .isInstanceOf(Reply.Proposed.class);
    }
}

package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decision;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Answer;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The head waiter's REST layer is shared with the chef's team, handed over, and given up. */
class OwnersTest {

    private static final Duration LOOK = Duration.ofSeconds(5);
    private static final Address IT = Address.parse("pkg:instance/larder-over-rest-1.0-1");
    private static final String SHARE = "share-larder-over-rest-1.0-1-with-chef";
    private static final String HAND_OVER = "hand-over-larder-over-rest-1.0-1-to-chef";
    private static final LocalDate JANUARY = LocalDate.of(2027, 1, 31);
    private static final Address REPLACEMENT = Address.parse("pkg:recipe/larder-over-rest@1.1");

    @TempDir
    Path dir;
    Kitchen kitchen;
    Made made;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
        kitchen.approved();
        made = start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter");
    }

    @AfterEach
    void close() {
        kitchen.close();
    }

    private Made start(Address recipe, String by, String as) throws IOException {
        return ((Running.Started) kitchen.running().start(recipe, by, as, kitchen.stock(), 0)).made();
    }

    private Reply asks(String caller, Accept accept) {
        return kitchen.making().ask(Kitchen.over("rest", caller, accept), LOOK);
    }

    private boolean isSent(String caller) {
        return asks(caller, Accept.RUNNING) instanceof Reply.Use;
    }

    private String no(String caller, Accept accept) {
        Reply.No no = (Reply.No) asks(caller, accept);
        return String.join("; ", no.next());
    }

    private static String why(Owners.Outcome outcome) {
        return ((Owners.Refused) outcome).why();
    }

    private static String why(Approvals.Answer answer) {
        return ((Approvals.Answer.Refused) answer).why();
    }

    private Owners.Outcome shares(String by, String as) {
        return kitchen.owners().share(IT, by, as, "to plan the menus");
    }

    private Owners.Outcome givesUp(LocalDate until) {
        return kitchen.owners().giveUp(IT, "Ana", "head-waiter", "the tablet broke", until);
    }

    private Running.Outcome stops() {
        return kitchen.running().stop(IT, "Ana", "head-waiter", "the tablet broke");
    }

    private Made now() {
        return kitchen.running().all().getFirst();
    }

    private void itIs(LocalDate day) {
        kitchen.clock = Clock.fixed(day.atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    }

    private List<String> proposed() {
        return kitchen.owners().proposals().stream().map(o -> o.proposal().id()).toList();
    }

    @Test
    void anotherTeamIsSentThereOnceItsOwnerAgrees() {
        String start = "pkg:kitchen/larder@1.0?lang=java runs inside pkg:instance/larder-over-rest-1.0-1, which belongs to head-waiter, and ";
        assertThat(isSent("head-waiter")).isTrue();
        for (Accept accept : List.of(Accept.RUNNING, Accept.KNOWN, Accept.NEW)) {
            assertThat(no("chef", accept)).isEqualTo(start + "chef hasn't asked to share it");
        }
        assertThat(no(null, Accept.RUNNING)).isEqualTo(start + "the caller didn't say who they are");

        assertThat(shares("Carl", "chef")).isInstanceOf(Owners.Asked.class);
        assertThat(no("chef", Accept.RUNNING)).isEqualTo(start + "head-waiter hasn't answered chef yet");
        assertThat(kitchen.owners().approve(SHARE, "Ana", "head-waiter")).isInstanceOf(Approvals.Answer.Complete.class);
        assertThat(isSent("chef")).isTrue();
        assertThat(isSent("baker")).isFalse();
        assertThat(proposed()).isEmpty();
        assertThat(kitchen.decisions.all().getLast()).matches(d -> d.how().equals(Decision.MADE) && d.kind().equals(Owners.SHARE)
                && d.by().equals("Ana") && d.subject().equals(IT));
    }

    /** Whoever wasn't sent there isn't in the Concierge's record as having been. */
    @Test
    void theRecordDoesntSayThatSomebodyWasSentThere() throws IOException {
        isSent("chef");
        String last = java.nio.file.Files.readAllLines(dir.resolve("asked.jsonl")).getLast();
        assertThat(last).contains("\"caller\":\"chef\"").doesNotContain("\"where\"");
    }

    @Test
    void whoSharesIsAskedProperly() {
        assertThat(why(shares("Ana", "head-waiter"))).isEqualTo("head-waiter owns it already");
        assertThat(why(shares("governor", "chef"))).isEqualTo("the system doesn't ask to share anything: a person does");
        assertThat(why(shares(" ", "chef"))).startsWith("say who you are");
        assertThat(why(kitchen.owners().share(IT, "Carl", "chef", " "))).startsWith("say what for");
        assertThat(why(kitchen.owners().share(Address.parse("pkg:instance/else"), "Carl", "chef", "x"))).contains("was started here");
        shares("Carl", "chef");
        assertThat(why(shares("Carl", "chef"))).isEqualTo("chef has asked already, and head-waiter hasn't answered yet");
        assertThat(why(kitchen.owners().approve(SHARE, "Carl", "head-waiter"))).isEqualTo("Carl asked, so somebody else has to answer");
        assertThat(why(kitchen.owners().approve(SHARE, "Kim", "larder-team"))).endsWith("is for head-waiter to answer, and not for larder-team");
        assertThat(why(kitchen.owners().approve(SHARE, "governor", "head-waiter"))).startsWith("the system proposed it");
        kitchen.owners().approve(SHARE, "Ana", "head-waiter");
        assertThat(why(shares("Carl", "chef"))).isEqualTo("chef may use it already");
        assertThat(why(kitchen.owners().approve(SHARE, "Ana", "head-waiter"))).startsWith("nothing is proposed as");
    }

    @Test
    void aNoStaysANoUntilItIsSomebodyElses() {
        kitchen.shared(made);
        kitchen.owners().share(IT, "Dee", "baker", "for the bread");
        String baker = "share-larder-over-rest-1.0-1-with-baker";
        assertThat(why(kitchen.owners().decline(baker, "Ana", "head-waiter", " "))).startsWith("say why");
        assertThat(kitchen.owners().decline(baker, "Ana", "head-waiter", "it is slow")).isInstanceOf(Approvals.Answer.Declined.class);
        assertThat(proposed()).isEmpty();
        assertThat(no("baker", Accept.RUNNING)).endsWith("and head-waiter said no to baker: it is slow; to have one of your own, ask again"
                + " and accept new");
        assertThat(why(kitchen.owners().share(IT, "Dee", "baker", "please"))).isEqualTo("head-waiter has said no: it is slow");
        assertThat(isSent("chef")).isTrue();

        givesUp(JANUARY);
        kitchen.owners().approve(HAND_OVER, "Carl", "chef");
        assertThat(no("baker", Accept.RUNNING)).endsWith("which belongs to chef, and baker hasn't asked to share it");
        assertThat(kitchen.owners().share(IT, "Dee", "baker", "please")).isInstanceOf(Owners.Asked.class);
        kitchen.owners().approve(baker, "Carl", "chef");
        assertThat(isSent("baker")).isTrue();
    }

    @Test
    void nobodyStopsWhatOthersRelyOn() {
        kitchen.shared(made);
        assertThat(((Running.Refused) stops()).why()).isEqualTo("chef uses it too. Give it up first, and say until when you will keep it");
        for (LocalDate sooner : new LocalDate[] {null, LocalDate.of(2026, 12, 24)}) {
            assertThat(why(givesUp(sooner))).isEqualTo("chef uses it too, so say until when you will keep it: a day after today");
        }
        assertThat(((Owners.GivenUp) givesUp(JANUARY)).asked()).extracting(o -> o.proposal().id()).containsExactly(HAND_OVER);
        assertThat(why(givesUp(JANUARY.minusDays(1)))).isEqualTo("chef was told that it is kept until 31 January 2027, so it can't be sooner");
        assertThat(givesUp(JANUARY)).isInstanceOf(Owners.GivenUp.class);

        Answer.Directions sent = ((Reply.Use) asks("chef", Accept.RUNNING)).directions();
        assertThat(sent.warnings()).containsExactly("head-waiter has given it up, and keeps it until 31 January 2027");
        itIs(JANUARY.minusDays(1));
        assertThat(((Running.Refused) stops()).why()).isEqualTo("chef uses it too, and it is kept until 31 January 2027");
        itIs(JANUARY);
        assertThat(new Shares(dir, kitchen.clock).inWords(made)).containsExactly("shared with chef",
                "head-waiter has given it up, and kept it until 31 January 2027, so it can be stopped");
        assertThat(stops()).isInstanceOf(Running.Stopped.class);
    }

    @Test
    void onceNobodyElseUsesItItsOwnerCanStopIt() {
        kitchen.shared(made);
        givesUp(JANUARY);
        assertThat(why(kitchen.owners().giveUp(IT, "Dee", "baker", "no", null))).isEqualTo("baker doesn't use it, and it belongs to head-waiter");
        assertThat(why(kitchen.owners().giveUp(IT, "Carl", "chef", "no", JANUARY))).contains("who is the one to say how long it is kept");
        assertThat(why(kitchen.owners().giveUp(IT, "Carl", "chef", " ", null))).startsWith("say why");
        assertThat(kitchen.owners().giveUp(IT, "Carl", "chef", "the menus are done", null)).isInstanceOf(Owners.Left.class);
        assertThat(isSent("chef")).isFalse();
        assertThat(proposed()).isEmpty();
        assertThat(new Shares(dir, kitchen.clock).inWords(made))
                .containsExactly("head-waiter has given it up, and nobody else uses it, so it can be stopped");
        assertThat(stops()).isInstanceOf(Running.Stopped.class);
    }

    /** Nobody else used it when the day was named, so a team that joins later isn't held to it. */
    @Test
    void whoeverJoinsAfterItWasGivenUpIsToldADayOfTheirOwn() {
        assertThat(((Owners.GivenUp) givesUp(JANUARY)).asked()).isEmpty();
        kitchen.shared(made);
        itIs(JANUARY.plusDays(1));
        assertThat(((Running.Refused) stops()).why()).endsWith("Give it up first, and say until when you will keep it");
        assertThat(proposed()).containsExactly(HAND_OVER);
        assertThat(kitchen.owners().proposals().getFirst().proposal().evidence()).contains("nobody has said how long it will be kept");
    }

    @Test
    void whoeverTakesItOverOwnsIt() throws IOException {
        kitchen.shared(made);
        givesUp(JANUARY);
        assertThat(kitchen.owners().proposals().getFirst().proposal().evidence()).containsExactly("it needs 128 MB of memory and 0.35 of a"
                + " processor", "if nobody takes it over, it may be stopped from 31 January 2027");
        assertThat(why(kitchen.owners().approve(HAND_OVER, "Ana", "chef"))).isEqualTo("Ana asked, so somebody else has to answer");
        assertThat(kitchen.owners().approve(HAND_OVER, "Carl", "chef")).isInstanceOf(Approvals.Answer.Complete.class);

        assertThat(now()).matches(m -> m.owner().equals("chef") && m.pid() == made.pid() && kitchen.running().isThere(m));
        assertThat(new Shares(dir, kitchen.clock).inWords(now())).isEmpty();
        assertThat(isSent("chef")).isTrue();
        assertThat(isSent("head-waiter")).isFalse();
        assertThat(((Running.Refused) stops()).why()).contains("belongs to chef");
        kitchen.running().stop(IT, "Carl", "chef", "cleaning");
        assertThat(((Reply.Ready) asks("chef", Accept.KNOWN)).owner()).isEqualTo("chef");
        assertThat(((Running.Refused) kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0)).why())
                .contains("was approved for chef");
        assertThat(start(Kitchen.LARDER_OVER_REST, "Carl", "chef").owner()).isEqualTo("chef");
    }

    /** The one who took it over gives it up in turn, and isn't counted as sharing it afterwards. */
    @Test
    void itCanBeHandedOnAgain() {
        kitchen.shared(made);
        givesUp(JANUARY);
        kitchen.owners().approve(HAND_OVER, "Carl", "chef");
        kitchen.owners().share(IT, "Ana", "head-waiter", "a new tablet");
        kitchen.owners().approve("share-larder-over-rest-1.0-1-with-head-waiter", "Carl", "chef");
        kitchen.owners().giveUp(IT, "Carl", "chef", "the menus are done", JANUARY);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-1-to-head-waiter", "Ana", "head-waiter");
        assertThat(now().owner()).isEqualTo("head-waiter");
        assertThat(new Shares(dir, kitchen.clock).inWords(now())).isEmpty();
        assertThat(isSent("chef")).isFalse();
    }

    @Test
    void whoeverWontTakeItOverGoesOnUsingItUntilThen() {
        kitchen.shared(made);
        kitchen.owners().share(IT, "Dee", "baker", "for the bread");
        kitchen.owners().approve("share-larder-over-rest-1.0-1-with-baker", "Ana", "head-waiter");
        givesUp(JANUARY);
        assertThat(proposed()).hasSize(2);
        kitchen.owners().decline(HAND_OVER, "Carl", "chef", "we can't pay");
        assertThat(proposed()).containsExactly("hand-over-larder-over-rest-1.0-1-to-baker");
        assertThat(isSent("chef")).isTrue();
        givesUp(JANUARY.plusDays(1));
        assertThat(proposed()).as("they are asked again, since the day has changed").hasSize(2);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-1-to-baker", "Dee", "baker");
        assertThat(proposed()).isEmpty();
        assertThat(isSent("chef")).isTrue();
        assertThat(new Shares(dir, kitchen.clock).inWords(now())).containsExactly("shared with chef");
    }

    @Test
    void whatTakesItsPlaceIsSharedAsItWas() throws IOException {
        kitchen.shared(made);
        givesUp(JANUARY);
        kitchen.write(Kitchen.CORRECTED);
        kitchen.agreed(kitchen.running().again(LOOK).values().iterator().next().proposed().proposal().id());
        Made newer = start(REPLACEMENT, "Ana", "head-waiter");
        assertThat(((Reply.Use) asks("chef", Accept.RUNNING)).directions()).matches(d -> d.where().equals(newer.where())
                && d.warnings().size() == 1);
        assertThat(((Running.Refused) kitchen.running().stop(Address.parse(newer.instance()), "Ana", "head-waiter", "x")).why())
                .endsWith("kept until 31 January 2027");
    }

    @Test
    void oneThatStoppedByItselfIsSharedAsItWas() throws Exception {
        kitchen.shared(made);
        ProcessHandle program = ProcessHandle.of(made.pid()).orElseThrow();
        program.destroy();
        program.onExit().get();
        // It doesn't start at first, and whoever shares it isn't forgotten.
        assertThat(kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", java.util.Map.of("stock", "/nowhere"), 0))
                .isInstanceOf(Running.Refused.class);
        start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter");
        assertThat(isSent("chef")).isTrue();
    }

    /** What was proposed to take its place was for the one who had it then. */
    @Test
    void whatWasWantedInItsPlaceGoesWithIt() throws IOException {
        kitchen.shared(made);
        kitchen.write(Kitchen.CORRECTED);
        kitchen.running().again(LOOK);
        String id = kitchen.making().proposals().getFirst().proposal().id();
        kitchen.making().approve(id, "Kim", "larder-team");
        givesUp(JANUARY);
        kitchen.owners().approve(HAND_OVER, "Carl", "chef");
        assertThat(kitchen.making().proposals().getFirst().standing().left()).containsExactly("chef", "larder-team");
        kitchen.making().approve(id, "Carl", "chef");
        kitchen.making().approve(id, "Kim", "larder-team");
        assertThat(start(REPLACEMENT, "Carl", "chef").owner()).isEqualTo("chef");
    }
}

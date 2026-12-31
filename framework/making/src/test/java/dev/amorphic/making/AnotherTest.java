package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.concierge.Accept;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The head waiter won't share their REST layer, so the chef's team has one of its own from the same recipe. */
class AnotherTest {

    private static final Duration LOOK = Duration.ofSeconds(5);
    private static final Address IT = Address.parse("pkg:instance/larder-over-rest-1.0-1");
    private static final Address OURS = Address.parse("pkg:instance/larder-over-rest-1.0-2");
    private static final String ANOTHER = "another-larder-over-rest-1.0-for-chef";
    private static final Address REPLACEMENT = Address.parse("pkg:recipe/larder-over-rest@1.1");
    private static final LocalDate JANUARY = LocalDate.of(2027, 1, 31);

    @TempDir
    Path dir;
    Kitchen kitchen;
    Made theirs;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
        kitchen.approved();
        theirs = start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter");
    }

    @AfterEach
    void close() {
        kitchen.close();
    }

    private Running.Outcome starts(Address recipe, String by, String as) throws IOException {
        return kitchen.running().start(recipe, by, as, kitchen.stock(), 0);
    }

    /** A free port just before or after the head waiter's, so that the chef's is listed on that side of theirs. */
    private int beside(int step) {
        for (int port = URI.create(theirs.where()).getPort() + step;; port += step) {
            try (ServerSocket free = new ServerSocket(port, 1, InetAddress.getLoopbackAddress())) {
                return free.getLocalPort();
            } catch (IOException e) {
                // Somebody has it: try the next.
            }
        }
    }

    private Made start(Address recipe, String by, String as) throws IOException {
        return ((Running.Started) starts(recipe, by, as)).made();
    }

    private Reply asks(String caller, Accept accept) {
        return kitchen.making().ask(Kitchen.over("rest", caller, accept), LOOK);
    }

    private String sentTo(String caller) {
        return ((Reply.Use) asks(caller, Accept.RUNNING)).directions().where();
    }

    private static String last(Reply no) {
        return ((Reply.No) no).next().getLast();
    }

    private static String why(Approvals.Answer answer) {
        return ((Approvals.Answer.Refused) answer).why();
    }

    private void refused() {
        kitchen.owners().share(IT, "Carl", "chef", "to plan the menus");
        kitchen.owners().decline("share-larder-over-rest-1.0-1-with-chef", "Ana", "head-waiter", "it is slow already");
    }

    private void agreed() {
        assertThat(kitchen.making().approve(ANOTHER, "Carl", "chef")).isInstanceOf(Approvals.Answer.Waiting.class);
        assertThat(kitchen.making().approve(ANOTHER, "Kim", "larder-team")).isInstanceOf(Approvals.Answer.Complete.class);
    }

    private Made ours() throws IOException {
        return ours(0);
    }

    private Made ours(int port) throws IOException {
        refused();
        asks("chef", Accept.NEW);
        agreed();
        return ((Running.Started) kitchen.running().start(Kitchen.LARDER_OVER_REST, "Carl", "chef", kitchen.stock(), port)).made();
    }

    @Test
    void aTeamThatWasRefusedHasOneOfItsOwn() throws IOException {
        assertThat(last(asks("chef", Accept.NEW))).as("sharing is asked for first").endsWith("chef hasn't asked to share it");
        refused();
        int tests = kitchen.tests;
        assertThat(((Reply.No) asks("chef", Accept.KNOWN)).next()).hasSize(2).last()
                .isEqualTo("to have one of your own, ask again and accept new");

        Reply.Proposed p = (Reply.Proposed) asks("chef", Accept.NEW);
        assertThat(p.proposal().id()).isEqualTo(ANOTHER);
        assertThat(p.proposal().why()).isEqualTo("chef asked for pkg:kitchen/larder, over REST, and head-waiter won't share"
                + " pkg:instance/larder-over-rest-1.0-1: it is slow already");
        assertThat(p.proposal().evidence()).containsExactly("pkg:recipe/larder-over-rest@1.0 was tested before it was approved: 3 of 3 the"
                + " same", "it would be asked with GET /larder?shelf=...", "it needs 128 MB of memory and 0.35 of a processor",
                "it may take up to 3 minutes to start");
        assertThat(p.standing().left()).containsExactly("chef", "larder-team");
        assertThat(kitchen.tests).as("it was tested before").isEqualTo(tests);
        assertThat(((Running.Refused) starts(Kitchen.LARDER_OVER_REST, "Carl", "chef")).why()).contains("was approved for head-waiter,");

        kitchen.making().approve(ANOTHER, "Carl", "chef");
        assertThat(why(kitchen.making().approve(ANOTHER, "Carl", "larder-team"))).startsWith("Carl has already agreed");
        assertThat(((Reply.Proposed) asks("chef", Accept.NEW)).standing().left()).as("asking again changes nothing").containsExactly("larder-team");
        kitchen.making().approve(ANOTHER, "Kim", "larder-team");
        assertThat(kitchen.making().proposals()).isEmpty();

        Reply.Ready ready = (Reply.Ready) asks("chef", Accept.KNOWN);
        assertThat(Listing.of(ready)).startsWith("yours isn't running, but pkg:recipe/larder-over-rest@1.0 is approved, and chef may start it");
        assertThat(last(asks("chef", Accept.RUNNING))).isEqualTo("chef may start one of its own from pkg:recipe/larder-over-rest@1.0");
        Made ours = start(Kitchen.LARDER_OVER_REST, "Carl", "chef");
        assertThat(ours.instance()).isEqualTo(OURS.toString());
        assertThat(sentTo("chef")).isEqualTo(ours.where());
        assertThat(sentTo("head-waiter")).isEqualTo(theirs.where());
        assertThat(((Running.Refused) starts(Kitchen.LARDER_OVER_REST, "Carl", "chef")).why()).endsWith("One was approved, and not two");
        assertThat(((Running.Refused) starts(Kitchen.LARDER_OVER_REST, "Dee", "baker")).why()).contains("approved for head-waiter and chef,");
    }

    @Test
    void eachIsItsOwnersToStopAndToShare() throws IOException {
        ours();
        assertThat(((Running.Refused) kitchen.running().stop(OURS, "Ana", "head-waiter", "x")).why()).contains("belongs to chef");
        assertThat(((Owners.Refused) kitchen.owners().share(IT, "Carl", "chef", "x")).why())
                .isEqualTo("chef has one of its own already, pkg:instance/larder-over-rest-1.0-2");
        kitchen.owners().share(OURS, "Dee", "baker", "for the bread");
        kitchen.owners().approve("share-larder-over-rest-1.0-2-with-baker", "Carl", "chef");
        assertThat(sentTo("baker")).isEqualTo(kitchen.running().all().getLast().where());
        kitchen.running().stop(IT, "Ana", "head-waiter", "the end");
        assertThat(kitchen.running().all()).extracting(Made::instance).containsExactly(OURS.toString());
        assertThat(((Reply.Ready) asks("head-waiter", Accept.KNOWN)).owner()).isEqualTo("head-waiter");
    }

    /** One that is shared with them isn't better than their own. */
    @Test
    void aTeamIsSentToItsOwnFirst() throws IOException {
        Made ours = ours();
        kitchen.running().stop(OURS, "Carl", "chef", "cleaning");
        new Shares(dir, kitchen.clock).add(new Share(Share.SCHEMA, Kitchen.CLOCK.instant(), Share.SHARED, IT.toString(), "chef", "Ana",
                "head-waiter", "after all", null));
        assertThat(sentTo("chef")).isEqualTo(theirs.where());
        Made again = start(Kitchen.LARDER_OVER_REST, "Carl", "chef");
        assertThat(sentTo("chef")).isEqualTo(again.where()).isNotEqualTo(theirs.where());
        assertThat(ours.instance()).isNotEqualTo(again.instance());

        kitchen.owners().giveUp(IT, "Ana", "head-waiter", "broken", JANUARY);
        assertThat(kitchen.owners().proposals()).as("they have one already").isEmpty();
    }

    @Test
    void aNoFromTheLardersTeamIsFinal() {
        refused();
        asks("chef", Accept.NEW);
        kitchen.making().decline(ANOTHER, "Kim", "larder-team", "one is enough");
        assertThat(last(asks("chef", Accept.NEW))).isEqualTo(ANOTHER + " was turned down by larder-team: one is enough");
        assertThat(kitchen.making().proposals()).isEmpty();
    }

    @Test
    void ifNobodyRunsOneItCanBeAskedForAtOnce() throws IOException {
        kitchen.running().stop(IT, "Ana", "head-waiter", "the end");
        assertThat(((Reply.Ready) asks("chef", Accept.KNOWN)).owner()).isEqualTo("head-waiter");
        assertThat(((Reply.Ready) asks("head-waiter", Accept.NEW)).owner()).isEqualTo("head-waiter");
        assertThat(asks(null, Accept.NEW)).isInstanceOf(Reply.Ready.class);
        assertThat(((Reply.Proposed) asks("chef", Accept.NEW)).proposal().why()).endsWith("and nothing running can answer");
        agreed();
        assertThat(((Reply.Ready) asks("baker", Accept.KNOWN)).owner()).isEqualTo("head-waiter and chef");
        assertThat(((Reply.Ready) asks("chef", Accept.KNOWN)).owner()).isEqualTo("chef");
        assertThat(start(Kitchen.LARDER_OVER_REST, "Carl", "chef").owner()).isEqualTo("chef");
    }

    @Test
    void oneThatDoesntStartLeavesNothingForTheNextTeam() throws Exception {
        kitchen.owners().share(IT, "Dee", "baker", "for the bread");
        kitchen.owners().approve("share-larder-over-rest-1.0-1-with-baker", "Ana", "head-waiter");
        refused();
        asks("chef", Accept.NEW);
        agreed();
        ProcessHandle program = ProcessHandle.of(theirs.pid()).orElseThrow();
        program.destroy();
        program.onExit().get();
        assertThat(kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", Map.of("stock", "/nowhere"), 0))
                .isInstanceOf(Running.Refused.class);

        Made ours = start(Kitchen.LARDER_OVER_REST, "Carl", "chef");
        assertThat(ours.instance()).isEqualTo(OURS.toString());
        assertThat(new Shares(dir, kitchen.clock).users(ours)).isEmpty();
        Made again = start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter");
        assertThat(new Shares(dir, kitchen.clock).users(again)).containsExactly("baker");
        assertThat(kitchen.running().all()).extracting(Made::instance).containsExactly(ours.instance(), again.instance());
    }

    @Test
    void eachIsReplacedByItself() throws IOException {
        Made ours = ours();
        kitchen.write(Kitchen.CORRECTED);
        List<Making.Again> again = List.copyOf(kitchen.running().again(LOOK).values());
        assertThat(again.getFirst().proposed().proposal().id()).isEqualTo("larder-over-rest-1.1");
        assertThat(again.getLast().why()).isEqualTo("pkg:recipe/larder-over-rest@1.1 is proposed for head-waiter, and has to be approved"
                + " before chef can have one too");
        kitchen.agreed("larder-over-rest-1.1");

        again = List.copyOf(kitchen.running().again(LOOK).values());
        assertThat(again.getFirst().ready()).isEqualTo(REPLACEMENT);
        String id = "another-larder-over-rest-1.1-for-chef";
        assertThat(again.getLast().proposed().proposal().id()).isEqualTo(id);
        assertThat(again.getLast().proposed().proposal().why()).startsWith("it would take the place of pkg:recipe/larder-over-rest@1.0: ");
        assertThat(((Running.Started) starts(REPLACEMENT, "Ana", "head-waiter")).instead().instance()).isEqualTo(IT.toString());
        assertThat(sentTo("chef")).as("theirs goes on").isEqualTo(ours.where());

        kitchen.making().approve(id, "Carl", "chef");
        kitchen.making().approve(id, "Kim", "larder-team");
        Running.Started newer = (Running.Started) starts(REPLACEMENT, "Carl", "chef");
        assertThat(newer.instead().instance()).isEqualTo(OURS.toString());
        assertThat(sentTo("chef")).isEqualTo(newer.made().where());
    }

    /** Whichever of the two is listed first, which is by their ports. */
    @ParameterizedTest
    @ValueSource(ints = {-1, 1})
    void itIsHandedOverByItself(int side) throws IOException {
        ours(beside(side));
        kitchen.owners().share(OURS, "Dee", "baker", "for the bread");
        kitchen.owners().approve("share-larder-over-rest-1.0-2-with-baker", "Carl", "chef");
        kitchen.owners().giveUp(OURS, "Carl", "chef", "the menus are done", JANUARY);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-2-to-baker", "Dee", "baker");
        assertThat(kitchen.making().approved(Kitchen.LARDER_OVER_REST)).extracting(Making.Approved::owner)
                .containsExactly("head-waiter", "baker");

        // The chef may ask for another, and what was agreed about the first doesn't count.
        assertThat(((Reply.Proposed) asks("chef", Accept.NEW)).standing().left()).containsExactly("chef", "larder-team");
    }

    /** The chef may have two: the one approved for them, and the one they took over. */
    @Test
    void whoeverMayHaveTwoHandsOverOne() throws IOException {
        ours();
        kitchen.running().stop(OURS, "Carl", "chef", "cleaning");
        Shares shares = new Shares(dir, kitchen.clock);
        for (String team : List.of("chef", "baker")) {
            shares.add(new Share(Share.SCHEMA, Kitchen.CLOCK.instant(), Share.SHARED, IT.toString(), team, "Ana", "head-waiter", "after all", null));
        }
        kitchen.owners().giveUp(IT, "Ana", "head-waiter", "broken", JANUARY);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-1-to-chef", "Carl", "chef");
        assertThat(kitchen.making().approved(Kitchen.LARDER_OVER_REST)).extracting(Making.Approved::owner).containsExactly("chef");
        kitchen.owners().giveUp(IT, "Carl", "chef", "one is enough", JANUARY);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-1-to-baker", "Dee", "baker");
        assertThat(kitchen.making().approved(Kitchen.LARDER_OVER_REST)).extracting(Making.Approved::owner).containsExactly("baker", "chef");
    }

    /** What was agreed about a replacement was for the one who had it then. */
    @Test
    void whatWasWantedInItsPlaceGoesWithIt() throws IOException {
        ours();
        kitchen.write(Kitchen.CORRECTED);
        kitchen.running().again(LOOK);
        kitchen.agreed("larder-over-rest-1.1");
        kitchen.running().again(LOOK);
        kitchen.owners().share(OURS, "Dee", "baker", "for the bread");
        kitchen.owners().approve("share-larder-over-rest-1.0-2-with-baker", "Carl", "chef");
        kitchen.owners().giveUp(OURS, "Carl", "chef", "the menus are done", JANUARY);
        kitchen.owners().approve("hand-over-larder-over-rest-1.0-2-to-baker", "Dee", "baker");
        assertThat(kitchen.making().proposals()).singleElement().matches(o -> o.proposal().id()
                .equals("another-larder-over-rest-1.1-for-baker") && o.standing().left().equals(List.of("baker", "larder-team")));
        assertThat(kitchen.making().approved(REPLACEMENT)).extracting(Making.Approved::owner).containsExactly("head-waiter");
    }

    @Test
    void ifTheTermsChangeEverybodyIsAskedAgain() throws IOException {
        refused();
        asks("chef", Accept.NEW);
        kitchen.making().approve(ANOTHER, "Kim", "larder-team");
        java.nio.file.Files.writeString(dir.resolve("another.jsonl"), java.nio.file.Files.readString(dir.resolve("another.jsonl"))
                .replace("128 MB", "64 MB"));
        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(((Reply.Proposed) asks("chef", Accept.NEW)).standing().left()).containsExactly("chef", "larder-team");
    }

    @Test
    void itIsOnlyForSomebody() throws IOException {
        kitchen.running().stop(IT, "Ana", "head-waiter", "the end");
        assertThat(asks("governor", Accept.NEW)).isInstanceOf(Reply.Ready.class);
        refused();
        assertThat(kitchen.making().proposals()).isEmpty();
    }
}

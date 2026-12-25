package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Limits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A caller says the most it will allow. The larder over REST needs 128 MB, 0.35 of a processor, and up to 3 minutes to start. */
class MostTest {

    private static final Limits LITTLE = Limits.of("100 MB", null, null);
    private static final Limits QUICK = Limits.of(null, null, "2m");
    private static final Limits ENOUGH = Limits.of("128 MB", "0.35", "3m");
    private static final String MEMORY = "needs 128 MB of memory, and you will allow 100 MB";
    private static final String WAIT = "may take up to 3 minutes to start, and you will allow 2 minutes";

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
    }

    @AfterEach
    void close() {
        kitchen.close();
    }

    private Reply asks(String caller, Accept accept, Limits limits) {
        return kitchen.making().ask(Kitchen.over("rest", caller, accept).within(limits), Duration.ofSeconds(5));
    }

    private String no(String caller, Accept accept, Limits limits) {
        return String.join("\n", ((Reply.No) asks(caller, accept, limits)).next());
    }

    private void started() throws IOException {
        kitchen.approved();
        assertThat(kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0))
                .isInstanceOf(Running.Started.class);
    }

    @Test
    void whatIsPastALimitIsNeitherTestedNorProposed() {
        assertThat(no("head-waiter", Accept.NEW, LITTLE))
                .isEqualTo(Kitchen.LARDER_1 + ", made by following " + Kitchen.OVER_REST + ", " + MEMORY);
        assertThat(kitchen.tests).isZero();
        assertThat(kitchen.making().proposals()).isEmpty();
        assertThat(asks("head-waiter", Accept.NEW, ENOUGH)).isInstanceOf(Reply.Proposed.class);
    }

    /** They are told about it, and not to ask for it again. */
    @Test
    void aHintSaysWhatIsPastALimit() {
        assertThat(no("head-waiter", Accept.RUNNING, LITTLE)).endsWith("\nthat " + MEMORY);
        assertThat(no("head-waiter", Accept.RUNNING, ENOUGH)).endsWith("to have that, ask again and accept new").doesNotContain("allow");
    }

    /** Whoever owns it pays for the room, so nobody else's limit on that counts; but anybody would have to wait. */
    @Test
    void oneThatIsApprovedIsWithinTheOwnersLimitsToo() {
        kitchen.approved();
        assertThat(no("head-waiter", Accept.KNOWN, LITTLE)).contains("that " + MEMORY).doesNotContain("ask again");
        assertThat(no("head-waiter", Accept.NEW, LITTLE)).isEqualTo(Kitchen.LARDER_OVER_REST + " " + MEMORY);
        assertThat(asks("head-waiter", Accept.KNOWN, ENOUGH)).isInstanceOf(Reply.Ready.class);

        assertThat(asks("chef", Accept.KNOWN, LITTLE)).isInstanceOf(Reply.Ready.class);
        assertThat(no("chef", Accept.RUNNING, LITTLE)).endsWith("ask again and accept known").doesNotContain("allow");
        assertThat(no("chef", Accept.KNOWN, QUICK)).contains("that " + WAIT);
        assertThat(no("chef", Accept.NEW, LITTLE)).as("this one would be the chef's own").isEqualTo(Kitchen.LARDER_OVER_REST + " " + MEMORY);
        assertThat(asks("chef", Accept.NEW, ENOUGH)).isInstanceOf(Reply.Proposed.class);
    }

    @Test
    void whatRunsAlreadyTakesNothingMore() throws IOException {
        started();
        assertThat(asks("head-waiter", Accept.RUNNING, Limits.of("1 MB", "0.01", "1s"))).isInstanceOf(Reply.Use.class);
        assertThat(no("head-waiter", Accept.SINGLE, LITTLE)).endsWith("ask again and accept running").doesNotContain("allow");
    }

    @Test
    void oneOfTheirOwnHasToBeWithinTheirLimits() throws IOException {
        started();
        kitchen.owners().share(Address.parse("pkg:instance/larder-over-rest-1.0-1"), "Carl", "chef", "to plan the menus");
        kitchen.owners().decline("share-larder-over-rest-1.0-1-with-chef", "Ana", "head-waiter", "it is slow");
        for (Accept accept : new Accept[] {Accept.RUNNING, Accept.NEW}) {
            assertThat(no("chef", accept, LITTLE)).endsWith("\none of your own " + MEMORY).doesNotContain("ask again");
        }
        Reply.Proposed p = (Reply.Proposed) asks("chef", Accept.NEW, ENOUGH);
        kitchen.making().approve(p.proposal().id(), "Carl", "chef");
        kitchen.making().approve(p.proposal().id(), "Kim", "larder-team");
        assertThat(no("chef", Accept.KNOWN, QUICK)).endsWith("\none of your own " + WAIT);
        assertThat(asks("chef", Accept.KNOWN, ENOUGH)).isInstanceOf(Reply.Ready.class);
    }

    @Test
    void theRecordSaysWhatTheyWouldAllow() throws IOException {
        asks("head-waiter", Accept.RUNNING, ENOUGH);
        asks("head-waiter", Accept.RUNNING, Limits.NONE);
        assertThat(Files.readAllLines(dir.resolve("asked.jsonl"))).satisfiesExactly(
                line -> assertThat(line).contains("\"limits\":\"128 MB of memory, 0.35 of a processor, 3 minutes to start\""),
                line -> assertThat(line).doesNotContain("128 MB"));
    }
}

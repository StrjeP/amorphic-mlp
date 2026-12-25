package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue.Access;
import dev.amorphic.concierge.Accept;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Request;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A caller says where it is, or the only place that will do. What is started runs on this computer, wherever that is. */
class WhereTest {

    private static final String CELLAR = "pkg:place.region/cellar";
    private static final String ATTIC = "pkg:place.region/attic";
    private static final String IT = "pkg:instance/larder-over-rest-1.0-1";

    @TempDir
    Path dir;
    Kitchen kitchen;

    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
        kitchen.write(Kitchen.FLOORS);
    }

    @AfterEach
    void close() {
        kitchen.close();
    }

    private Reply asks(String near, String only, Accept accept) {
        return kitchen.making().ask(new Request(Address.parse(Kitchen.LARDER), "head-waiter", Access.REST,
                near == null ? null : Address.parse(near), only == null ? null : Address.parse(only)).accepting(accept), Duration.ofSeconds(5));
    }

    private void started() throws IOException {
        kitchen.approved();
        assertThat(kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0))
                .isInstanceOf(Running.Started.class);
    }

    private static String here(String only) {
        return "anything new would run on this computer, and nobody can say whether that is in " + only;
    }

    @Test
    void whoeverWillOnlyHaveItInOnePlaceIsOfferedNothingNew() throws IOException {
        for (Accept accept : new Accept[] {Accept.KNOWN, Accept.NEW}) {
            assertThat(((Reply.No) asks(null, CELLAR, accept)).next()).containsExactly(Kitchen.LARDER_1
                    + " is the one serving now, but nobody knows whether it is in " + CELLAR, here(CELLAR));
        }
        assertThat(((Reply.No) asks(null, CELLAR, Accept.RUNNING)).next()).as("they didn't ask for anything new").hasSize(1);
        assertThat(kitchen.tests).isZero();
        assertThat(kitchen.making().proposals()).isEmpty();
        kitchen.approved();
        assertThat(asks(null, CELLAR, Accept.KNOWN)).as("although it could be started").isInstanceOf(Reply.No.class);
        assertThat(asks(CELLAR, null, Accept.KNOWN)).as("near is only a preference").isInstanceOf(Reply.Ready.class);
    }

    /** The larder itself is known to be there, and only has to be asked another way. */
    @Test
    void whatCouldBePutInFrontMightNotBeThere() {
        Request request = new Request(Address.parse(Kitchen.LARDER), "head-waiter", Access.REST, null, Address.parse(CELLAR));
        Answer.Suggestion front = new Answer.Suggestion(Kitchen.LARDER_1, null, Access.REST, Access.ENVELOPE, Kitchen.OVER_REST, null);
        assertThat(Making.onlyThere(new Answer.NoMatch(request, "no", List.of(), List.of(front), Kitchen.CLOCK.instant(), List.of())))
                .containsExactly(here(CELLAR));
        assertThat(Making.onlyThere(new Answer.NoMatch(request, "no", List.of(), Kitchen.CLOCK.instant(), List.of()))).isEmpty();
    }

    @Test
    void oneThatAPlatformHasSeenThereWillDo() throws IOException {
        started();
        assertThat(asks(null, CELLAR, Accept.RUNNING)).as("nobody has said where it is").isInstanceOf(Reply.No.class);
        kitchen.isOnTheTill(IT);
        assertThat(asks(null, CELLAR, Accept.RUNNING)).isInstanceOf(Reply.Use.class);
        assertThat(Listing.of(asks(CELLAR, null, Accept.RUNNING))).endsWith(", and it is near, in " + CELLAR);
        assertThat(Listing.of(asks(ATTIC, null, Accept.RUNNING))).endsWith(", though it isn't near");
        assertThat(((Reply.No) asks(null, ATTIC, Accept.NEW)).next()).last().isEqualTo(here(ATTIC));
    }

    @Test
    void aPlaceThatNobodyHasHeardOfIsMostLikelyAMistake() throws IOException {
        assertThat(Listing.of(asks(null, "pkg:place.region/celar", Accept.NEW))).isEqualTo("no: nobody has heard of pkg:place.region/celar");
        started();
        assertThat(Listing.of(asks("pkg:place.region/celar", null, Accept.RUNNING)))
                .endsWith("\n    nobody can say which is the nearest: nobody has heard of pkg:place.region/celar");
    }
}

package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Panel 8: labels has the library inside a supplier's, so a person chooses a way out. */
class WaysOutTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));

    @TempDir
    Path records;

    private Services services;
    private Trials trials;
    private Patching patching;
    private WaysOut ways;
    private Governor governor;
    private Notices notices;

    private static LocalDate march(int day) {
        return LocalDate.of(2027, 3, day);
    }

    @BeforeEach
    void start() throws IOException {
        services = Services.start(ENV, records.resolve("builds"));
        trials = new Trials(ENV, records, services);
        patching = new Patching(ENV, records, ENV.resolve("recordings"), services, trials);
        notices = new Notices(ENV.resolve("notices"), services);
        ways = new WaysOut(ENV, records, "long-dates", notices, services, trials);
        governor = new Governor(notices, services, trials, patching, ways);
    }

    private Governor.Line labels() throws IOException {
        return governor.look("long-dates").lines().stream().filter(one -> one.service().equals("labels")).findFirst()
                .orElseThrow();
    }

    private WaysOut.Way way(String name) throws IOException {
        return ways.of("labels").ways().stream().filter(one -> one.name().equals(name)).findFirst().orElseThrow();
    }

    private boolean exposed() throws IOException {
        return notices.find("long-dates").contain().stream().anyMatch(one -> one.service().equals("labels"));
    }

    private Services.Sent sent(LocalDate day) throws IOException {
        return trials.day(day).sent().stream().filter(one -> one.service().equals("labels")).findFirst().orElseThrow();
    }

    @Test
    void theThreeWaysSayWhatEachCostsAndNoneIsChosenForAnybody() throws IOException {
        trials.day(march(5));

        WaysOut.Ways all = ways.of("labels");

        assertEquals(List.of("older", "off", "accept"), all.ways().stream().map(WaysOut.Way::name).toList());
        assertEquals(List.of(true, true, false), all.ways().stream().map(WaysOut.Way::closes).toList());
        assertNull(all.chosen());
        assertEquals("theirs", labels().state());
        assertEquals("ways labels", labels().next());
        assertThrows(IllegalArgumentException.class, () -> ways.of("checkout"), "ours is patched");
        assertThrows(IllegalArgumentException.class, () -> ways.of("stock-count"));
    }

    @Test
    void theOlderVersionEarnsItsPlaceLikeAnyOtherBuildHoweverCloseTheDate() throws IOException {
        trials.day(march(1));
        assertFalse(way("older").ready(), "one day's labels are not enough");
        assertThrows(IllegalArgumentException.class, () -> ways.choose("labels", "older", null, "you"));

        Services.Sent before = sent(march(5));
        assertEquals(0, before.byHand());
        assertTrue(way("older").ready());
        ways.choose("labels", "older", null, "you");

        assertFalse(exposed());
        assertEquals("older", labels().state());
        Services.Sent after = sent(march(5));
        assertEquals(List.of(), after.wrong());
        assertTrue(after.byHand() > 0 && after.byHand() < after.requests());
        assertTrue(way("older").costs().startsWith(after.byHand() + " of today's 80"));
        assertEquals(List.of(), patching.audit().unexplained(), "an older version of ours is explained");
        start();
        assertEquals("older", labels().state(), "after a restart");
    }

    @Test
    void turnedOffNothingRunsAndAllOfItIsDoneByHand() throws IOException {
        trials.day(march(5));
        ways.choose("labels", "off", null, "you");

        assertFalse(exposed());
        assertEquals("off", labels().state());
        assertEquals(80, sent(march(5)).byHand());
        assertThrows(IllegalArgumentException.class, () -> services.service("labels"));
        assertTrue(trials.cases().stream().noneMatch(one -> one.service().equals("labels")));
        patching.audit();
        start();
        assertEquals("off", labels().state(), "after a restart");
        ways.choose("labels", "accept", march(12), "you");
        assertTrue(exposed(), "choosing again replaces the last choice");
    }

    @Test
    void anAcceptedRiskHasANameAndADateAndIsAskedAboutAgainWhenItPasses() throws IOException {
        trials.day(march(5));
        assertThrows(IllegalArgumentException.class, () -> ways.choose("labels", "accept", null, "you"), "no date");
        assertThrows(IllegalArgumentException.class, () -> ways.choose("labels", "accept", march(31), "you"), "too far");
        assertThrows(IllegalArgumentException.class, () -> ways.choose("labels", "accept", march(5), "you"), "today");
        assertNull(ways.of("labels").chosen(), "a refused choice leaves nothing behind");

        ways.choose("labels", "accept", march(12), "Ann");

        assertTrue(exposed(), "the hole is still there, and the governor says so");
        assertEquals("accepted", labels().state());
        assertTrue(labels().says().contains("accepted until Friday 12 March, by Ann"));
        assertEquals(1, governor.look("long-dates").accepted());
        trials.day(march(8));
        assertEquals("accepted", labels().state());

        trials.day(march(15));
        assertEquals("lapsed", labels().state());
        assertEquals("ways labels", labels().next());
        assertEquals(0, governor.look("long-dates").accepted());
        start();
        assertEquals("lapsed", labels().state(), "after a restart");
        ways.choose("labels", "off", null, "you");
        assertEquals("off", labels().state());
    }
}

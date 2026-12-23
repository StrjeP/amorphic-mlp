package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.amorphic.builds.Gate;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TrialsTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));
    private static final LocalDate TUESDAY = LocalDate.of(2027, 3, 2);

    @TempDir
    Path records;

    private Services services;
    private Patching patching;
    private Trials trials;

    /** The app as it starts: the services, then what has been done to them, read back from the records. */
    private Trials start() throws IOException {
        services = Services.start(ENV, records.resolve("builds"));
        trials = new Trials(ENV, records, services);
        patching = new Patching(ENV, records, ENV.resolve("recordings"), services, trials);
        return trials;
    }

    private Trials.Trial patch(String service) throws IOException {
        if (patching.all().isEmpty()) {
            patching.write();
            patching.prove();
            patching.approve("Ann");
        }
        patching.apply(service);
        return trials.all().stream().filter(trial -> trial.service().equals(service)).findFirst().orElseThrow();
    }

    @Test
    void aPatchedCheckoutStartsWithNothingAndTakesOverOnceItHasEarnedIt() throws IOException {
        start();
        Trials.Trial patched = patch("checkout");

        assertEquals(Gate.State.COMPARING, patched.standing().state());
        assertEquals(0, patched.standing().compared());
        assertEquals(4, patched.standing().casesRight());
        assertThrows(IllegalArgumentException.class, () -> trials.takeOver("checkout", "you"));
        String serving = services.service("checkout").build().hash();

        trials.day(TUESDAY);
        assertEquals(serving, services.service("checkout").build().hash(), "earning it isn't taking over");
        assertEquals(Gate.State.EARNED, trials.all().get(0).standing().state());

        trials.takeOver("checkout", "you");
        assertTrue(services.service("checkout").build().hash().startsWith(patched.patched()));
        start();
        assertTrue(services.service("checkout").build().hash().startsWith(patched.patched()), "after a restart");
    }

    @Test
    void theSameDayCountsOnce() throws IOException {
        start();
        patch("gift-cards");

        assertTrue(trials.day(TUESDAY).compared().get(0).counted());
        assertEquals(false, trials.day(TUESDAY).compared().get(0).counted());
        assertEquals(6, trials.all().get(0).standing().compared());
    }

    @Test
    void aQuietServiceEarnsItOnRecordedRequests() throws IOException {
        start();
        patch("gift-cards");

        Trials.Trial replayed = trials.replay("gift-cards");

        assertEquals(102, replayed.standing().compared());
        // Every card runs to the end of a month, so nothing here can show how the new library reads other dates.
        assertEquals(Gate.State.EARNED, replayed.standing().state());
    }

    @Test
    void aRewriteMustBeProvedAndApprovedFirstAndOnlyPatchesWhatUsesTheLibraryItself() throws IOException {
        start();
        patching.write();

        assertThrows(IllegalArgumentException.class, () -> patching.apply("checkout"), "not proved yet");
        assertThrows(IllegalArgumentException.class, () -> patching.approve("Ann"), "nobody is asked before the proof");
        assertEquals("proved", patching.prove().state());
        assertThrows(IllegalArgumentException.class, () -> patching.apply("checkout"), "not approved yet");
        assertEquals(new Patching.Approved("Ann", "2027-03-01"), patching.approve("Ann").approved());
        assertEquals(4, patching.all().get(0).changed() + patching.all().get(0).left(), "its own three, and one left alone that we added");
        assertThrows(IllegalArgumentException.class, () -> patching.apply("labels"), "the library is inside the supplier's");
        assertThrows(IllegalArgumentException.class, () -> patching.apply("stock-count"), "no library at all");
    }

    @Test
    void theSameRewriteCostsNothingTheSecondTime() throws IOException {
        start();
        patch("checkout");
        patch("delivery");
        patch("returns");

        var listed = patching.all().get(0);
        assertEquals(3, listed.uses().size());
        assertEquals(4207, listed.tokens());
        assertTrue(listed.uses().stream().allMatch(use -> use.tokens() == 0));
        assertEquals(1419 + 1251, listed.tokensSaved(), "only checkout and returns were ever changed directly");
        for (var trial : trials.all()) {
            assertEquals(Gate.State.COMPARING, trial.standing().state(), trial.service());
        }
        start();
        assertEquals(3, patching.all().get(0).uses().size(), "read back after a restart");
        assertEquals(3, trials.all().size());
    }
}

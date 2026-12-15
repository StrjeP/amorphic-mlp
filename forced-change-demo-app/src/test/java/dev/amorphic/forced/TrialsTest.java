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

    private Trials start() throws IOException {
        services = Services.start(ENV, records.resolve("builds"));
        return new Trials(ENV, records, services);
    }

    @Test
    void aPatchedCheckoutStartsWithNothingAndTakesOverOnceItHasEarnedIt() throws IOException {
        Trials trials = start();
        Trials.Trial patched = trials.patch("checkout");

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
        Trials trials = start();
        trials.patch("gift-cards");

        assertTrue(trials.day(TUESDAY).compared().get(0).counted());
        assertEquals(false, trials.day(TUESDAY).compared().get(0).counted());
        assertEquals(6, trials.all().get(0).standing().compared());
    }

    @Test
    void aQuietServiceEarnsItOnRecordedRequests() throws IOException {
        Trials trials = start();
        trials.patch("gift-cards");

        Trials.Trial replayed = trials.replay("gift-cards");

        assertEquals(102, replayed.standing().compared());
        // Every card runs to the end of a month, so nothing here can show how the new library reads other dates.
        assertEquals(Gate.State.EARNED, replayed.standing().state());
    }
}

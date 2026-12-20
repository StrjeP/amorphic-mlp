package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The hole is in the old library's code, and the patch closes it. */
class HoleTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));

    @TempDir
    Path records;

    private Services services;
    private Patching patching;
    private Hole hole;

    @BeforeEach
    void start() throws IOException {
        services = Services.start(ENV, records.resolve("builds"));
        var trials = new Trials(ENV, records, services);
        patching = new Patching(ENV, records, ENV.resolve("recordings"), services, trials);
        hole = new Hole(services, new Notices(ENV.resolve("notices"), services), trials, new Cases(ENV, records));
    }

    @Test
    void theOldBuildNeverComesBackAndThePatchedOneRefusesAtOnce() throws IOException {
        patching.write();
        patching.prove();
        patching.approve("Ann");
        patching.apply("returns");

        List<Hole.Tried> tried = hole.service("long-dates", "returns").tried();

        assertEquals(List.of("before the notice, serving now", "on trial"),
                tried.stream().map(Hole.Tried::which).toList());
        assertTrue(tried.get(0).stuck());
        assertNull(tried.get(0).said());
        assertFalse(tried.get(1).stuck());
        assertEquals("refused: Too long to be a date", tried.get(1).said());
        assertTrue(ProcessHandle.current().children().noneMatch(ProcessHandle::isAlive), "nothing is left running");
    }

    @Test
    void everyServiceThatContainsTheLibraryHasTheHoleOneOfThemThroughASupplier() throws IOException {
        List<Hole.Tried> tried = hole.serving("long-dates").tried();

        assertEquals(List.of("checkout", "delivery", "gift-cards", "returns", "labels"),
                tried.stream().map(Hole.Tried::service).toList());
        assertTrue(tried.stream().allMatch(Hole.Tried::stuck));
        assertThrows(IllegalArgumentException.class, () -> hole.service("long-dates", "stock-count"));
    }

    @Test
    void anOlderVersionFromBeforeTheLibraryDoesNotHaveIt() throws IOException {
        services.serve(services.older("labels"));

        Hole.Tried now = hole.service("long-dates", "labels").tried().get(1);

        assertEquals("serving now", now.which());
        assertFalse(now.stuck());
        assertTrue(now.said().startsWith("refused: "), now.said());
    }
}

package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlanningTest {

    private static final Path ENV = Path.of(System.getProperty("forced.env"));

    @TempDir
    Path records;

    private Patching patching;
    private Planning planning;

    private void start() throws IOException {
        Services services = Services.start(ENV, records.resolve("builds"));
        Trials trials = new Trials(ENV, records, services);
        patching = new Patching(ENV, records, ENV.resolve("recordings"), services, trials);
        planning = new Planning(new Notices(ENV.resolve("notices"), services), services, trials, patching);
    }

    private static List<String> services(Planning.Planned planned) {
        return planned.steps().stream().map(Planning.Step::service).toList();
    }

    @Test
    void withNoRewriteTheCheapestWayIsToWriteOneAndReuseIt() throws IOException {
        start();
        Planning.Planned planned = planning.plan("long-dates");

        assertEquals("nothing running contains tidy-dates 1.4", planned.goal());
        assertEquals(7, planned.steps().size());
        assertTrue(planned.steps().get(0).does().startsWith("the AI writes a rewrite"));
        assertTrue(planned.steps().get(1).does().startsWith("prove the rewrite"));
        assertTrue(planned.steps().get(2).does().startsWith("a person reads the rewrite"));
        assertEquals(4207, planned.tokens(), "only writing the rewrite costs anything");
        assertTrue(planned.chose().startsWith("reuse"));
        assertTrue(planned.directly().tokens() > planned.tokens(), "changing each by itself costs more here");
    }

    @Test
    void whoIsExposedSetsTheOrderOfTheServices() throws IOException {
        start();
        Planning.Planned planned = planning.plan("long-dates");

        List<String> patched = planned.steps().stream().skip(3).map(Planning.Step::service).toList();
        assertEquals(List.of("checkout", "delivery", "gift-cards", "returns"), patched);
        assertEquals(List.of("customers", "customers", "staff", "staff"),
                planned.steps().stream().skip(3).map(Planning.Step::faces).toList());
    }

    @Test
    void whatCannotBePatchedIsSaidAndTheRestIsStillPlanned() throws IOException {
        start();
        Planning.Planned planned = planning.plan("long-dates");

        assertEquals(1, planned.cannot().size());
        assertEquals("labels", planned.cannot().get(0).service());
        assertTrue(planned.cannot().get(0).why().contains("supplier"));
        assertTrue(!services(planned).contains("labels"));
    }

    @Test
    void theAlternativeSaysWhichCostsWereRecordedAndWhichAreEstimated() throws IOException {
        start();
        Planning.Directly directly = planning.plan("long-dates").directly();

        assertEquals(List.of("checkout", "returns"), directly.measured());
        assertEquals(List.of("delivery", "gift-cards"), directly.estimated());
        assertEquals(1419 + 1251 + 2 * 1335, directly.tokens());
    }

    @Test
    void onceTheRewriteIsApprovedNothingMoreIsSpentAndPatchedServicesDropOut() throws IOException {
        start();
        assertNull(patching.state());
        patching.write();
        patching.prove();
        patching.approve("Ann");
        patching.apply("checkout");

        Planning.Planned planned = planning.plan("long-dates");

        assertEquals(0, planned.tokens());
        assertEquals(List.of("checkout"), planned.already());
        assertEquals(List.of("delivery", "gift-cards", "returns"), services(planned));
        assertEquals("approved", planned.rewrite());
    }
}

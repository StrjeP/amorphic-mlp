package dev.amorphic.demo;

import dev.amorphic.access.AccessException;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.demo.pricing.AddressTableException;
import dev.amorphic.demo.pricing.Bound;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.TestCases;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

/**
 * Finds out which specifications each running version meets (spec 05, section 54). Every two seconds it asks the inventory
 * what is running, sends whatever hasn't had them the test cases of each specification, and records how it did. What they
 * answer goes to nobody, and isn't counted among the answers that are compared.
 */
@Component
class SendingCases implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger LOG = LoggerFactory.getLogger(SendingCases.class);

    private final Inventory inventory;
    private final CatalogueCache catalogue;
    private final Reaching reaching;
    private final CaseRuns runs;
    private final Duration every;
    /** What went wrong the last time, so that each is said once and not every two seconds. */
    private Set<String> troubles = Set.of();
    private final ScheduledExecutorService looks = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("sending-cases").factory());

    SendingCases(Inventory inventory, CatalogueCache catalogue, Reaching reaching, CaseRuns runs,
            @Value("${amorphic.cases.every}") Duration every) {
        this.inventory = inventory;
        this.catalogue = catalogue;
        this.reaching = reaching;
        this.runs = runs;
        this.every = every;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        looks.scheduleWithFixedDelay(this::look, 0, every.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void look() {
        Set<String> now = new HashSet<>();
        try {
            if (inventory.observe(InventoryController.TIMEOUT) instanceof Inventory.Observed o) {
                for (TestCases.Due due : TestCases.due(CatalogueView.of(catalogue).catalogue(), o.snapshot())) {
                    try {
                        send(due);
                    } catch (AccessException | AddressTableException e) {
                        // It may have just been stopped, or not be ready. Nothing is recorded, so it is tried again.
                        now.add("couldn't send " + due.version() + " the cases " + due.cases().address() + ": " + e.getMessage());
                    }
                }
            }
        } catch (RuntimeException e) {
            // Thrown, it would stop the looking for good.
            now.add("couldn't find out which specifications the running versions meet: " + e);
        }
        now.stream().filter(t -> !troubles.contains(t)).forEach(LOG::warn);
        troubles = now;
    }

    private void send(TestCases.Due due) {
        Bound there = reaching.reach(due.version(), due.where());
        // As of when it began: it only counts for what was already running then.
        Instant at = Instant.now();
        EvalRun run = due.cases().run(there.instance().address().toString(), due.version(),
                request -> there.invoker().invoke(due.version(), request).envelope());
        runs.add(at, run);
        LOG.info("{} got {} of the {} cases of {} right", run.instance(),
                run.cases().stream().filter(c -> c.result() == EvalRun.Result.RIGHT).count(), run.cases().size(), run.evalSet());
    }

    @PreDestroy
    void stop() {
        looks.shutdownNow();
    }
}

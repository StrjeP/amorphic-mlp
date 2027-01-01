package dev.amorphic.demo;

import dev.amorphic.governor.Governor;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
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
 * Asks the governor, every second, to make the next step of a whole move that somebody approved. The governor decides
 * whether there is one and whether its evidence is in, so while nothing is approved this changes nothing. It asks
 * whichever governor the address table names, so there is only ever one making the steps.
 */
@Component
class CarryingOn implements ApplicationListener<ApplicationReadyEvent> {

    private static final Logger LOG = LoggerFactory.getLogger(CarryingOn.class);

    private final Governor governor;
    private final Duration every;
    private final ScheduledExecutorService asks = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().daemon().name("governor-carry-on").factory());

    CarryingOn(Governor governor, @Value("${amorphic.governor.carry-on-every:1s}") Duration every) {
        this.governor = governor;
        this.every = every;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        asks.scheduleWithFixedDelay(this::ask, every.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void ask() {
        try {
            switch (governor.carryOn(GovernorController.TIMEOUT)) {
                case Governor.Moved m -> LOG.info("made {} as approved in advance; address table {}", m.proposal().id(),
                        m.generation());
                case Governor.Ended e -> LOG.warn("the approval of a whole move has ended: {}", e.why());
                case Governor.NothingApproved n -> { }
                case Governor.StillWaiting w -> LOG.debug("waiting to carry on: {}", w.reasons());
            }
        } catch (RuntimeException e) {
            // Thrown, it would stop the asking for good. Nothing is moved, and it asks again in a moment.
            LOG.warn("couldn't ask the governor to carry on", e);
        }
    }

    @PreDestroy
    void stop() {
        asks.shutdownNow();
    }
}

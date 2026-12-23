package dev.amorphic.demo;

import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.governor.Decision;
import dev.amorphic.governor.DecisionLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

/**
 * Records the table the app was deployed with, as a decision, once the app is up. A table that needs the app rebuilt
 * doesn't arrive through {@code POST /admin/address-table}: the app starts with it. Whoever deploys says so
 * ({@code amorphic.deploy.id}, {@code .by}, {@code .source}, and {@code .proposal} when it carries out an approval);
 * with no deploy id, nothing is recorded. A restart of the same deploy isn't recorded again.
 */
@Component
class DeployRecorder implements ApplicationListener<ApplicationReadyEvent> {

    private final DecisionLog decisions;
    private final ReloadableRouting routing;
    private final Clock clock;
    private final String addresses;
    private final String id;
    private final String by;
    private final String source;
    private final String proposal;

    @Autowired
    DeployRecorder(DecisionLog decisions, ReloadableRouting routing, @Value("${amorphic.addresses}") String addresses,
            @Value("${amorphic.deploy.id:}") String id, @Value("${amorphic.deploy.by:}") String by,
            @Value("${amorphic.deploy.source:}") String source, @Value("${amorphic.deploy.proposal:}") String proposal) {
        this(decisions, routing, Clock.systemUTC(), addresses, id, by, source, proposal);
    }

    DeployRecorder(DecisionLog decisions, ReloadableRouting routing, Clock clock, String addresses, String id,
            String by, String source, String proposal) {
        this.decisions = decisions;
        this.routing = routing;
        this.clock = clock;
        this.addresses = addresses;
        this.id = id;
        this.by = by;
        this.source = source;
        this.proposal = proposal;
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        record();
    }

    void record() {
        if (id.isBlank() || decisions.read().stream().anyMatch(d -> id.equals(d.deploy()))) {
            return;
        }
        String table;
        try {
            table = Files.readString(Path.of(addresses), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the table the app was deployed with, " + addresses, e);
        }
        decisions.record(Decision.redeployed(clock.instant(), by.isBlank() ? null : by,
                source.isBlank() ? addresses : source, proposal.isBlank() ? null : proposal,
                routing.current().generation(), table, id));
    }
}

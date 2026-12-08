package dev.amorphic.governor.service;

import dev.amorphic.governor.Governor;
import dev.amorphic.governor.HttpCatalogueSink;
import dev.amorphic.governor.HttpTableSink;
import dev.amorphic.governor.RuleGovernor;
import dev.amorphic.governor.RuleTable;
import dev.amorphic.inventory.HttpSources;
import dev.amorphic.inventory.RemoteInventory;
import dev.amorphic.inventory.Sources;
import java.nio.file.Path;
import java.security.Security;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * The governor as its own service, for a {@code remote} binding of the address table's
 * {@code governor} entry. It asks the demo app's /inventory, which the app routes to wherever the
 * table puts the inventory, and sends approved tables to the app's /admin/address-table and approved catalogue changes to its
 * /admin/catalogue/changes.
 * Proposals are held in memory, as in-process. The catalogue is the one the app is using, read from the
 * app's /catalogue (spec 05), so the governor and the app agree on its version.
 */
@SpringBootApplication
public class GovernorServiceApplication {

    public static void main(String[] args) {
        // Short DNS caching, so a restarted container is seen quickly (as in the demo app).
        Security.setProperty("networkaddress.cache.ttl", "5");
        Security.setProperty("networkaddress.cache.negative.ttl", "1");
        SpringApplication.run(GovernorServiceApplication.class, args);
    }

    @Bean
    Governor governor(@Value("${amorphic.app.url}") String appUrl, @Value("${amorphic.governor.rules}") String rules,
            @Value("${amorphic.decisions}") String decisions) {
        Path rulesPath = Path.of(rules);
        Sources.Catalogues catalogue = HttpSources.catalogue(appUrl);
        return new RuleGovernor(new RemoteInventory(appUrl), () -> {
                    try {
                        return catalogue.current();
                    } catch (Exception e) {
                        throw new IllegalStateException("cannot read the catalogue from the app: " + e.getMessage(), e);
                    }
                },
                () -> RuleTable.load(rulesPath), new HttpTableSink(appUrl), new HttpCatalogueSink(appUrl), Clock.systemUTC())
                .recording(new dev.amorphic.governor.DecisionLog(Path.of(decisions)));
    }
}

package dev.amorphic.inventory.service;

import dev.amorphic.inventory.HttpHealthProbe;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.HttpSources;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.Platforms;
import dev.amorphic.inventory.Sources;
import dev.amorphic.inventory.Tooling;
import java.nio.file.Path;
import java.security.Security;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * The inventory as its own service, for a {@code remote} binding of the address table's
 * {@code inventory} entry. It observes exactly what the in-process inventory does, reading the demo
 * app's live table, evidence and catalogue (the copy the app is using) over HTTP, and looks by
 * itself every few seconds. It goes on from the
 * record the app's inventory kept, and only looks by itself while the table routes the inventory to a service.
 */
@SpringBootApplication
public class InventoryServiceApplication {

    public static void main(String[] args) {
        // Short DNS caching, so a restarted container is seen quickly (as in the demo app).
        Security.setProperty("networkaddress.cache.ttl", "5");
        Security.setProperty("networkaddress.cache.negative.ttl", "1");
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

    @Bean
    Inventory inventory(@Value("${amorphic.app.url}") String appUrl,
            @Value("${amorphic.inventory.min-evidence}") int minEvidence,
            @Value("${amorphic.inventory.instances}") String instances,
            @Value("${amorphic.inventory.record}") String record,
            @Value("${amorphic.inventory.platforms}") String platforms,
            @Value("${amorphic.inventory.platforms-record}") String platformsRecord,
            @Value("${amorphic.inventory.platforms-fresh}") Duration fresh) {
        Sources.Routing routing = HttpSources.routing(appUrl);
        ObservedInventory inventory = new ObservedInventory(routing, HttpSources.evidence(appUrl), new HttpHealthProbe(),
                new HttpMetaProbe(), HttpSources.catalogue(appUrl),
                () -> declared(instances), minEvidence, Clock.systemUTC(),
                Tooling.defaultPlacements(), Path.of(record), platforms(platforms, platformsRecord, fresh),
                HttpSources.runs(appUrl));
        inventory.watch(ObservedInventory.EVERY, () -> inUse(routing));
        return inventory;
    }

    /** What the platforms say, from the reports in the folder {@code reports}; null if there is no folder to read. */
    static Platforms platforms(String reports, String record, Duration fresh) {
        return reports.isBlank() ? null
                : new Platforms(() -> Sources.reportsIn(Path.of(reports)), Path.of(record), fresh);
    }

    /** The instances declared in the file {@code path}, read afresh each time; none if there is no file to read. */
    static Instances declared(String path) {
        return path.isBlank() ? Instances.NONE : Instances.load(Path.of(path));
    }

    /** Whether the table sends the inventory's calls to a service: until it does, the app's own is writing the record. */
    private static boolean inUse(Sources.Routing routing) {
        try {
            return routing.current().roles().stream()
                    .anyMatch(r -> r.capability().equals(Tooling.INVENTORY) && "remote".equals(r.bindingType()));
        } catch (Exception e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }
}

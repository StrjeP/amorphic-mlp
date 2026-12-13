package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.measure.MeasurementLog;
import dev.amorphic.topology.TopologyLog;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the app: the demo's catalogue, the disk, the report's steps, and the composer that runs them each night. */
@Configuration
class CapacityConfig {

    static final Address APP = Address.parse("pkg:capacity/capacity-demo-app@0.1?lang=java");
    static final Address CATALOGUE = Address.parse("pkg:catalogue/capacity");

    @Bean
    Instance self(@Value("${capacity.instance}") String identity) {
        return Instance.deployed(APP, identity, null);
    }

    @Bean(destroyMethod = "close")
    FileCatalogue catalogue(@Value("${capacity.env}") Path env) {
        return new FileCatalogue(env.resolve("catalogue.yaml"), CATALOGUE).start(Duration.ofSeconds(1));
    }

    @Bean
    Disk disk(@Value("${capacity.records}") Path records, @Value("${capacity.disk}") long size) {
        Disk disk = new Disk(records.resolve("disk"), size);
        OldExports.on(disk);
        return disk;
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    @Bean
    Composer composer(FileCatalogue catalogue, Disk disk, Instance self, Executor background,
            @Value("${capacity.records}") Path records) {
        return new Composer(Recipes.among(() -> catalogue.current().catalogue().outcomes()),
                new Steps(self, disk, new Shops()), background, new TopologyLog(records.resolve("topology.jsonl")),
                InstanceRef.of(self), Clock.systemUTC());
    }

    @Bean
    Holdings holdings(Disk disk, FileCatalogue catalogue) {
        return new Holdings(disk, catalogue::current);
    }

    @Bean
    Governor governor(Disk disk, FileCatalogue catalogue, @Value("${capacity.env}") Path env,
            @Value("${capacity.records}") Path records) {
        return new Governor(disk, new MeasurementLog(records.resolve("measurements.jsonl")), catalogue::current,
                env.resolve("governor-rules.yaml"), records);
    }

    @Bean
    DeliveryLog deliveries(@Value("${capacity.records}") Path records) {
        return new DeliveryLog(records.resolve("deliveries.jsonl"));
    }

    @Bean
    Uses uses(FileCatalogue catalogue, DeliveryLog deliveries, Disk disk, Holdings holdings,
            @Value("${capacity.records}") Path records) {
        return new Uses(catalogue::current, deliveries, disk, holdings, records);
    }

    @Bean
    Deletions deletions(Disk disk, Holdings holdings, Uses uses, Governor governor,
            @Value("${capacity.records}") Path records) {
        return new Deletions(disk, holdings, uses, governor, records);
    }

    @Bean
    Nights nights(Composer composer, FileCatalogue catalogue, Disk disk, DeliveryLog deliveries, Governor governor,
            @Value("${capacity.records}") Path records) {
        return new Nights(composer, catalogue::current, disk, deliveries, governor, records);
    }
}

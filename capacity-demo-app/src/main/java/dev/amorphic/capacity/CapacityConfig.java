package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.delivery.Storage;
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

    /** The disk, of the size the catalogue says it is. */
    @Bean
    Disk disk(@Value("${capacity.records}") Path records, FileCatalogue catalogue) {
        return disk(records, storage(catalogue, Store.DISK).size());
    }

    Disk disk(Path records, long size) {
        Disk disk = new Disk(records.resolve("disk"), size);
        OldExports.on(disk);
        return disk;
    }

    @Bean
    Store store(Disk disk, FileCatalogue catalogue, @Value("${capacity.records}") Path records) {
        Storage slower = storage(catalogue, Store.SLOWER);
        return new Store(disk, new Disk(records.resolve("slower-storage"), slower.size()), slower, records);
    }

    private static Storage storage(FileCatalogue catalogue, Address location) {
        return catalogue.current().entries().stream().filter(e -> e.address().equals(location)
                && e.aspects().containsKey("storage")).findFirst().map(e -> Storage.read(e.aspects().get("storage").body()))
                .orElseThrow(() -> new IllegalStateException("the catalogue doesn't say what " + location + " is as storage"));
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    @Bean
    Composer composer(FileCatalogue catalogue, Store store, Instance self, Executor background,
            @Value("${capacity.records}") Path records) {
        return new Composer(Recipes.among(() -> catalogue.current().catalogue().outcomes()),
                new Steps(self, store, new Shops()), background, new TopologyLog(records.resolve("topology.jsonl")),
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
    Uses uses(FileCatalogue catalogue, DeliveryLog deliveries, Store store, Holdings holdings,
            @Value("${capacity.records}") Path records) {
        return new Uses(catalogue::current, deliveries, store, holdings, records);
    }

    @Bean
    Deletions deletions(Store store, Holdings holdings, Uses uses, Governor governor,
            @Value("${capacity.records}") Path records) {
        return new Deletions(store, holdings, uses, governor, records);
    }

    @Bean
    MoveSteps moveSteps(Instance self, Store store, Governor governor) {
        return new MoveSteps(self, store, () -> governor.now().orElseThrow().night());
    }

    @Bean
    Moves moves(Holdings holdings, Store store, Governor governor, FileCatalogue catalogue, MoveSteps moveSteps,
            Instance self, Executor background, @Value("${capacity.records}") Path records) {
        return new Moves(holdings, store, governor, catalogue::current, moveSteps, self, background,
                new TopologyLog(records.resolve("moves-topology.jsonl")));
    }

    @Bean
    Standing standing(Holdings holdings, Governor governor, Disk disk, Uses uses,
            @Value("${capacity.records}") Path records) {
        return new Standing(holdings, governor, disk, uses, records);
    }

    @Bean
    Proposals proposals(Holdings holdings, Governor governor, Store store, Deletions deletions, Moves moves,
            Standing standing, @Value("${capacity.records}") Path records) {
        return new Proposals(holdings, governor, store, deletions, moves, standing, records);
    }

    @Bean
    Nights nights(Composer composer, FileCatalogue catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Proposals proposals, @Value("${capacity.records}") Path records) {
        return new Nights(composer, catalogue::current, store, deliveries, governor, proposals::afterNight, records);
    }

    /** Nights after which nothing is done that nobody asked for. */
    Nights nights(Composer composer, FileCatalogue catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Path records) {
        return new Nights(composer, catalogue::current, store, deliveries, governor, () -> {}, records);
    }
}

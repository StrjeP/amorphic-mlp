package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.delivery.Storage;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.measure.MeasurementLog;
import dev.amorphic.topology.TopologyLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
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
    FileCatalogue catalogue(@Value("${capacity.env}") Path env, @Value("${capacity.records}") Path records)
            throws IOException {
        return new FileCatalogue(copied(env, records), CATALOGUE).writers(Set.of(Proposals.GOVERNOR))
                .start(Duration.ofSeconds(1));
    }

    /** The run's own copy of the catalogue, made on first start: what people answer and buy is added to it. */
    private static Path copied(Path env, Path records) throws IOException {
        Path copy = records.resolve("catalogue.yaml");
        if (!Files.exists(copy)) {
            Files.createDirectories(records.resolve("schemas"));
            try (Stream<Path> schemas = Files.list(env.resolve("schemas"))) {
                for (Path schema : schemas.toList()) {
                    Files.copy(schema, records.resolve("schemas").resolve(schema.getFileName()),
                            StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.copy(env.resolve("catalogue.yaml"), copy);
        }
        return copy;
    }

    /** The disk, of the size the catalogue says it is. */
    @Bean
    Disk disk(@Value("${capacity.records}") Path records, FileCatalogue catalogue) {
        return disk(records, storage(catalogue, Store.DISK).size());
    }

    Disk disk(Path records, long size) {
        Disk disk = new Disk(records.resolve("disk"), size);
        if (!Files.exists(records.resolve("nights.jsonl"))) {
            OldExports.on(disk); // it was there before the first night, and may have moved since
        }
        return disk;
    }

    @Bean
    Store store(Disk disk, FileCatalogue catalogue, @Value("${capacity.records}") Path records) {
        Storage slower = storage(catalogue, Store.SLOWER);
        return new Store(disk, new Disk(records.resolve("slower-storage"), slower.size()), slower, records);
    }

    private static Storage storage(FileCatalogue catalogue, Address location) {
        return storage(catalogue.current(), location);
    }

    /** What {@code location} is as storage, as the catalogue has it. */
    static Storage storage(CatalogueCopy catalogue, Address location) {
        return catalogue.entries().stream().filter(e -> e.address().equals(location)
                && e.aspects().containsKey("storage")).findFirst().map(e -> Storage.read(e.aspects().get("storage").body()))
                .orElseThrow(() -> new IllegalStateException("the catalogue doesn't say what " + location + " is as storage"));
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    @Bean
    Composer composer(FileCatalogue catalogue, Store store, Instance self, Executor background, Memory memory,
            @Value("${capacity.job}") Path job, @Value("${capacity.records}") Path records) {
        return new Composer(Recipes.among(() -> catalogue.current().catalogue().outcomes()),
                new Steps(self, store, new Shops(), new Job(job), memory::limitAt), background, new TopologyLog(records.resolve("topology.jsonl")),
                InstanceRef.of(self), Clock.systemUTC());
    }

    /** Every measurement, of the disk and of memory. */
    @Bean
    MeasurementLog measurements(@Value("${capacity.records}") Path records) {
        return new MeasurementLog(records.resolve("measurements.jsonl"));
    }

    @Bean
    Memory memory(FileCatalogue catalogue, MeasurementLog measurements, Store store, @Value("${capacity.env}") Path env,
            @Value("${capacity.records}") Path records) {
        return new Memory(catalogue::current, measurements, store, env.resolve("governor-rules.yaml"), records);
    }

    @Bean
    Programs programs(FileCatalogue catalogue, Memory memory, @Value("${capacity.records}") Path records) {
        return new Programs(catalogue, memory, records);
    }

    @Bean
    Holdings holdings(Disk disk, FileCatalogue catalogue, @Value("${capacity.records}") Path records) {
        return new Holdings(disk, catalogue::current, records);
    }

    @Bean
    Governor governor(Disk disk, FileCatalogue catalogue, MeasurementLog measurements, @Value("${capacity.env}") Path env,
            @Value("${capacity.records}") Path records) {
        return new Governor(disk, measurements, catalogue::current,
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
    Ahead ahead(Holdings holdings, Governor governor, Disk disk, Uses uses) {
        return new Ahead(holdings, governor, disk, uses);
    }

    @Bean
    Standing standing(Holdings holdings, Governor governor, Ahead ahead, @Value("${capacity.records}") Path records) {
        return new Standing(holdings, governor, ahead, records);
    }

    @Bean
    Proposals proposals(Holdings holdings, Governor governor, Store store, Deletions deletions, Moves moves,
            Standing standing, Ahead ahead, FileCatalogue catalogue, @Value("${capacity.records}") Path records) {
        return new Proposals(holdings, governor, store, deletions, moves, standing, ahead, catalogue, records);
    }

    @Bean
    Nights nights(Composer composer, FileCatalogue catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Programs programs, Proposals proposals, @Value("${capacity.records}") Path records) {
        return new Nights(composer, catalogue::current, store, deliveries, governor, programs, proposals::afterNight, records);
    }

    /** Nights after which nothing is done that nobody asked for. */
    Nights nights(Composer composer, FileCatalogue catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Programs programs, Path records) {
        return new Nights(composer, catalogue::current, store, deliveries, governor, programs, () -> {}, records);
    }
}

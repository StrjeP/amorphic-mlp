package dev.amorphic.capacity;

import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.measure.MeasurementLog;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/** The app's parts wired as the app wires them, on a disk of their own. */
abstract class Wired {

    @TempDir
    Path records;

    final CapacityConfig config = new CapacityConfig();
    final Path job = Path.of(System.getProperty("capacity.job"));
    final Path env = Path.of(System.getProperty("capacity.env"));

    FileCatalogue catalogue;
    Disk disk;
    Nights nights;
    Governor governor;
    Holdings holdings;
    Uses uses;
    Deletions deletions;
    Store store;
    Proposals proposals;
    Standing standing;
    Ahead ahead;
    MoveSteps steps;
    Moves moves;
    Memory memory;
    Programs programs;

    @BeforeEach
    void start() throws IOException {
        catalogue = config.catalogue(env, records);
        disk = config.disk(records, 40_000_000);
        store = config.store(disk, catalogue, records);
        MeasurementLog measurements = config.measurements(records);
        memory = config.memory(catalogue, measurements, store, env, records);
        programs = config.programs(catalogue, memory, records);
        Instance self = config.self("test-app");
        Composer composer = config.composer(catalogue, store, self, Runnable::run, memory, job, records);
        DeliveryLog deliveries = config.deliveries(records);
        governor = config.governor(disk, catalogue, measurements, env, records);
        holdings = config.holdings(disk, catalogue, records);
        uses = config.uses(catalogue, deliveries, store, holdings, records);
        deletions = config.deletions(store, holdings, uses, governor, records);
        steps = config.moveSteps(self, store, governor);
        moves = config.moves(holdings, store, governor, catalogue, steps, self, Runnable::run, records);
        ahead = config.ahead(holdings, governor, disk, uses);
        standing = config.standing(holdings, governor, ahead, records);
        proposals = config.proposals(holdings, governor, store, deletions, moves, standing, ahead, catalogue, records);
        nights = config.nights(composer, catalogue, store, deliveries, governor, programs, proposals, records);
    }

    @AfterEach
    void close() {
        catalogue.close();
    }
}

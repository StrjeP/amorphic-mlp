package dev.amorphic.capacity;

import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.delivery.DeliveryLog;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/** The app's parts wired as the app wires them, on a disk of their own. */
abstract class Wired {

    @TempDir
    Path records;

    final CapacityConfig config = new CapacityConfig();
    final Path env = Path.of(System.getProperty("capacity.env"));
    final FileCatalogue catalogue = config.catalogue(env);

    Disk disk;
    Nights nights;
    Governor governor;
    Holdings holdings;
    Uses uses;
    Deletions deletions;
    Store store;
    Proposals proposals;
    Standing standing;
    MoveSteps steps;
    Moves moves;

    @BeforeEach
    void start() {
        disk = config.disk(records, 40_000_000);
        store = config.store(disk, catalogue, records);
        Instance self = config.self("test-app");
        Composer composer = config.composer(catalogue, store, self, Runnable::run, records);
        DeliveryLog deliveries = config.deliveries(records);
        governor = config.governor(disk, catalogue, env, records);
        holdings = config.holdings(disk, catalogue);
        uses = config.uses(catalogue, deliveries, store, holdings, records);
        deletions = config.deletions(store, holdings, uses, governor, records);
        steps = config.moveSteps(self, store, governor);
        moves = config.moves(holdings, store, governor, catalogue, steps, self, Runnable::run, records);
        standing = config.standing(holdings, governor, disk, uses, records);
        proposals = config.proposals(holdings, governor, store, deletions, moves, standing, records);
        nights = config.nights(composer, catalogue, store, deliveries, governor, proposals, records);
    }

    @AfterEach
    void close() {
        catalogue.close();
    }
}

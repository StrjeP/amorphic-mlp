package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.delivery.Reads;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Room made by deleting what needn't be kept, once nothing uses it and its owner says so (slice 3). */
class DeletingTest {

    private static final Address COPIES = Address.parse("pkg:dataset/working-copies");
    private static final Address ORDERS = Address.parse("pkg:dataset/orders");
    private static final LocalDate WARNED = LocalDate.of(2026, 12, 3);

    @TempDir
    Path records;

    private final CapacityConfig config = new CapacityConfig();
    private final Path env = Path.of(System.getProperty("capacity.env"));
    private final FileCatalogue catalogue = config.catalogue(env);

    private Disk disk;
    private Nights nights;
    private Governor governor;
    private Holdings holdings;
    private Uses uses;
    private Deletions deletions;

    @BeforeEach
    void start() {
        disk = config.disk(records, 40_000_000);
        Instance self = config.self("test-app");
        Composer composer = config.composer(catalogue, disk, self, Runnable::run, records);
        DeliveryLog deliveries = config.deliveries(records);
        governor = config.governor(disk, catalogue, env, records);
        nights = config.nights(composer, catalogue, disk, deliveries, governor, records);
        holdings = config.holdings(disk, catalogue);
        uses = config.uses(catalogue, deliveries, disk, holdings, records);
        deletions = config.deletions(disk, holdings, uses, governor, records);
    }

    @AfterEach
    void close() {
        catalogue.close();
    }

    private Deletions.Proposal proposed() {
        assertThat(deletions.proposals()).hasSize(1);
        return deletions.proposals().get(0);
    }

    @Test
    void nothingIsProposedWhileThereIsTimeHoweverOldTheCopies() {
        nights.until(WARNED.minusDays(1));

        assertThat(holdings.deletable(COPIES, WARNED.minusDays(1))).isNotEmpty();
        assertThat(deletions.proposals()).isEmpty();
    }

    @Test
    void itMakesTheRoomItPromisedAndTheForecastMovesOutAndComesTrue() {
        nights.until(WARNED);
        Deletions.Proposal p = proposed();
        assertThat(p.id()).isEqualTo("delete-working-copies-to-2026-11-26");
        assertThat(p.owner()).isEqualTo("reporting");
        assertThat(p.items()).hasSize(57).first().isEqualTo("2026-10-01");
        long used = disk.usage().used();

        Deletions.Decision d = deletions.approve(p.id(), "you", "reporting");

        assertThat(d.made()).isEqualTo(d.promised()).isEqualTo(p.bytes()).isEqualTo(used - disk.usage().used());
        assertThat(d.fullOnBefore()).isEqualTo("2026-12-24");
        assertThat(d.fullOnAfter()).isEqualTo(p.fullOn()).isAfter("2027-01-20");
        assertThat(governor.now().orElseThrow().state()).isEqualTo(Governor.State.FINE);
        assertThat(deletions.proposals()).isEmpty();
        assertThat(disk.items().stream().filter(i -> i.folder().equals("working-copies"))).hasSize(7);
        assertThat(disk.items().stream().filter(i -> i.folder().equals("orders"))).hasSize(64);

        List<Nights.Night> after = nights.until(LocalDate.of(2027, 1, 10));
        assertThat(after).allMatch(Nights.Night::met); // Christmas morning among them
        assertThat(governor.now().orElseThrow().fullOn()).isBetween(d.fullOnAfter().minusDays(1), d.fullOnAfter().plusDays(1));
    }

    @Test
    void aReservedNightIsSparedAndGoesOnceReleased() {
        nights.until(WARNED);
        uses.reserve(COPIES, "2026-11-10", "you", "still checking it");

        Deletions.Proposal p = proposed();
        assertThat(p.items()).hasSize(56).doesNotContain("2026-11-10");
        assertThat(p.spared()).containsExactly(new Uses.Use("2026-11-10", "you", "still checking it"));
        deletions.approve(p.id(), "you", "reporting");
        assertThat(deletions.find(COPIES, "2026-11-10").files()).hasSize(3);

        uses.release(COPIES, "2026-11-10", "you");
        assertThat(uses.of(COPIES, holdings.deletable(COPIES, WARNED), WARNED)).isEmpty();
    }

    @Test
    void whatIsReservedAfterItWasProposedIsSparedToo() {
        nights.until(WARNED);
        String id = proposed().id();
        uses.reserve(COPIES, "2026-10-05", "finance", "a question about that Monday");

        Deletions.Decision d = deletions.approve(id, "you", "reporting");

        assertThat(d.items()).isEqualTo(56);
        assertThat(d.spared()).extracting(Uses.Use::item).containsExactly("2026-10-05");
        assertThat(deletions.find(COPIES, "2026-10-05").gone()).isNull();
    }

    @Test
    void whatIsReleasedAfterItWasProposedWaitsForTheNextProposalSoNoMoreGoesThanWasShown() {
        nights.until(WARNED);
        uses.reserve(COPIES, "2026-11-10", "you", "still checking it");
        String id = proposed().id();
        uses.release(COPIES, "2026-11-10", "you");

        assertThat(deletions.approve(id, "you", "reporting").items()).isEqualTo(56);

        assertThat(deletions.find(COPIES, "2026-11-10").gone()).isNull();
    }

    @Test
    void onlyTheOwnerApprovesAndOnlyWhatIsProposedNow() {
        nights.until(WARNED);
        String id = proposed().id();
        long used = disk.usage().used();

        assertThatThrownBy(() -> deletions.approve(id, "you", "intake")).hasMessageContaining("belong to reporting");
        nights.run();
        assertThatThrownBy(() -> deletions.approve(id, "you", "reporting")).hasMessageContaining("is proposed now");

        assertThat(disk.usage().used()).isGreaterThan(used);
        assertThat(deletions.decisions()).isEmpty();
    }

    @Test
    void whatIsDeletedSaysWhatBecameOfItAndComesBackTheSameFromTheOrders() {
        nights.until(WARNED);
        Disk.Item first = holdings.deletable(COPIES, WARNED).get(0);
        String hash = deletions.hash(first);
        List<String> files = disk.files(first);
        deletions.approve(proposed().id(), "you", "reporting");

        Deletions.Found found = deletions.find(COPIES, "2026-10-01");
        assertThat(found.files()).isEmpty();
        assertThat(found.sourceKept()).isTrue();
        assertThat(found.gone().hash()).isEqualTo(hash);
        assertThat(found.gone().by()).isEqualTo("you");
        assertThat(found.gone().as()).isEqualTo("reporting");
        assertThat(found.gone().rebuild()).containsExactly("pkg:dataset/orders");
        assertThatThrownBy(() -> deletions.find(COPIES, "2020-01-01")).hasMessageContaining("never been any");

        // The same steps on the same orders, on a disk of its own: the claim that it can be made again.
        Path again = records.resolve("again");
        Disk other = new Disk(again.resolve("disk"), 40_000_000);
        FileCatalogue same = catalogue;
        Composer composer = config.composer(same, other, config.self("again"), Runnable::run, again);
        disk.list("orders/2026-10-01").forEach(f -> other.write(f, disk.read(f)));
        config.nights(composer, same, other, config.deliveries(again), config.governor(other, same, env, again), again).run();
        assertThat(files).allSatisfy(f -> assertThat(Files.exists(again.resolve("disk").resolve(f))).isTrue());
        assertThat(new Deletions(other, holdings, uses, governor, again).hash(first)).isEqualTo(hash);
    }

    @Test
    void ordersAreInUseWhileCopiesMadeFromThemAreKept() {
        nights.until(LocalDate.of(2026, 10, 2));
        List<Disk.Item> orders = disk.items().stream().filter(i -> i.folder().equals("orders")).toList();

        assertThat(uses.of(ORDERS, orders, LocalDate.of(2040, 1, 1))).extracting(Uses.Use::by)
                .containsExactly("pkg:dataset/working-copies", "pkg:dataset/working-copies");
    }

    @Test
    void theReportPeopleAreShownIsInUse() {
        nights.until(LocalDate.of(2026, 10, 2));
        List<Disk.Item> reports = disk.items().stream().filter(i -> i.folder().equals("daily-sales-report")).toList();

        assertThat(uses.of(Address.parse("pkg:dataset/daily-sales-report"), reports, LocalDate.of(2040, 1, 1)))
                .containsExactly(new Uses.Use("2026-10-02", "pkg:location", "it is what people are shown"));
        assertThat(uses.known(Address.parse("pkg:dataset/daily-sales-report"))).isFalse(); // so it's never proposed
    }

    @Test
    void theReportsRunsReadNothingTheyDoNotDeclare() {
        nights.until(LocalDate.of(2026, 10, 2));
        Set<String> read = new TreeSet<>();
        disk.onRead(read::add);

        LocalDate night = nights.run().night();

        List<Reads> declared = catalogue.current().entries().stream().filter(e -> e.aspects().containsKey("reads"))
                .flatMap(e -> Reads.read(e.aspects().get("reads").body()).stream()).toList();
        assertThat(read).isNotEmpty().filteredOn(f -> !f.startsWith("daily-sales-report/")) // it hashes what it wrote
                .allSatisfy(f -> {
                    String[] ref = f.split("/");
                    assertThat(ref[1]).isEqualTo(night.toString());
                    assertThat(declared).anyMatch(r -> r.dataset().name().equals(ref[0]));
                });
    }

    @Test
    void aDiskAlreadyFullIsPutRightAndTheNextNightArrives() {
        nights.until(LocalDate.of(2027, 1, 2));
        assertThat(governor.now().orElseThrow().state()).isEqualTo(Governor.State.FULL);

        Deletions.Decision d = deletions.approve(proposed().id(), "you", "reporting");

        assertThat(d.fullOnBefore()).isNull();
        assertThat(governor.now().orElseThrow().state()).isEqualTo(Governor.State.FINE);
        assertThat(governor.now().orElseThrow().perNight()).isBetween(400_000L, 430_000L); // not the nights it was full
        assertThat(nights.run().met()).isTrue();
    }
}

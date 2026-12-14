package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.delivery.Reads;
import dev.amorphic.measure.MeasurementLog;
import dev.amorphic.delivery.Retention.Allows;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** Room made by deleting what needn't be kept, once nothing uses it and its owner says so (slice 3). */
class DeletingTest extends Wired {

    private static final Address COPIES = Address.parse("pkg:dataset/working-copies");
    private static final Address ORDERS = Address.parse("pkg:dataset/orders");
    private static final LocalDate WARNED = LocalDate.of(2026, 12, 3);

    private Proposals.Proposal proposed() {
        return proposals.now().orElseThrow();
    }

    @Test
    void nothingIsProposedWhileThereIsTimeHoweverOldTheCopies() {
        nights.until(WARNED.minusDays(1));

        assertThat(holdings.allowed(COPIES, WARNED.minusDays(1), Allows.DELETE)).isNotEmpty();
        assertThat(proposals.now()).isEmpty();
    }

    @Test
    void itMakesTheRoomItPromisedAndTheForecastMovesOutAndComesTrue() {
        nights.until(WARNED);
        Proposals.Proposal p = proposed();
        assertThat(p.id()).isEqualTo("delete-working-copies-to-2026-11-26");
        assertThat(p.approver()).isEqualTo("reporting");
        assertThat(p.items()).hasSize(57).first().isEqualTo("2026-10-01");
        long used = disk.usage().used();

        Proposals.Decision d = proposals.approve(p.id(), "you", "reporting", false);

        assertThat(d.made()).isEqualTo(d.promised()).isEqualTo(p.bytes()).isEqualTo(used - disk.usage().used());
        assertThat(d.fullOnBefore()).isEqualTo("2026-12-24");
        assertThat(d.fullOnAfter()).isEqualTo(p.fullOn()).isAfter("2027-01-20");
        assertThat(governor.now().orElseThrow().state()).isEqualTo(Governor.State.FINE);
        assertThat(proposals.now()).isEmpty();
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

        Proposals.Proposal p = proposed();
        assertThat(p.items()).hasSize(56).doesNotContain("2026-11-10");
        assertThat(p.spared()).containsExactly(new Uses.Use("2026-11-10", "you", "still checking it"));
        proposals.approve(p.id(), "you", "reporting", false);
        assertThat(deletions.find(COPIES, "2026-11-10").files()).hasSize(3);

        uses.release(COPIES, "2026-11-10", "you");
        assertThat(uses.of(COPIES, holdings.allowed(COPIES, WARNED, Allows.DELETE), WARNED)).isEmpty();
    }

    @Test
    void whatIsReservedAfterItWasProposedIsSparedToo() {
        nights.until(WARNED);
        String id = proposed().id();
        uses.reserve(COPIES, "2026-10-05", "finance", "a question about that Monday");

        Proposals.Decision d = proposals.approve(id, "you", "reporting", false);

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

        assertThat(proposals.approve(id, "you", "reporting", false).items()).isEqualTo(56);

        assertThat(deletions.find(COPIES, "2026-11-10").gone()).isNull();
    }

    @Test
    void onlyTheOwnerApprovesAndOnlyWhatIsProposedNow() {
        nights.until(WARNED);
        String id = proposed().id();
        long used = disk.usage().used();

        assertThatThrownBy(() -> proposals.approve(id, "you", "intake", false)).hasMessageContaining("belong to reporting");
        nights.run();
        assertThatThrownBy(() -> proposals.approve(id, "you", "reporting", false)).hasMessageContaining("is proposed now");

        assertThat(disk.usage().used()).isGreaterThan(used);
        assertThat(proposals.decisions()).isEmpty();
    }

    @Test
    void whatIsDeletedSaysWhatBecameOfItAndComesBackTheSameFromTheOrders() {
        nights.until(WARNED);
        Disk.Item first = holdings.allowed(COPIES, WARNED, Allows.DELETE).get(0);
        String hash = disk.hash(first);
        List<String> files = disk.files(first);
        proposals.approve(proposed().id(), "you", "reporting", false);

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
        Store elsewhere = config.store(other, same, again);
        MeasurementLog measured = config.measurements(again);
        Memory itsMemory = config.memory(same, measured, elsewhere, env, again);
        Composer composer = config.composer(same, elsewhere, config.self("again"), Runnable::run, itsMemory, job, again);
        disk.list("orders/2026-10-01").forEach(f -> other.write(f, disk.read(f)));
        config.nights(composer, same, elsewhere, config.deliveries(again),
                config.governor(other, same, measured, env, again),
                config.programs(same, itsMemory, again), again).run();
        assertThat(files).allSatisfy(f -> assertThat(Files.exists(again.resolve("disk").resolve(f))).isTrue());
        assertThat(other.hash(first)).isEqualTo(hash);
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

        Proposals.Decision d = proposals.approve(proposed().id(), "you", "reporting", false);

        assertThat(d.fullOnBefore()).isNull();
        assertThat(governor.now().orElseThrow().state()).isEqualTo(Governor.State.FINE);
        assertThat(governor.now().orElseThrow().perNight()).isBetween(400_000L, 430_000L); // not the nights it was full
        assertThat(nights.run().met()).isTrue();
    }
}

package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.measure.MeasurementLog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Left alone, the disk fills, and the report really doesn't arrive (slice 0). */
class FillingUpTest {

    @TempDir
    Path records;

    private FileCatalogue catalogue;

    @org.junit.jupiter.api.BeforeEach
    void open() throws java.io.IOException {
        catalogue = new CapacityConfig().catalogue(Path.of(System.getProperty("capacity.env")), records);
    }

    private Disk disk;
    private Governor governor;

    private Nights nights(long size) {
        disk = new CapacityConfig().disk(records, size);
        Store store = new CapacityConfig().store(disk, catalogue, records);
        Instance self = new CapacityConfig().self("test-app");
        Path env = Path.of(System.getProperty("capacity.env"));
        MeasurementLog measurements = new CapacityConfig().measurements(records);
        Memory memory = new CapacityConfig().memory(catalogue, measurements, store, env, records);
        Composer composer = new CapacityConfig().composer(catalogue, store, self, Runnable::run, memory,
                Path.of(System.getProperty("capacity.job")), records);
        governor = new CapacityConfig().governor(disk, catalogue, measurements, env, records);
        return new CapacityConfig().nights(composer, catalogue, store, new CapacityConfig().deliveries(records), governor,
                new CapacityConfig().programs(catalogue, memory, records), records);
    }

    @org.junit.jupiter.api.AfterEach
    void close() {
        catalogue.close();
    }

    @Test
    void aNightKeepsItsOrdersLeavesThreeWorkingCopiesAndDeliversAReport() {
        Nights.Night night = nights(40_000_000).run();

        assertThat(night.night()).isEqualTo("2026-10-01");
        assertThat(night.met()).isTrue();
        assertThat(night.failure()).isNull();
        assertThat(night.dataset()).isEqualTo("pkg:dataset/daily-sales-report?id=2026-10-01.1");
        assertThat(disk.list("orders/2026-10-01")).hasSize(7); // six shops, one of which sent part of its file again
        assertThat(disk.list("working-copies/2026-10-01")).hasSize(3);
        assertThat(disk.read(night.report()).lines()).hasSize(6).first().isEqualTo("day,region,orders,sales");
    }

    @Test
    void theReportCountsAnOrderSentTwiceOnce() {
        Nights.Night night = nights(40_000_000).run();

        long sent = new Shops().sent(night.night()).values().stream().mapToLong(f -> f.lines().count() - 1).sum();
        long counted = disk.read(night.report()).lines().skip(1).mapToLong(r -> Long.parseLong(r.split(",")[2])).sum();
        assertThat(counted).isEqualTo(sent - 60);
    }

    @Test
    void whenTheDiskIsFullTheReportDoesNotArriveAndNothingPassesItsSize() {
        Nights nights = nights(6_000_000); // room for two nights beside the old exports

        List<Nights.Night> ran = nights.until(LocalDate.of(2026, 10, 4));

        assertThat(ran).extracting(Nights.Night::met).containsExactly(true, true, false, false);
        Nights.Night failed = ran.get(2);
        assertThat(failed.failure()).contains("the disk is full");
        assertThat(failed.report()).isNull();
        assertThat(failed.why()).containsExactly("nothing by 07:00: given up");
        assertThat(disk.usage().used()).isLessThanOrEqualTo(6_000_000);
    }

    @Test
    void leftAloneTheFortyMegabyteDiskFillsJustAfterChristmas() {
        List<Nights.Night> ran = nights(40_000_000).until(LocalDate.of(2026, 12, 31));

        LocalDate failed = ran.stream().filter(n -> !n.met()).findFirst().orElseThrow().night();
        assertThat(failed).isBetween("2026-12-24", "2026-12-29");
    }

    @Test
    void theGovernorNamesTheNightThreeWeeksAheadAndIsRightToWithinADay() {
        List<Nights.Night> ran = nights(40_000_000).until(LocalDate.of(2026, 12, 31));

        LocalDate failed = ran.stream().filter(n -> !n.met()).findFirst().orElseThrow().night();
        List<Governor.Outlook> warned = governor.outlooks().stream()
                .filter(o -> o.state() == Governor.State.FILLING).toList();
        assertThat(warned.get(0).nights()).isEqualTo(21);
        assertThat(warned.get(0).night()).isBetween(failed.minusDays(22), failed.minusDays(20));
        assertThat(warned).allSatisfy(o -> assertThat(o.fullOn()).isBetween(failed.minusDays(1), failed.plusDays(1)));
        assertThat(warned.get(0).hurts()).singleElement().satisfies(h -> {
            assertThat(h.outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.0");
            assertThat(h.due()).isEqualTo("07:00");
        });
        assertThat(governor.outlooks()).filteredOn(o -> o.night().isBefore(warned.get(0).night()))
                .allSatisfy(o -> assertThat(o.state()).isIn(Governor.State.TOO_SOON, Governor.State.FINE));
    }

    @Test
    void theGovernorSaysWhenItIsTooSoonToTellAndWhenTheDiskIsAlreadyFull() {
        Nights nights = nights(8_000_000);
        assertThat(governor.says()).isEmpty();

        nights.until(LocalDate.of(2026, 10, 6));
        assertThat(governor.says().orElseThrow().now().state()).isEqualTo(Governor.State.TOO_SOON);
        assertThat(governor.says().orElseThrow().ahead()).isEmpty();

        nights.run();
        Governor.Says filling = governor.says().orElseThrow();
        assertThat(filling.now().state()).isEqualTo(Governor.State.FILLING);
        assertThat(filling.since()).isEqualTo(filling.now().night());

        Nights.Night full = nights.run();
        Governor.Says says = governor.says().orElseThrow();
        assertThat(full.met()).isFalse();
        assertThat(full.night()).isEqualTo(filling.now().fullOn());
        assertThat(says.now().state()).isEqualTo(Governor.State.FULL);
        assertThat(says.since()).isEqualTo(filling.now().night()); // it had been saying so since the night before
        assertThat(says.said()).isEqualTo(full.night());
    }

    private static Holdings.Kind kind(Holdings.View view, String name) {
        return view.kinds().stream().filter(k -> k.dataset().equals("pkg:dataset/" + name)).findFirst().orElseThrow();
    }

    @Test
    void eachKindOfDataSaysWhatMayBeDoneWithIt() {
        nights(40_000_000).until(LocalDate.of(2026, 12, 3));
        Holdings.View view = new CapacityConfig().holdings(disk, catalogue, records).view(LocalDate.of(2026, 12, 3));

        Holdings.Kind copies = kind(view, "working-copies");
        assertThat(copies.owner()).isEqualTo("reporting");
        assertThat(copies.stay().items()).isEqualTo(7); // a week of them is kept
        assertThat(copies.delete().items()).isEqualTo(57);
        Holdings.Kind orders = kind(view, "orders");
        assertThat(orders.stay()).isEqualTo(orders.all()); // none is ninety days old
        assertThat(kind(view, "daily-sales-report").stay().items()).isEqualTo(64);
        assertThat(view.kinds().stream().mapToLong(k -> k.all().bytes()).sum()).isEqualTo(disk.usage().used());

        Holdings.Kind later = kind(new CapacityConfig().holdings(disk, catalogue, records).view(LocalDate.of(2026, 12, 30)), "orders");
        assertThat(later.move().items()).isEqualTo(1); // the first night's, ninety days on
        assertThat(later.delete().items()).isZero();
    }

    @Test
    void whatNobodyHasDescribedStaysAndSomebodyIsAsked() {
        nights(40_000_000).run();
        Holdings.Kind old = kind(new CapacityConfig().holdings(disk, catalogue, records).view(LocalDate.of(2030, 1, 1)), "exports-old");

        assertThat(old.ask()).isTrue();
        assertThat(old.owner()).isNull();
        assertThat(old.retention()).isNull();
        assertThat(old.stay()).isEqualTo(old.all());
    }

    @Test
    void fromLateJanuaryThreeTimesAsManyShopsSendOrders() {
        Shops shops = new Shops();

        assertThat(shops.sent(LocalDate.of(2027, 1, 24))).hasSize(7);
        assertThat(shops.sent(LocalDate.of(2027, 1, 25))).hasSize(19);
        assertThat(shops.sent(LocalDate.of(2027, 1, 25))).isEqualTo(shops.sent(LocalDate.of(2027, 1, 25)));
        // Each order's number starts with three letters of its shop: no two shops may share them.
        assertThat(shops.sent(LocalDate.of(2027, 1, 25)).keySet().stream().filter(f -> !f.contains("resent"))
                .map(f -> f.substring(0, 3))).doesNotHaveDuplicates();
    }

    @Test
    void nightsGoOnFromWhereTheyStoppedAfterARestart() {
        nights(40_000_000).until(LocalDate.of(2026, 10, 2));

        Nights again = nights(40_000_000);

        assertThat(again.next()).isEqualTo("2026-10-03");
        assertThatThrownBy(() -> again.until(LocalDate.of(2026, 10, 2))).hasMessageContaining("has been");
    }

    @Test
    void aWriteThatDoesNotFitWritesNothingAndReplacingCountsOnlyTheDifference() throws Exception {
        Disk small = new Disk(records.resolve("small"), 10);
        small.write("a/one", "12345678");

        assertThatThrownBy(() -> small.write("b/two", "123")).isInstanceOf(Disk.Full.class);
        small.write("a/one", "1234567890");

        assertThat(small.usage().free()).isZero();
        try (Stream<Path> files = Files.walk(records.resolve("small"))) {
            assertThat(files.filter(Files::isRegularFile)).hasSize(1);
        }
        assertThatThrownBy(() -> small.write("../out", "1")).hasMessageContaining("isn't on the disk");
    }
}

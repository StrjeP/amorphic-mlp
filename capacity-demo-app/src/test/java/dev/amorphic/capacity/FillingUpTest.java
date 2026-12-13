package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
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

    private final FileCatalogue catalogue = new CapacityConfig().catalogue(Path.of(System.getProperty("capacity.env")));

    private Disk disk;

    private Nights nights(long size) {
        disk = new CapacityConfig().disk(records, size);
        Instance self = new CapacityConfig().self("test-app");
        Composer composer = new CapacityConfig().composer(catalogue, disk, self, Runnable::run, records);
        return new CapacityConfig().nights(composer, catalogue, disk, records);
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

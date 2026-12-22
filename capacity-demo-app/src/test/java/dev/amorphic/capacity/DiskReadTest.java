package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DiskReadTest {

    private static final String REPORT = "customer-spend/2026-12-12/abc.csv";

    /** The version on trial writes the same report to the same place while the one that serves is being hashed. */
    @Test
    void aReportWrittenAgainIsNeverReadHalfWritten(@TempDir Path dir) throws Exception {
        Disk disk = new Disk(dir, 1_000_000);
        String whole = "customer,spend\n" + "C-1,10.00\n".repeat(500);
        disk.write(REPORT, whole);

        CompletableFuture<Void> again = CompletableFuture.runAsync(
                () -> IntStream.range(0, 2_000).forEach(i -> disk.write(REPORT, whole)));
        do {
            assertThat(disk.read(REPORT)).hasSize(whole.length());
        } while (!again.isDone());
        again.get();

        assertThat(disk.read(REPORT)).isEqualTo(whole);
    }
}

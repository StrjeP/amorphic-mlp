package dev.amorphic.pipeline.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatasetStoreTest {

    private static final String REPORT = "reports/daily-sales/2026-12-12/abc.csv";

    @TempDir
    Path dir;

    /**
     * The recipe on trial writes the same report to the same place while live's is being hashed: whoever reads it must
     * find all of it, never a file emptied to be written again.
     */
    @Test
    void aReportWrittenAgainIsNeverSeenHalfWritten() throws Exception {
        DatasetStore store = new DatasetStore(dir.resolve("landing"), dir.resolve("store"));
        Table table = Table.of(List.of("region", "sales"),
                IntStream.range(0, 500).mapToObj(i -> List.of("region-" + i, "10.00")).toList());
        byte[] whole = table.text().getBytes(StandardCharsets.UTF_8);
        store.write(REPORT, table);

        CompletableFuture<Void> again = CompletableFuture.runAsync(
                () -> IntStream.range(0, 2_000).forEach(i -> store.write(REPORT, table)));
        do {
            assertThat(store.bytes(REPORT)).hasSize(whole.length);
        } while (!again.isDone());
        again.get();

        assertThat(store.bytes(REPORT)).isEqualTo(whole);
        try (Stream<Path> left = Files.list(dir.resolve("store").resolve(REPORT).getParent())) {
            assertThat(left).as("nothing left over beside it").hasSize(1);
        }
    }
}

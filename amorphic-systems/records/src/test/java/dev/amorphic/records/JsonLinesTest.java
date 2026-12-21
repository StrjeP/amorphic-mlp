package dev.amorphic.records;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A kitchen's order book: each order written down as it comes in, and read back the next morning. */
class JsonLinesTest {

    record Order(LocalDate day, Instant at, String dish, int covers) {}

    @TempDir
    Path dir;

    @Test
    void aBookNotYetStartedHoldsNothing() {
        assertThat(new JsonLines<>(dir.resolve("orders.jsonl"), Order.class).all()).isEmpty();
    }

    @Test
    void ordersAreReadBackInTheOrderTheyCame() {
        Path file = dir.resolve("kitchen/orders.jsonl");
        var book = new JsonLines<>(file, Order.class);
        var soup = new Order(LocalDate.of(2026, 12, 21), Instant.parse("2026-12-21T12:05:00Z"), "soup", 2);
        var pie = new Order(LocalDate.of(2026, 12, 21), Instant.parse("2026-12-21T12:09:30Z"), "pie", 4);
        book.add(soup);
        book.add(pie);

        assertThat(book.all()).containsExactly(soup, pie);
        assertThat(new JsonLines<>(file, Order.class).all()).containsExactly(soup, pie);
    }

    @Test
    void datesAreWrittenAsText() throws Exception {
        Path file = dir.resolve("orders.jsonl");
        new JsonLines<>(file, Order.class)
                .add(new Order(LocalDate.of(2026, 12, 21), Instant.parse("2026-12-21T12:05:00Z"), "soup", 2));

        assertThat(Files.readString(file)).isEqualTo(
                "{\"day\":\"2026-12-21\",\"at\":\"2026-12-21T12:05:00Z\",\"dish\":\"soup\",\"covers\":2}\n");
    }

    @Test
    void aLineThatCantBeReadIsNamedNotSkipped() throws Exception {
        Path file = dir.resolve("orders.jsonl");
        Files.writeString(file, "{\"dish\":\"soup\",\"covers\":2}\n\n{\"dish\":\"pie\",\"covers\":\n");

        assertThatThrownBy(() -> new JsonLines<>(file, Order.class))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("line 3 of " + file);
    }

    @Test
    void emptyLinesHoldNoOrder() throws Exception {
        Path file = dir.resolve("orders.jsonl");
        Files.writeString(file, "{\"dish\":\"soup\",\"covers\":2}\n\n");

        assertThat(new JsonLines<>(file, Order.class).all()).extracting(Order::dish).containsExactly("soup");
    }

    @Test
    void twoCooksWritingOneBookEachReadItAfresh() {
        Path file = dir.resolve("orders.jsonl");
        JsonLines.append(file, new Order(LocalDate.of(2026, 12, 21), null, "soup", 2));
        JsonLines.append(file, new Order(LocalDate.of(2026, 12, 21), null, "pie", 4));

        assertThat(new JsonLines<>(file, Order.class).all()).extracting(Order::dish).containsExactly("soup", "pie");
    }
}

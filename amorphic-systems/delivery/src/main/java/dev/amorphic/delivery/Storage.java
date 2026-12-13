package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;

/**
 * A location as storage, from its {@code storage} aspect: how many bytes it holds, how long a reader waits before each
 * file comes, and what a megabyte (a million bytes) costs each month.
 */
public record Storage(long size, Duration delay, BigDecimal price, String currency) {

    private static final BigDecimal MEGABYTE = BigDecimal.valueOf(1_000_000);

    public Storage {
        if (size <= 0 || delay.isNegative() || price.signum() < 0) {
            throw new IllegalArgumentException("storage has a size, and neither its delay nor its price is below nothing");
        }
    }

    /** What {@code bytes} cost here each month. */
    public BigDecimal monthly(long bytes) {
        return BigDecimal.valueOf(bytes).multiply(price).divide(MEGABYTE).stripTrailingZeros();
    }

    /** Reads an aspect's body. */
    public static Storage read(JsonNode n) {
        return new Storage(n.path("size").asLong(), Duration.parse(n.path("delay").asText()),
                n.path("price").path("amount").decimalValue(), n.path("price").path("currency").asText());
    }
}

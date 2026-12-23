package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/**
 * A location as storage, from its {@code storage} aspect: how many bytes it holds, how long a reader waits before each
 * file comes, and what a megabyte (a million bytes) costs each month.
 *
 * @param step how many bytes more can be had at a time, or null where its size is what it is
 */
public record Storage(long size, Long step, Duration delay, BigDecimal price, String currency) {

    private static final BigDecimal MEGABYTE = BigDecimal.valueOf(1_000_000);

    public Storage {
        if (size <= 0 || (step != null && step <= 0) || delay.isNegative() || price.signum() < 0) {
            throw new IllegalArgumentException("storage has a size, and neither its delay nor its price is below nothing");
        }
    }

    /** The smallest size of this storage that holds {@code bytes}, or nothing if it can't be had that large. */
    public Optional<Storage> holding(long bytes) {
        if (bytes <= size) {
            return Optional.of(this);
        }
        return step == null ? Optional.empty()
                : Optional.of(new Storage(size + Math.ceilDiv(bytes - size, step) * step, step, delay, price, currency));
    }

    /** What all of it costs each month, however full it is. */
    public BigDecimal monthly() {
        return monthly(size);
    }

    /** The aspect's body. */
    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode().put("size", size);
        if (step != null) {
            o.put("step", step);
        }
        o.put("delay", delay.toString()).putObject("price").put("amount", price).put("currency", currency);
        return o;
    }

    /** What {@code bytes} cost here each month. */
    public BigDecimal monthly(long bytes) {
        return BigDecimal.valueOf(bytes).multiply(price).divide(MEGABYTE).stripTrailingZeros();
    }

    /** Reads an aspect's body. */
    public static Storage read(JsonNode n) {
        return new Storage(n.path("size").asLong(), n.has("step") ? n.path("step").asLong() : null,
                Duration.parse(n.path("delay").asText()),
                n.path("price").path("amount").decimalValue(), n.path("price").path("currency").asText());
    }
}

package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How much of a computer something needs (spec 10, section 7). It is what a person decided, and not a measurement: how
 * much a program uses depends on how much it may have.
 *
 * @param memory     in bytes, as the inventory has what is held, allowed and used
 * @param processors such as 0.25, a quarter of one
 */
public record Room(long memory, BigDecimal processors) {

    private static final Pattern MEMORY = Pattern.compile("([1-9][0-9]*) (MB|MiB|GB|GiB)");
    private static final Map<String, Long> UNITS = Map.of("MB", 1_000_000L, "MiB", 1L << 20, "GB", 1_000_000_000L,
            "GiB", 1L << 30);

    public Room {
        if (memory <= 0 || processors.signum() <= 0) {
            throw new IllegalArgumentException("nothing runs in " + memory + " bytes of memory and " + processors
                    + " of a processor");
        }
        processors = processors.stripTrailingZeros();
    }

    static Room of(JsonNode room) {
        return new Room(memory(room.path("memory").asText()), new BigDecimal(room.path("processors").asText()));
    }

    /** How many bytes {@code 64 MB} is, as a person writes it. */
    public static long memory(String memory) {
        Matcher m = MEMORY.matcher(memory);
        if (!m.matches()) {
            throw new IllegalArgumentException("'" + memory + "' isn't an amount of memory, such as 64 MB");
        }
        try {
            return Math.multiplyExact(Long.parseLong(m.group(1)), UNITS.get(m.group(2)));
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("'" + memory + "' is more memory than there is", e);
        }
    }

    /** Both together, as for two parts that are there at once. */
    Room and(Room other) {
        return new Room(Math.addExact(memory, other.memory), processors.add(other.processors));
    }

    /** {@code 128 MB of memory and 0.2 of a processor}; the memory is rounded up to a whole megabyte. */
    public String inWords() {
        return Math.ceilDiv(memory, 1_000_000L) + " MB of memory and " + processors(processors);
    }

    /** {@code 0.2 of a processor}, {@code 1 processor} or {@code 2 processors}. */
    public static String processors(BigDecimal processors) {
        String of = processors.compareTo(BigDecimal.ONE) < 0 ? " of a processor"
                : processors.compareTo(BigDecimal.ONE) == 0 ? " processor" : " processors";
        return processors.stripTrailingZeros().toPlainString() + of;
    }
}

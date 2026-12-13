package dev.amorphic.measure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.time.LocalDate;

/**
 * What was measured on one day: {@code amount} of {@code measure} of {@code of}, such as the bytes used of a disk. The
 * measure's name says its unit by agreement; no meaning is given to it here.
 */
public record Measurement(Address of, String measure, LocalDate on, long amount) {

    public Measurement {
        if (of == null || measure == null || measure.isBlank() || on == null) {
            throw new IllegalArgumentException("a measurement says what was measured, which measure, and on which day");
        }
    }

    public ObjectNode json() {
        return JsonNodeFactory.instance.objectNode().put("of", of.toString()).put("measure", measure)
                .put("on", on.toString()).put("amount", amount);
    }

    public static Measurement read(JsonNode n) {
        return new Measurement(Address.parse(n.path("of").asText()), n.path("measure").asText(null),
                LocalDate.parse(n.path("on").asText()), n.path("amount").asLong());
    }
}

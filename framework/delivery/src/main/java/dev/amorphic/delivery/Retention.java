package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * What a kind of data needs, from its catalogue entry's {@code retention} aspect: kept at least {@code keep}, quick to
 * read for {@code quick}, and perhaps able to be made again from other data. It states needs, not actions: what may be
 * done with one item follows from its age ({@link #allows}), and which of those to do is for whoever is short of room.
 *
 * @param keep    how long it is kept after the day it is for; null for always
 * @param quick   how long it must be quick to read; null for always
 * @param rebuild the kinds of data it can be made again from; none if it can't be
 */
public record Retention(Period keep, Period quick, List<Address> rebuild) {

    /** The word for a period without an end. */
    public static final String ALWAYS = "always";

    public Retention {
        rebuild = rebuild == null ? List.of() : List.copyOf(rebuild);
        LocalDate day = LocalDate.of(2000, 1, 1);
        if (keep != null && (quick == null || day.plus(quick).isAfter(day.plus(keep)))) {
            throw new IllegalArgumentException("data can't have to be quick to read for longer than it is kept: kept "
                    + text(keep) + ", quick " + text(quick));
        }
    }

    /** What may be done with an item of data. Each allows what comes before it too. */
    public enum Allows {
        /** It must be kept, and be quick to read: it stays where it is. */
        STAY,
        /** It must be kept, and needn't be quick: it may move somewhere slower. */
        MOVE,
        /** It needn't be kept. That nothing still uses it is for others to check first. */
        DELETE
    }

    /** What may be done on {@code today} with an item for the day {@code made}. */
    public Allows allows(LocalDate made, LocalDate today) {
        if (keep != null && !today.isBefore(made.plus(keep))) {
            return Allows.DELETE;
        }
        return quick != null && !today.isBefore(made.plus(quick)) ? Allows.MOVE : Allows.STAY;
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode().put("keep", text(keep)).put("quick", text(quick));
        if (!rebuild.isEmpty()) {
            ArrayNode from = o.putObject("rebuild").putArray("from");
            rebuild.forEach(a -> from.add(a.toString()));
        }
        return o;
    }

    /** Reads an aspect's body. Data that doesn't say how long it must be quick must be quick as long as it is kept. */
    public static Retention read(JsonNode n) {
        Period keep = period(n, "keep");
        List<Address> from = new ArrayList<>();
        n.path("rebuild").path("from").forEach(a -> from.add(Address.parse(a.asText())));
        return new Retention(keep, n.has("quick") ? period(n, "quick") : keep, from);
    }

    private static Period period(JsonNode n, String field) {
        String text = n.path(field).asText("");
        if (ALWAYS.equals(text)) {
            return null;
        }
        try {
            return Period.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + field + "' is a period such as P7Y or P90D, or always; got '" + text
                    + "'", e);
        }
    }

    private static String text(Period period) {
        return period == null ? ALWAYS : period.toString();
    }
}

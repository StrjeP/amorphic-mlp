package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

/**
 * One kind of data that an outcome's runs read, from its {@code reads} aspect, and for how long after the day an item
 * is for ({@code P1D}: on that day only); {@code period} is null for always. While it may still be read, it is in use.
 */
public record Reads(Address dataset, Period period) {

    /** Whether the item for the day {@code made} may still be read on {@code today}. */
    public boolean needs(LocalDate made, LocalDate today) {
        return period == null || today.isBefore(made.plus(period));
    }

    /** Reads an aspect's body. */
    public static List<Reads> read(JsonNode n) {
        List<Reads> out = new ArrayList<>();
        n.path("datasets").forEach(d -> {
            String period = d.path("for").asText();
            out.add(new Reads(Address.parse(d.path("dataset").asText()),
                    Retention.ALWAYS.equals(period) ? null : Period.parse(period)));
        });
        return out;
    }
}

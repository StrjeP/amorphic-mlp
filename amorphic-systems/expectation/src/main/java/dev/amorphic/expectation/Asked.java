package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.time.DayOfWeek;
import java.util.Locale;

/**
 * Who an outcome is asked of, when we don't make it ourselves: the body of its {@code asked} aspect,
 *
 * <pre>{ "of": "the baker", "every": "friday", "for": "pkg:outcome/tea-is-served@1.0" }</pre>
 *
 * @param of    a plain name, as an owner is
 * @param every the day it is expected each week, or null when it is asked for as it is needed
 * @param serves the outcome of ours that rests on it, or null
 */
public record Asked(String of, DayOfWeek every, Address serves) {

    public Asked {
        if (of == null || of.isBlank()) {
            throw new IllegalArgumentException("an outcome asked of somebody says who");
        }
    }

    public static Asked read(JsonNode n) {
        return new Asked(n.path("of").asText(null),
                n.hasNonNull("every") ? DayOfWeek.valueOf(n.get("every").asText().toUpperCase(Locale.ROOT)) : null,
                n.hasNonNull("for") ? Address.parse(n.get("for").asText()) : null);
    }
}

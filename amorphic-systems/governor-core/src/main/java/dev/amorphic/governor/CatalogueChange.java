package dev.amorphic.governor;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A proposed change to a catalogue (spec 05, section 41): the aspects to set on {@code entry} in {@code catalogue}
 * (its name), with a note. {@code from} is the recipe's stage when it was proposed, checked again on approval, and
 * {@code describe} says it in words.
 */
public record CatalogueChange(String catalogue, String entry, Map<String, JsonNode> aspects, String note, String from,
        String describe) {

    public CatalogueChange {
        aspects = aspects == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
    }
}

package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Which aspects one kind of entry may have, each with its schema and whether it is fixed once given (spec 05, section
 * 23). A definition is itself an entry, {@code pkg:definition/<kind>@<version>}, whose {@code aspects} aspect says this.
 * The definition of a kind of place is read by {@link PlaceKind}, since every place may have the same aspects.
 */
public record Definition(Address address, Aspects.Kind kind, Map<String, Part> aspects) {

    /** One aspect a definition names. */
    public record Part(Address schema, boolean fixed) {}

    public Definition {
        aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
    }

    /** The definition {@code entry} says, or why it can't be one. */
    static Definition of(Entry entry) {
        Aspects.Kind kind = Aspects.Kind.labelled(entry.address().name());
        if (kind == null) {
            throw new IllegalArgumentException(entry.address() + " is a definition for '" + entry.address().name()
                    + "', which is not a kind of entry (a new kind needs code for now)");
        }
        Aspect a = entry.aspects().get(Aspects.ASPECTS);
        if (a == null) {
            throw new IllegalArgumentException("definition " + entry.address() + " doesn't say its aspects");
        }
        if (entry.aspects().containsKey(Aspects.PLACE)) {
            throw new IllegalArgumentException(entry.address() + " is for a kind of entry, so it has no '" + Aspects.PLACE
                    + "'; a kind of place is called place.<something>");
        }
        Map<String, Part> parts = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> p : a.body().properties()) {
            JsonNode n = p.getValue();
            parts.put(p.getKey(), new Part(Address.parse(n.get("schema").asText()), n.path("fixed").asBoolean(false)));
        }
        return new Definition(entry.address(), kind, parts);
    }

    public int major() {
        return address.version().orElseThrow().part(0);
    }
}

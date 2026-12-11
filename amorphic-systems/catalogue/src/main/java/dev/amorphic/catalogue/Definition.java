package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Which aspects one sort of entry may have, each with its schema and whether it is fixed once given (spec 05, section
 * 23). A definition is itself an entry, {@code pkg:definition/<sort>@<version>}, whose {@code aspects} aspect says this.
 */
public record Definition(Address address, Aspects.Sort sort, Map<String, Part> aspects) {

    /** One aspect a definition names. */
    public record Part(Address schema, boolean fixed) {}

    public Definition {
        aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
    }

    /** The definition {@code entry} says, or why it can't be one. */
    static Definition of(Entry entry) {
        Aspects.Sort sort = Aspects.Sort.labelled(entry.address().name());
        if (sort == null) {
            throw new IllegalArgumentException(entry.address() + " is a definition for '" + entry.address().name()
                    + "', which is not a sort of entry (a new sort needs code for now)");
        }
        Aspect a = entry.aspects().get(Aspects.ASPECTS);
        if (a == null) {
            throw new IllegalArgumentException("definition " + entry.address() + " doesn't say its aspects");
        }
        Map<String, Part> parts = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> p : a.body().properties()) {
            JsonNode n = p.getValue();
            parts.put(p.getKey(), new Part(Address.parse(n.get("schema").asText()), n.path("fixed").asBoolean(false)));
        }
        return new Definition(entry.address(), sort, parts);
    }

    public int major() {
        return address.version().orElseThrow().part(0);
    }
}

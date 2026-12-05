package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.Objects;

/**
 * One part of what the catalogue says about an entry (spec 05, section 16): its schema, an address, and its body, the
 * content that schema describes. Like an envelope's aspects (spec 02).
 */
public record Aspect(Address schema, JsonNode body) {

    public Aspect {
        Objects.requireNonNull(schema, "an aspect has a schema");
        Objects.requireNonNull(body, "an aspect has a body");
    }
}

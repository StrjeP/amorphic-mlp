package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.io.IOException;

/**
 * The catalogue's wire forms (spec 05). A read is {@code {address, version, catalogue}}; a change event is
 * {@code {address, version}}; subscribing sends {@code {subscriber}} and gets {@code {address, version, problem}}.
 * Addresses are canonical text, read at the edge.
 */
public final class CatalogueJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private CatalogueJson() {}

    public static ObjectNode copy(CatalogueCopy copy) {
        ObjectNode n = JSON.createObjectNode();
        n.put("address", copy.address().toString());
        n.put("version", copy.version());
        n.set("catalogue", copy.tree());
        return n;
    }

    /** Reads a copy, checking that its version matches its content. */
    public static CatalogueCopy readCopy(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("address") || !n.hasNonNull("version") || !n.has("catalogue")) {
            throw new CatalogueUnavailableException("a catalogue read needs address, version and catalogue");
        }
        CatalogueCopy copy;
        try {
            copy = CatalogueCopy.of(Address.parse(n.get("address").asText()), n.get("catalogue"));
        } catch (RuntimeException e) {
            throw new CatalogueUnavailableException("the catalogue sent can't be read: " + e.getMessage(), e);
        }
        if (!copy.version().equals(n.get("version").asText())) {
            throw new CatalogueUnavailableException("the catalogue sent says version " + n.get("version").asText()
                    + ", but its content is " + copy.version());
        }
        return copy;
    }

    public static ObjectNode event(Address address, String version) {
        return JSON.createObjectNode().put("address", address.toString()).put("version", version);
    }

    public static ObjectNode subscription(String subscriber) {
        return JSON.createObjectNode().put("subscriber", subscriber);
    }

    public static ObjectNode renewal(Address address, Renewal r) {
        ObjectNode n = JSON.createObjectNode().put("address", address.toString()).put("version", r.version());
        if (r.problem() != null) {
            n.put("problem", r.problem());
        }
        return n;
    }

    public static Renewal readRenewal(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("version")) {
            throw new CatalogueUnavailableException("a subscription reply needs a version");
        }
        return new Renewal(n.get("version").asText(), n.hasNonNull("problem") ? n.get("problem").asText() : null);
    }

    public static JsonNode parse(String text) {
        try {
            return JSON.readTree(text);
        } catch (IOException e) {
            throw new CatalogueUnavailableException("not JSON: " + e.getMessage(), e);
        }
    }
}

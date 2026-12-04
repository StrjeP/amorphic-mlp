package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The catalogue's wire forms (spec 05). A lookup's answer is {@code {address, version, asked, entries, chosen,
 * warnings, noMatch}}; the listing is {@code {address, version, catalogue}}; the policy is {@code {address, version,
 * accept-undeclared}}; a change event is {@code {address, version, changed}}; subscribing sends {@code {subscriber}} and
 * gets {@code {address, version, problem}}. Addresses are canonical text, read at the edge.
 */
public final class CatalogueJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private CatalogueJson() {}

    public static ObjectNode answer(Answer a) {
        if (a.tree() == null) {
            throw new IllegalArgumentException("an answer worked out in memory has no wire form");
        }
        ObjectNode n = JSON.createObjectNode();
        n.put("address", a.catalogue().toString());
        n.put("version", a.version());
        n.set("asked", asked(a.asked()));
        n.set("entries", a.tree());
        if (a.chosen() != null) {
            n.put("chosen", a.chosen().toString());
        }
        if (!a.warnings().isEmpty()) {
            a.warnings().forEach(n.putArray("warnings")::add);
        }
        if (a.noMatch() != null) {
            n.put("noMatch", a.noMatch());
        }
        return n;
    }

    public static ObjectNode asked(Lookup l) {
        ObjectNode n = JSON.createObjectNode().put("address", l.address().toString());
        if (l.tooling()) {
            n.put("tooling", true);
        } else {
            if (l.caller() != null) {
                n.put("caller", l.caller());
            }
            n.put("use", l.use().name().toLowerCase(Locale.ROOT));
        }
        return n;
    }

    /** The lookup in a request's parameters: address, then caller and use, or tooling. */
    public static Lookup lookup(String address, String caller, String use, boolean tooling) {
        Address a = Address.parse(address);
        if (tooling) {
            return Lookup.tooling(a);
        }
        Visibility.Use u;
        try {
            u = use == null || use.isBlank() ? Visibility.Use.SERVE : Visibility.Use.valueOf(use.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("use '" + use + "' is not known (expected serve, canary or shadow)");
        }
        return Lookup.of(a, caller == null || caller.isBlank() ? null : caller, u);
    }

    public static Answer readAnswer(String text) {
        JsonNode n = parse(text);
        try {
            JsonNode asked = n.get("asked");
            Lookup l = lookup(asked.get("address").asText(), asked.path("caller").asText(null),
                    asked.path("use").asText(null), asked.path("tooling").asBoolean(false));
            JsonNode entries = n.get("entries");
            List<String> warnings = new ArrayList<>();
            n.path("warnings").forEach(w -> warnings.add(w.asText()));
            return new Answer(Address.parse(n.get("address").asText()), n.get("version").asText(), l,
                    Catalogue.fromTree(entries, "the answer to " + l), entries,
                    n.hasNonNull("chosen") ? Address.parse(n.get("chosen").asText()) : null, warnings,
                    n.hasNonNull("noMatch") ? n.get("noMatch").asText() : null);
        } catch (RuntimeException e) {
            throw new CatalogueUnavailableException("the catalogue's answer can't be read: " + e.getMessage(), e);
        }
    }

    /** The listing: the capabilities and tooling, at the whole catalogue's version. */
    public static ObjectNode listing(CatalogueCopy listing) {
        ObjectNode n = JSON.createObjectNode();
        n.put("address", listing.address().toString());
        n.put("version", listing.version());
        n.set("catalogue", listing.tree());
        return n;
    }

    public static CatalogueCopy readListing(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("address") || !n.hasNonNull("version") || !n.has("catalogue")) {
            throw new CatalogueUnavailableException("a listing needs address, version and catalogue");
        }
        try {
            return new CatalogueCopy(Address.parse(n.get("address").asText()), n.get("version").asText(),
                    n.get("catalogue"), Catalogue.fromTree(n.get("catalogue"), "the listing"));
        } catch (RuntimeException e) {
            throw new CatalogueUnavailableException("the listing sent can't be read: " + e.getMessage(), e);
        }
    }

    public static ObjectNode policy(Policy p) {
        return JSON.createObjectNode().put("address", p.catalogue().toString()).put("version", p.version())
                .put("accept-undeclared", p.acceptUndeclared());
    }

    public static Policy readPolicy(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("address") || !n.hasNonNull("version")) {
            throw new CatalogueUnavailableException("a policy needs address and version");
        }
        return new Policy(Address.parse(n.get("address").asText()), n.get("version").asText(),
                n.path("accept-undeclared").asBoolean(false));
    }

    public static ObjectNode event(Address address, String version, Set<Address> changed) {
        ObjectNode n = JSON.createObjectNode().put("address", address.toString()).put("version", version);
        if (changed != null) {
            ArrayNode list = n.putArray("changed");
            changed.forEach(a -> list.add(a.toString()));
        }
        return n;
    }

    /** A change event's {@code changed}, or null when it doesn't say (anything may have changed). */
    public static Set<Address> changed(JsonNode event) {
        if (!event.has("changed") || !event.get("changed").isArray()) {
            return null;
        }
        Set<Address> out = new LinkedHashSet<>();
        event.get("changed").forEach(a -> out.add(Address.parse(a.asText())));
        return out;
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

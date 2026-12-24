package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The catalogue's wire forms (spec 05). An entry is {@code {address, aspects: {<name>: {schema, body}}}} (section 16).
 * A lookup's answer is {@code {address, changeNumber, asked, entries, chosen, warnings, noMatch}}, its entries a list; the
 * listing is {@code {address, changeNumber, accept-undeclared, entries}}; the policy is {@code {address, changeNumber,
 * accept-undeclared}}; a change event is {@code {address, changeNumber, changed}}; subscribing sends {@code {subscriber}} and
 * gets {@code {address, changeNumber, problem}}. Addresses are canonical text, read at the edge.
 */
public final class CatalogueJson {

    private static final ObjectMapper JSON = new ObjectMapper();

    private CatalogueJson() {}

    public static ObjectNode entry(Entry e) {
        ObjectNode n = JSON.createObjectNode().put("address", e.address().toString());
        ObjectNode aspects = n.putObject("aspects");
        e.aspects().forEach((name, a) -> {
            ObjectNode an = aspects.putObject(name);
            an.put("schema", a.schema().toString());
            an.set("body", a.body());
        });
        return n;
    }

    public static Entry readEntry(JsonNode n) {
        if (!n.hasNonNull("address") || !n.path("aspects").isObject()) {
            throw new IllegalArgumentException("an entry is { address, aspects }; got " + n);
        }
        Address address = Address.parse(n.get("address").asText());
        Map<String, Aspect> aspects = new LinkedHashMap<>();
        n.get("aspects").properties().forEach(p -> {
            JsonNode a = p.getValue();
            if (!a.hasNonNull("schema") || !a.has("body")) {
                throw new IllegalArgumentException("aspect '" + p.getKey() + "' of " + address + " is { schema, body }");
            }
            aspects.put(p.getKey(), new Aspect(Address.parse(a.get("schema").asText()), a.get("body")));
        });
        return new Entry(address, aspects);
    }

    private static ArrayNode entries(List<Entry> entries) {
        ArrayNode list = JSON.createArrayNode();
        entries.forEach(e -> list.add(entry(e)));
        return list;
    }

    private static List<Entry> readEntries(JsonNode list) {
        if (list == null || !list.isArray()) {
            throw new IllegalArgumentException("entries are a list");
        }
        List<Entry> out = new ArrayList<>();
        list.forEach(e -> out.add(readEntry(e)));
        return out;
    }

    public static ObjectNode answer(Answer a) {
        if (a.wire() == null) {
            throw new IllegalArgumentException("an answer worked out in memory has no wire form");
        }
        ObjectNode n = JSON.createObjectNode();
        n.put("address", a.catalogue().toString());
        n.put("changeNumber", a.changeNumber());
        n.set("asked", asked(a.asked()));
        n.set("entries", entries(a.wire()));
        if (a.chosen() != null) {
            n.put("chosen", a.chosen().toString());
        }
        if (!a.warnings().isEmpty()) {
            a.warnings().forEach(n.putArray("warnings")::add);
        }
        if (a.noMatch() != null) {
            n.put("noMatch", a.noMatch());
        }
        if (!a.referrals().isEmpty()) {
            a.referrals().forEach(r -> n.withArray("referrals").add(r.toString()));
        }
        if (!a.referred().isEmpty()) {
            a.referred().forEach(r -> n.withArray("referred").add(answer(r)));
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
        if (!l.aspects().isEmpty()) {
            new java.util.TreeSet<>(l.aspects()).forEach(n.putArray("aspects")::add);
        }
        return n;
    }

    /** The lookup in a request's parameters: address, then caller and use, or tooling. */
    public static Lookup lookup(String address, String caller, String use, boolean tooling) {
        return lookupWithout(address, caller, use, tooling);
    }

    /** As {@link #lookup(String, String, String, boolean)}, with {@code aspects}: names, comma separated, or null. */
    public static Lookup lookup(String address, String caller, String use, boolean tooling, String aspects) {
        Set<String> wanted = new LinkedHashSet<>();
        if (aspects != null) {
            for (String name : aspects.split(",")) {
                if (!name.isBlank()) {
                    wanted.add(name.trim());
                }
            }
        }
        return lookupWithout(address, caller, use, tooling).only(wanted.toArray(String[]::new));
    }

    private static Lookup lookupWithout(String address, String caller, String use, boolean tooling) {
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
        return readAnswer(parse(text));
    }

    private static Answer readAnswer(JsonNode n) {
        try {
            JsonNode asked = n.get("asked");
            List<String> aspects = new ArrayList<>();
            asked.path("aspects").forEach(x -> aspects.add(x.asText()));
            Lookup l = lookup(asked.get("address").asText(), asked.path("caller").asText(null),
                    asked.path("use").asText(null), asked.path("tooling").asBoolean(false), String.join(",", aspects));
            List<Entry> entries = readEntries(n.get("entries"));
            List<String> warnings = new ArrayList<>();
            n.path("warnings").forEach(w -> warnings.add(w.asText()));
            List<Address> referrals = new ArrayList<>();
            n.path("referrals").forEach(r -> referrals.add(Address.parse(r.asText())));
            List<Answer> referred = new ArrayList<>();
            n.path("referred").forEach(r -> referred.add(readAnswer(r)));
            Catalogue typed = Entries.catalogue(entries, null, "the answer to " + l);
            for (Answer r : referred) {
                typed = Catalogue.join(typed, r.entries());
            }
            return new Answer(Address.parse(n.get("address").asText()), n.get("changeNumber").asText(), l, typed, entries,
                    n.hasNonNull("chosen") ? Address.parse(n.get("chosen").asText()) : null, warnings,
                    n.hasNonNull("noMatch") ? n.get("noMatch").asText() : null, referrals, referred);
        } catch (RuntimeException e) {
            throw new CatalogueUnavailableException("the catalogue's answer can't be read: " + e.getMessage(), e);
        }
    }

    /** The listing: the capability, version, outcome, template and place entries, at the whole catalogue's change number. */
    public static ObjectNode listing(CatalogueCopy listing) {
        if (listing.entries() == null) {
            throw new IllegalArgumentException("a listing made in memory has no wire form");
        }
        ObjectNode n = JSON.createObjectNode();
        n.put("address", listing.address().toString());
        n.put("changeNumber", listing.changeNumber());
        if (listing.acceptUndeclared() != null) {
            n.put("accept-undeclared", listing.acceptUndeclared());
        }
        n.set("entries", entries(listing.entries()));
        if (!listing.referrals().isEmpty()) {
            listing.referrals().forEach(r -> n.withArray("referrals").add(r.toString()));
        }
        if (!listing.referred().isEmpty()) {
            listing.referred().forEach(r -> n.withArray("referred").add(listing(r)));
        }
        return n;
    }

    public static CatalogueCopy readListing(String text) {
        return readListing(parse(text));
    }

    private static CatalogueCopy readListing(JsonNode n) {
        if (!n.hasNonNull("address") || !n.hasNonNull("changeNumber") || !n.has("entries")) {
            throw new CatalogueUnavailableException("a listing needs address, changeNumber and entries");
        }
        try {
            Address address = Address.parse(n.get("address").asText());
            Boolean policy = n.hasNonNull("accept-undeclared") ? n.get("accept-undeclared").asBoolean() : null;
            List<Entry> entries = readEntries(n.get("entries"));
            List<Address> referrals = new ArrayList<>();
            n.path("referrals").forEach(r -> referrals.add(Address.parse(r.asText())));
            List<CatalogueCopy> referred = new ArrayList<>();
            n.path("referred").forEach(r -> referred.add(readListing(r)));
            CatalogueCopy own = new CatalogueCopy(address, n.get("changeNumber").asText(), entries, policy,
                    Entries.catalogue(entries, policy, address.toString()), referrals, List.of());
            return referred.isEmpty() ? own : own.joined(referred);
        } catch (RuntimeException e) {
            throw new CatalogueUnavailableException("the listing sent can't be read: " + e.getMessage(), e);
        }
    }

    public static ObjectNode policy(Policy p) {
        return JSON.createObjectNode().put("address", p.catalogue().toString()).put("changeNumber", p.changeNumber())
                .put("accept-undeclared", p.acceptUndeclared());
    }

    public static Policy readPolicy(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("address") || !n.hasNonNull("changeNumber")) {
            throw new CatalogueUnavailableException("a policy needs address and changeNumber");
        }
        return new Policy(Address.parse(n.get("address").asText()), n.get("changeNumber").asText(),
                n.path("accept-undeclared").asBoolean(false));
    }

    public static ObjectNode event(Address address, String changeNumber, Set<Address> changed) {
        ObjectNode n = JSON.createObjectNode().put("address", address.toString()).put("changeNumber", changeNumber);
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
        ObjectNode n = JSON.createObjectNode().put("address", address.toString()).put("changeNumber", r.changeNumber());
        if (r.problem() != null) {
            n.put("problem", r.problem());
        }
        return n;
    }

    public static Renewal readRenewal(String text) {
        JsonNode n = parse(text);
        if (!n.hasNonNull("changeNumber")) {
            throw new CatalogueUnavailableException("a subscription reply needs a changeNumber");
        }
        return new Renewal(n.get("changeNumber").asText(), n.hasNonNull("problem") ? n.get("problem").asText() : null);
    }

    /** A change to append (spec 05, section 42): who writes, the entry, the aspects it sets and an optional note. */
    public static ObjectNode change(String writer, Address entry, Map<String, JsonNode> aspects, String note) {
        ObjectNode n = JSON.createObjectNode().put("writer", writer).put("entry", entry.toString());
        if (note != null) {
            n.put("note", note);
        }
        ObjectNode a = n.putObject("aspects");
        aspects.forEach(a::set);
        return n;
    }

    /** What an append did: {@code {added: true, position, changeNumber}} or {@code {added: false, reason}}. */
    public static ObjectNode appended(FileCatalogue.Appended a) {
        return switch (a) {
            case FileCatalogue.Added added -> JSON.createObjectNode().put("added", true).put("position", added.position())
                    .put("changeNumber", added.changeNumber());
            case FileCatalogue.Refused r -> JSON.createObjectNode().put("added", false).put("reason", r.reason());
        };
    }

    public static FileCatalogue.Appended readAppended(String text) {
        JsonNode n = parse(text);
        return n.path("added").asBoolean(false)
                ? new FileCatalogue.Added(n.path("position").asInt(), n.path("changeNumber").asText())
                : new FileCatalogue.Refused(n.path("reason").asText("refused, with no reason given"));
    }

    public static JsonNode parse(String text) {
        try {
            return JSON.readTree(text);
        } catch (IOException e) {
            throw new CatalogueUnavailableException("not JSON: " + e.getMessage(), e);
        }
    }
}

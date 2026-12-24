package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.Places;
import dev.amorphic.catalogue.RecipesOfParts;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * The catalogue's listing as a reader has it (spec 05, section 11): every capability and piece of tooling with all
 * its versions, and the state of the reader's cache. In-process that is the app's own cache; as a service, the
 * inventory reads it from the app's {@code GET /catalogue}, so both see it at the same change.
 */
public record CatalogueView(Catalogue catalogue, State state, Map<String, String> from, Places places,
        RecipesOfParts recipes) {

    /**
     * {@code from}: each version that came from another catalogue than the one read first, by referral (spec 05,
     * section 39), to that catalogue's name. A version both hold is the first's, and isn't listed. {@code places}: what
     * places there are meant to be (spec 10, section 8). {@code recipes}: the recipes of parts, since something made from one
     * may run too.
     */
    public CatalogueView {
        from = from == null ? Map.of() : Map.copyOf(from);
        places = places == null ? Places.none() : places;
        recipes = recipes == null ? RecipesOfParts.none() : recipes;
    }

    public CatalogueView(Catalogue catalogue, State state, Map<String, String> from, Places places) {
        this(catalogue, state, from, places, null);
    }

    public CatalogueView(Catalogue catalogue, State state, Map<String, String> from) {
        this(catalogue, state, from, null);
    }

    public CatalogueView(Catalogue catalogue, State state) {
        this(catalogue, state, Map.of());
    }

    /** Where each version of {@code listing} came from, when not from the catalogue read first. */
    static Map<String, String> from(CatalogueCopy listing) {
        java.util.Set<String> own = new java.util.HashSet<>();
        Map<String, String> from = new TreeMap<>();
        if (listing.entries() != null) {
            listing.entries().forEach(e -> own.add(e.address().toString()));
        }
        java.util.ArrayDeque<CatalogueCopy> todo = new java.util.ArrayDeque<>(listing.referred());
        while (!todo.isEmpty()) {
            CatalogueCopy other = todo.removeFirst();
            if (other.entries() != null) {
                for (var e : other.entries()) {
                    String a = e.address().toString();
                    if (e.address().version().isPresent() && !own.contains(a)) {
                        from.putIfAbsent(a, other.address().toString());
                    }
                }
            }
            todo.addAll(other.referred());
        }
        return from;
    }

    /**
     * Where the catalogue is, the latest change number the reader has heard of, whether its cache is stale (the catalogue can't be reached, since
     * when and why) and what the catalogue itself is reporting (a refused edit). Null fields are absent. {@code also}
     * names the other catalogues the reader has read from by following referrals (spec 05, section 31), each with the
     * change number it is at, in name order.
     */
    public record State(String address, String changeNumber, String where, boolean stale, Instant confirmed,
            Instant staleSince, String problem, String error, Map<String, String> also) {

        public State {
            also = also == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(also));
        }

        public State(String address, String changeNumber, String where, boolean stale, Instant confirmed,
                Instant staleSince, String problem, String error) {
            this(address, changeNumber, where, stale, confirmed, staleSince, problem, error, Map.of());
        }

        public static State of(CatalogueCache.Status s) {
            Map<String, String> also = new TreeMap<>();
            s.others().forEach(o -> also.put(o.address().toString(), o.changeNumber()));
            return new State(s.address().toString(), s.changeNumber(), s.where(), s.stale(), s.confirmed(), s.staleSince(),
                    s.problem(), s.error(), also);
        }

        public String shortChangeNumber() {
            return CatalogueCopy.shorten(changeNumber);
        }
    }

    public static CatalogueView of(CatalogueCache cache) {
        CatalogueCopy listing = cache.listing();
        return new CatalogueView(listing.catalogue(), State.of(cache.status()), from(listing), listing.places(),
                listing.recipesOfParts());
    }

    /** A catalogue with nothing known about its copy, for callers that only have the content. */
    public static CatalogueView unknown(Catalogue catalogue) {
        return new CatalogueView(catalogue, null);
    }

    /** Reads the app's {@code GET /catalogue}: the listing in the catalogue's wire form, plus {@code status}. */
    public static CatalogueView read(String text) throws Exception {
        CatalogueCopy copy = CatalogueJson.readListing(text);
        JsonNode s = Json.MAPPER.readTree(text).path("status");
        State state = s.isMissingNode() ? null : new State(copy.address().toString(), copy.changeNumber(),
                s.path("where").asText(null), s.path("stale").asBoolean(false), instant(s, "confirmed"),
                instant(s, "staleSince"), s.path("problem").asText(null), s.path("error").asText(null), also(s));
        return new CatalogueView(copy.catalogue(), state, from(copy), copy.places(), copy.recipesOfParts());
    }

    private static Map<String, String> also(JsonNode status) {
        Map<String, String> also = new TreeMap<>();
        status.path("others").forEach(o -> also.put(o.path("address").asText(), o.path("changeNumber").asText(null)));
        return also;
    }

    private static Instant instant(JsonNode n, String field) {
        return n.hasNonNull(field) ? Instant.parse(n.get(field).asText()) : null;
    }
}

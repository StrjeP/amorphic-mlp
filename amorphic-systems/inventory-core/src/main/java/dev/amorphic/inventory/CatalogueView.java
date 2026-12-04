package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueCache;
import java.time.Instant;

/**
 * The catalogue's listing as a reader has it (spec 05, section 11): every capability and piece of tooling with all
 * its versions, and the state of the reader's cache. In-process that is the app's own cache; as a service, the
 * inventory reads it from the app's {@code GET /catalogue}, so both see the same version.
 */
public record CatalogueView(Catalogue catalogue, State state) {

    /**
     * Where the catalogue is, the latest version the reader has heard of, whether its cache is stale (the catalogue can't be reached, since
     * when and why) and what the catalogue itself is reporting (a refused edit). Null fields are absent.
     */
    public record State(String address, String version, String where, boolean stale, Instant confirmed,
            Instant staleSince, String problem, String error) {

        public static State of(CatalogueCache.Status s) {
            return new State(s.address().toString(), s.version(), s.where(), s.stale(), s.confirmed(), s.staleSince(),
                    s.problem(), s.error());
        }

        public String shortVersion() {
            return CatalogueCopy.shorten(version);
        }
    }

    public static CatalogueView of(CatalogueCache cache) {
        return new CatalogueView(cache.listing().catalogue(), State.of(cache.status()));
    }

    /** A catalogue with nothing known about its copy, for callers that only have the content. */
    public static CatalogueView unknown(Catalogue catalogue) {
        return new CatalogueView(catalogue, null);
    }

    /** Reads the app's {@code GET /catalogue}: the listing in the catalogue's wire form, plus {@code status}. */
    public static CatalogueView read(String text) throws Exception {
        CatalogueCopy copy = CatalogueJson.readListing(text);
        JsonNode s = Json.MAPPER.readTree(text).path("status");
        State state = s.isMissingNode() ? null : new State(copy.address().toString(), copy.version(),
                s.path("where").asText(null), s.path("stale").asBoolean(false), instant(s, "confirmed"),
                instant(s, "staleSince"), s.path("problem").asText(null), s.path("error").asText(null));
        return new CatalogueView(copy.catalogue(), state);
    }

    private static Instant instant(JsonNode n, String field) {
        return n.hasNonNull(field) ? Instant.parse(n.get(field).asText()) : null;
    }
}

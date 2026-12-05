package dev.amorphic.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.CatalogueCache;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The catalogue as the app has it (spec 05). {@code GET /catalogue} is the listing from the app's cache (every
 * capability and piece of tooling, section 11) in the catalogue's wire form, plus {@code status}: where the catalogue
 * is, whether the cache is stale, how many answers it holds, and any problem the catalogue reports. The inventory and
 * governor services read it here, so they use the same version as the app. Change events from a remote catalogue,
 * naming what changed, arrive at {@code POST /admin/catalogue-changed}.
 */
@RestController
class CatalogueController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CatalogueCache catalogue;

    CatalogueController(CatalogueCache catalogue) {
        this.catalogue = catalogue;
    }

    @GetMapping(path = "/catalogue", produces = MediaType.APPLICATION_JSON_VALUE)
    String read() {
        ObjectNode body = CatalogueJson.listing(catalogue.listing());
        CatalogueCache.Status s = catalogue.status();
        ObjectNode status = body.putObject("status");
        status.put("where", s.where());
        status.put("stale", s.stale());
        status.put("answers", s.answers());
        status.put("confirmed", s.confirmed() == null ? null : s.confirmed().toString());
        if (s.staleSince() != null) {
            status.put("staleSince", s.staleSince().toString());
            status.put("error", s.error());
        }
        if (s.problem() != null) {
            status.put("problem", s.problem());
        }
        // The other catalogues the copy has read from, by following referrals (spec 05, section 31).
        var others = status.putArray("others");
        for (CatalogueCache.Other o : s.others()) {
            others.addObject().put("address", o.address().toString()).put("version", o.version())
                    .put("where", o.where()).put("stale", o.stale());
        }
        return body.toString();
    }

    @PostMapping("/admin/catalogue-changed")
    ResponseEntity<Void> changed(@RequestBody String body) throws Exception {
        JsonNode n = JSON.readTree(body);
        if (!n.hasNonNull("address") || !n.hasNonNull("version")) {
            return ResponseEntity.badRequest().build();
        }
        catalogue.changed(Address.parse(n.get("address").asText()), n.get("version").asText(), CatalogueJson.changed(n));
        return ResponseEntity.noContent().build();
    }
}

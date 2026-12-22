package dev.amorphic.catalogue.service;

import dev.amorphic.addressing.Address;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.Lookup;
import dev.amorphic.catalogue.Renewal;
import dev.amorphic.envelope.InstanceRef;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The catalogue over HTTP (spec 05): lookups ({@code GET /lookup?address=&caller=&use=}, or {@code &tooling=true}),
 * the listing and the policy, subscriptions (leases, renewed by subscribing again), health and who this instance is.
 */
@RestController
class CatalogueController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final FileCatalogue catalogue;
    private final String identity;
    private final Address realises;

    /**
     * @param realises the software this is (spec 03), which the address table routes: not the catalogue it serves,
     *                 which has a name of its own (spec 05, section 29)
     */
    CatalogueController(FileCatalogue catalogue, @Value("${amorphic.instance:}") String identity,
            @Value("${amorphic.catalogue.address}") String realises) {
        this.catalogue = catalogue;
        this.identity = identity;
        this.realises = Address.parse(realises);
    }

    @GetMapping(path = "/lookup", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> lookup(@RequestParam String address, @RequestParam(required = false) String caller,
            @RequestParam(required = false) String use, @RequestParam(defaultValue = "false") boolean tooling,
            @RequestParam(required = false) String aspects) {
        Lookup l;
        try {
            l = CatalogueJson.lookup(address, caller, use, tooling, aspects);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(JSON.createObjectNode().put("error", e.getMessage()).toString());
        }
        return ResponseEntity.ok(CatalogueJson.answer(catalogue.lookup(l)).toString());
    }

    @GetMapping(path = "/listing", produces = MediaType.APPLICATION_JSON_VALUE)
    String listing() {
        return CatalogueJson.listing(catalogue.listing()).toString();
    }

    @GetMapping(path = "/policy", produces = MediaType.APPLICATION_JSON_VALUE)
    String policy() {
        return CatalogueJson.policy(catalogue.policy()).toString();
    }

    @PostMapping(path = "/subscriptions", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> subscribe(@RequestBody String body) throws Exception {
        JsonNode n = JSON.readTree(body);
        HttpSubscriber subscriber;
        try {
            subscriber = new HttpSubscriber(n.path("subscriber").asText());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(JSON.createObjectNode().put("error", e.getMessage()).toString());
        }
        return ResponseEntity.ok(CatalogueJson.renewal(catalogue.address(), catalogue.subscribe(subscriber)).toString());
    }

    /**
     * {@code POST /changes}: appends a change for the writer it names, if this catalogue takes changes from it and the
     * log's rules hold (spec 05, section 42). 200 with what was added, or 409 with why not.
     */
    @PostMapping(path = "/changes", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> change(@RequestBody String body) throws Exception {
        JsonNode n = JSON.readTree(body);
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        n.path("aspects").properties().forEach(e -> aspects.put(e.getKey(), e.getValue()));
        Address entry;
        try {
            entry = Address.parse(n.path("entry").asText());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(JSON.createObjectNode().put("error", e.getMessage()).toString());
        }
        var result = catalogue.append(n.path("writer").asText(), entry, aspects, n.path("note").asText(null));
        return ResponseEntity.status(result instanceof FileCatalogue.Added ? 200 : 409)
                .body(CatalogueJson.appended(result).toString());
    }

    @DeleteMapping("/subscriptions")
    ResponseEntity<Void> unsubscribe(@RequestParam String subscriber) {
        catalogue.unsubscribe(new HttpSubscriber(subscriber));
        return ResponseEntity.noContent().build();
    }

    /** Up, with the change number served and the problem being reported (a refused edit), if any. */
    @GetMapping(path = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> health() {
        Renewal h = catalogue.health();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "ok");
        m.put("changeNumber", h.changeNumber());
        m.put("subscribers", catalogue.subscribers().size());
        if (h.problem() != null) {
            m.put("problem", h.problem());
        }
        return m;
    }

    /** {@code GET /meta}: who this instance is (spec 03, section 6), from the identity it was declared with. */
    @GetMapping(path = "/meta", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> meta() {
        if (identity == null || identity.isBlank()) {
            return ResponseEntity.status(503).body(
                    "{\"error\":\"no identity was declared for this instance (AMORPHIC_INSTANCE is not set)\"}");
        }
        return ResponseEntity.ok(new InstanceRef(identity, realises, null).json().toString());
    }
}

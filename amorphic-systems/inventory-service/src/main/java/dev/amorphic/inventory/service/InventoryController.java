package dev.amorphic.inventory.service;

import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventoryHttp;
import dev.amorphic.inventory.Tooling;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /inventory, POST /inventory/notices, GET /health and GET /meta, in the same shapes as the demo app's. */
@RestController
class InventoryController {

    static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final Inventory inventory;
    private final String identity;

    InventoryController(Inventory inventory, @Value("${amorphic.instance:}") String identity) {
        this.inventory = inventory;
        this.identity = identity;
    }

    @GetMapping("/inventory")
    ResponseEntity<?> observe(@RequestParam(required = false) Long timeoutMs) {
        Duration t = timeoutMs == null || timeoutMs <= 0 || timeoutMs > TIMEOUT.toMillis() ? TIMEOUT
                : Duration.ofMillis(timeoutMs);
        return switch (inventory.observe(t)) {
            case Inventory.Observed o -> ResponseEntity.ok(o.snapshot());
            case Inventory.Unavailable u -> ResponseEntity.status(503).body(Map.of("error", u.reason()));
        };
    }

    /** What is about to be started or stopped on purpose, so that it isn't taken for a fault. */
    @PostMapping(InventoryHttp.NOTICES)
    ResponseEntity<?> tell(@RequestBody String notice) {
        InventoryHttp.Reply r = InventoryHttp.tell(inventory, notice, TIMEOUT);
        return ResponseEntity.status(r.status()).body(r.body());
    }

    @GetMapping("/health")
    Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /** {@code GET /meta}: who this instance is (spec 03, section 6), from the identity it was declared with. */
    @GetMapping(path = "/meta", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> meta() {
        if (identity == null || identity.isBlank()) {
            return ResponseEntity.status(503).body(
                    "{\"error\":\"no identity was declared for this instance (AMORPHIC_INSTANCE is not set)\"}");
        }
        return ResponseEntity.ok(new InstanceRef(identity, Tooling.INVENTORY_ADDRESS, null).json().toString());
    }
}

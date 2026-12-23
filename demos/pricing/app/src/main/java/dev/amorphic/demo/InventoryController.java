package dev.amorphic.demo;

import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventoryHttp;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /inventory: observes the system now and returns what it found. The inventory runs wherever
 * the address table says; this call site doesn't change. POST /inventory/notices tells it what is planned.
 */
@RestController
class InventoryController {

    static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final Inventory inventory;

    InventoryController(Inventory inventory) {
        this.inventory = inventory;
    }

    /** {@code timeoutMs} lets a remote caller hand on its own, shorter deadline. */
    @GetMapping("/inventory")
    ResponseEntity<?> inventory(@RequestParam(required = false) Long timeoutMs) {
        return switch (inventory.observe(timeout(timeoutMs, TIMEOUT))) {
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

    static Duration timeout(Long requestedMs, Duration max) {
        if (requestedMs == null || requestedMs <= 0) {
            return max;
        }
        Duration d = Duration.ofMillis(requestedMs);
        return d.compareTo(max) < 0 ? d : max;
    }
}

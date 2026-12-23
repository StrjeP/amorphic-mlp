package dev.amorphic.demo;

import dev.amorphic.demo.pricing.AddressTable;
import dev.amorphic.demo.pricing.AddressTableException;
import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.governor.Decision;
import dev.amorphic.governor.DecisionLog;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reads and replaces the live address table, and serves the record of decisions. A table applied here by hand is
 * recorded, with who applied it ({@code X-Decided-By}). Out of scope for the MLP: authentication.
 */
@RestController
class AdminController {

    /** How the governor names the tables it applies (as the source of an approved proposal). */
    static final String GOVERNOR_SOURCE = "governor proposal ";

    private final ReloadableRouting routing;
    private final DecisionLog decisions;

    AdminController(ReloadableRouting routing, DecisionLog decisions) {
        this.routing = routing;
        this.decisions = decisions;
    }

    @GetMapping("/admin/address-table")
    ReloadableRouting.Applied current() {
        return routing.current();
    }

    /**
     * Applies a new address table (YAML body) without a restart. A table that can't be
     * honoured, such as a local binding in a build without pricing-calc-core, is rejected
     * with 400 and the current routing stays live.
     */
    @PostMapping("/admin/address-table")
    ReloadableRouting.Applied apply(@RequestBody String yaml,
            @RequestHeader(value = "X-Table-Source", required = false) String source,
            @RequestHeader(value = "X-Decided-By", required = false) String by) {
        String name = source == null || source.isBlank() ? "POST /admin/address-table" : source;
        ReloadableRouting.Applied applied = routing.apply(AddressTable.parse(yaml, name), name);
        // A table the governor service applies is recorded by the governor, with its proposal and evidence.
        if (!name.startsWith(GOVERNOR_SOURCE)) {
            decisions.record(Decision.byHand(java.time.Instant.now(), by, name, applied.generation(), yaml));
        }
        return applied;
    }

    /** The record of decisions, oldest first. */
    @GetMapping("/decisions")
    java.util.List<Decision> decisions() {
        return decisions.read();
    }

    @ExceptionHandler(AddressTableException.class)
    ResponseEntity<Map<String, Object>> rejected(AddressTableException e) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", e.getMessage(),
                "kept", routing.current().routing(),
                "generation", routing.current().generation()));
    }
}

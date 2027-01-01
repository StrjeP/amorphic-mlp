package dev.amorphic.governor.service;

import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.governor.Governor;
import dev.amorphic.governor.GovernorHttp;
import dev.amorphic.inventory.Tooling;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The governor's endpoints, in the same shapes as the demo app's /governor/..., plus GET /health and GET /meta. */
@RestController
class GovernorController {

    static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final Governor governor;
    private final String identity;

    GovernorController(Governor governor, @Value("${amorphic.instance:}") String identity) {
        this.governor = governor;
        this.identity = identity;
    }

    /** Asks the governor to look at the system now and propose the next table, if any. */
    @PostMapping("/governor/proposals")
    ResponseEntity<Map<String, Object>> propose(@RequestParam(required = false) Long timeoutMs) {
        return reply(GovernorHttp.propose(governor.propose(timeout(timeoutMs))));
    }

    @GetMapping("/governor/proposals/{id}")
    ResponseEntity<?> proposal(@PathVariable String id) {
        return governor.proposal(id).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> reply(GovernorHttp.notFound(id)));
    }

    @PostMapping("/governor/proposals/{id}/approve")
    ResponseEntity<Map<String, Object>> approve(@PathVariable String id,
            @RequestParam(required = false) Long timeoutMs, @RequestParam(required = false) String by,
            @RequestParam(defaultValue = "false") boolean wholeMove) {
        Duration timeout = timeout(timeoutMs);
        return reply(GovernorHttp.approve(wholeMove ? governor.approveWholeMove(id, by, timeout)
                : governor.approve(id, by, timeout)));
    }

    /** Makes the next step of a whole move that somebody approved, if its evidence is in. Does nothing otherwise. */
    @PostMapping("/governor/carry-on")
    ResponseEntity<Map<String, Object>> carryOn(@RequestParam(required = false) Long timeoutMs) {
        return reply(GovernorHttp.carriedOn(governor.carryOn(timeout(timeoutMs))));
    }

    /** A human takes back the approval of a whole move. */
    @PostMapping("/governor/take-back")
    ResponseEntity<Map<String, Object>> takeBack(@RequestParam(required = false) Long timeoutMs,
            @RequestParam(required = false) String by) {
        return reply(GovernorHttp.carriedOn(governor.takeBack(by, timeout(timeoutMs))));
    }

    @GetMapping("/health")
    Map<String, String> health() {
        return Map.of("status", "ok");
    }

    private static Duration timeout(Long ms) {
        return ms == null || ms <= 0 || ms > TIMEOUT.toMillis() ? TIMEOUT : Duration.ofMillis(ms);
    }

    private static ResponseEntity<Map<String, Object>> reply(GovernorHttp.Reply r) {
        return ResponseEntity.status(r.status()).body(r.body());
    }

    /** {@code GET /meta}: who this instance is (spec 03, section 6), from the identity it was declared with. */
    @GetMapping(path = "/meta", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> meta() {
        if (identity == null || identity.isBlank()) {
            return ResponseEntity.status(503).body(
                    "{\"error\":\"no identity was declared for this instance (AMORPHIC_INSTANCE is not set)\"}");
        }
        return ResponseEntity.ok(new InstanceRef(identity, Tooling.GOVERNOR_ADDRESS, null).json().toString());
    }
}

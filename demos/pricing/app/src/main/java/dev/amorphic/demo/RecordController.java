package dev.amorphic.demo;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.governor.Decision;
import dev.amorphic.governor.DecisionLog;
import java.time.Clock;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * What people decide that isn't about the governor's proposals or an address table: what they ask for, and what they add
 * to the catalogue themselves. Each goes in the record of decisions, with who it was ({@code X-Decided-By}).
 */
@RestController
class RecordController {

    private final DecisionLog decisions;
    private final CatalogueCache catalogue;
    private final Clock clock = Clock.systemUTC();

    RecordController(DecisionLog decisions, CatalogueCache catalogue) {
        this.decisions = decisions;
        this.catalogue = catalogue;
    }

    /** @param wanted an address that says only what matters, {@code pkg:amorphic/pricing-calc?lang=java} */
    record Instruction(String wanted, String words) {}

    record Added(String what) {}

    /** Asks for something. The governor's proposals then work towards it, and quote {@code words}. */
    @PostMapping("/admin/instructions")
    ResponseEntity<?> instruct(@RequestBody Instruction i, @RequestHeader(value = "X-Decided-By", required = false) String by) {
        if (i.wanted() == null || i.words() == null || i.words().isBlank()) {
            return refused("say what is wanted, and the words it was asked for in");
        }
        Address wanted;
        try {
            wanted = Address.parse(i.wanted());
        } catch (AddressException e) {
            return refused(e.getMessage());
        }
        if (!catalogue.listing().catalogue().capabilities().containsKey(wanted.name())) {
            return refused("the catalogue has nothing called " + wanted.name());
        }
        Decision d = Decision.instruction(clock.instant(), by, wanted, i.words());
        decisions.record(d);
        return ResponseEntity.ok(d);
    }

    /** Records that somebody added to the published catalogue themselves, which has been read by now. */
    @PostMapping("/admin/catalogue/added")
    ResponseEntity<?> added(@RequestBody Added a, @RequestHeader(value = "X-Decided-By", required = false) String by) {
        if (a.what() == null || a.what().isBlank()) {
            return refused("say what was added");
        }
        CatalogueCache.Status read = catalogue.status();
        Decision d = Decision.added(clock.instant(), by, a.what(), catalogue.listing().address().toString(), read.changeNumber());
        decisions.record(d);
        return ResponseEntity.ok(d);
    }

    private static ResponseEntity<Map<String, String>> refused(String why) {
        return ResponseEntity.badRequest().body(Map.of("error", why));
    }
}

package dev.amorphic.demo;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.concierge.Answer;
import dev.amorphic.concierge.Request;
import dev.amorphic.demo.pricing.Asking;
import dev.amorphic.demo.pricing.ReloadableRouting;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /ask: a price from whichever running version meets {@code wanted}, an address with its qualifiers. The app plays
 * the caller here ({@link Asking}). {@code /quote} is untouched by it, and still goes where the address table says.
 */
@RestController
class AskController {

    private final Asking asking;

    AskController(Asking asking) {
        this.asking = asking;
    }

    @GetMapping("/ask")
    ResponseEntity<Map<String, Object>> ask(@RequestParam String wanted, @RequestParam String amount,
            @RequestParam String from, @RequestParam String to, @RequestParam(required = false) String caller) {
        Address address;
        BigDecimal value;
        try {
            address = Address.parse(wanted);
        } catch (AddressException e) {
            throw new RequestRejectedException(e.getMessage());
        }
        if (!ReloadableRouting.CAPABILITY.equals(address.name())) {
            throw new RequestRejectedException("this asks for a price, so it needs a " + ReloadableRouting.CAPABILITY
                    + ", not a " + address.name());
        }
        try {
            value = new BigDecimal(amount);
        } catch (NumberFormatException e) {
            throw new RequestRejectedException("invalid amount '" + amount + "'");
        }
        Asking.Outcome o = asking.price(new Request(address, caller == null || caller.isBlank() ? null : caller),
                UUID.randomUUID().toString(), value, from, to);
        int status = o.answer() instanceof Answer.CannotTell ? 503 : o.failed() ? 502 : o.refused() != null ? 400 : 200;
        return ResponseEntity.status(status).body(body(address, o, to));
    }

    private static Map<String, Object> body(Address wanted, Asking.Outcome o, String to) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("wanted", wanted.toString());
        switch (o.answer()) {
            case Answer.Directions d -> {
                body.put("answer", "directions");
                body.put("use", d.version().toString());
                body.put("where", d.where());
                body.put("why", d.why());
                body.put("others", others(d.others()));
            }
            case Answer.NoMatch n -> {
                body.put("answer", "no");
                body.put("why", n.why());
                body.put("others", others(n.others()));
            }
            case Answer.CannotTell c -> {
                body.put("answer", "cannot tell");
                body.put("why", c.why());
            }
        }
        body.put("warnings", o.answer().warnings());
        body.put("gone", o.gone());
        if (o.amount() != null) {
            body.put("amount", o.amount().toPlainString());
            body.put("currency", to);
            body.put("answeredBy", o.answeredBy() == null ? null : o.answeredBy().address().toString());
        }
        if (o.refused() != null) {
            body.put("error", o.refused());
        }
        return body;
    }

    private static List<Map<String, Object>> others(List<Answer.RuledOut> others) {
        return others.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("version", r.version().toString());
            m.put("reason", r.reason().name());
            m.put("failed", r.failed());
            m.put("why", r.why());
            return m;
        }).toList();
    }

    @ExceptionHandler(RequestRejectedException.class)
    ResponseEntity<Map<String, String>> rejected(RequestRejectedException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}

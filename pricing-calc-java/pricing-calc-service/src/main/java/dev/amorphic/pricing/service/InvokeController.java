package dev.amorphic.pricing.service;

import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.EnvelopeException;
import dev.amorphic.envelope.EnvelopeJson;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.pricing.PricingCalcCore;
import java.math.BigDecimal;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The envelope (spec 02), spoken natively: a request envelope in, a reply envelope out. A request that can't be
 * done is a failure reply, still a 200; only an unreadable envelope is a 400. Each reply carries an {@code instance}
 * aspect saying who answered.
 */
@RestController
class InvokeController {

    static final Address REQUEST = Address.parse("pkg:schema/pricing-calc-convert-request@1.0");
    static final Address REPLY = Address.parse("pkg:schema/pricing-calc-convert-reply@1.0");
    private static final Address ANY_REQUEST = Address.of(REQUEST.kind(), REQUEST.name()).at("1.*");

    private final PricingCalcCore calc = new PricingCalcCore();
    private final Self self;

    InvokeController(Self self) {
        this.self = self;
    }

    @PostMapping(path = "/invoke", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Object> invoke(@RequestBody String body, HttpServletRequest http) {
        Envelope request;
        try {
            request = EnvelopeJson.read(body);
        } catch (EnvelopeException e) {
            AccessLog.note(http, "unreadable envelope: " + e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
        // Every reply says who answered (spec 03, section 6), so the caller records who actually ran it.
        Envelope reply = answer(request);
        AccessLog.note(http, describe(request, reply));
        Envelope signed = self.instance().map(i -> reply.with(InstanceRef.ASPECT, i.aspect())).orElse(reply);
        return ResponseEntity.ok(EnvelopeJson.write(signed));
    }

    private Envelope answer(Envelope request) {
        Aspect primary = request.primary();
        if (!ANY_REQUEST.matches(primary.schema())) {
            return Envelope.error(request, "this service answers " + ANY_REQUEST + ", not " + primary.schema());
        }
        String amount = primary.body().path("amount").asText();
        String from = primary.body().path("from").asText();
        String to = primary.body().path("to").asText();
        try {
            BigDecimal result = calc.convert(parse(amount), from, to);
            return Envelope.reply(request, new Aspect(REPLY, Envelope.body()
                    .put("amount", result.toPlainString()).put("currency", to)));
        } catch (IllegalArgumentException e) {
            return Envelope.error(request, e.getMessage());
        }
    }

    /** What was asked and what came back, for the access log: {@code envelope e-1a2b: convert 10 GBP->USD = 12.50 USD}. */
    static String describe(Envelope request, Envelope reply) {
        var asked = request.primary().body();
        String what = "envelope " + request.id() + ": ";
        if (!ANY_REQUEST.matches(request.primary().schema())) {
            what += "asked for " + request.primary().schema();
        } else {
            what += "convert " + asked.path("amount").asText() + " " + asked.path("from").asText() + "->"
                    + asked.path("to").asText();
        }
        var answer = reply.primary().body();
        return what + reply.errorReason().map(r -> ", refused: " + r)
                .orElseGet(() -> " = " + answer.path("amount").asText() + " " + answer.path("currency").asText());
    }

    private static BigDecimal parse(String amount) {
        try {
            return new BigDecimal(amount);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("invalid amount '" + amount + "'");
        }
    }
}

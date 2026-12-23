package dev.amorphic.demo.pricing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.pricing.PricingCalcCore;
import java.math.BigDecimal;

/**
 * The batch-convert capability, in-process: converts a list of amounts to one currency in a single call, with
 * pricing-calc-core. Each amount is converted and rounded on its own, exactly as one pricing-calc call would, so a
 * total of the results is the same as a total of single conversions. An amount already in the target currency is
 * passed through unchanged. Each item keeps any other fields it came with (a position's name). It exists only once
 * the module is inside the app: only loaded after {@link BatchConvert#ifCoreInside} has checked that core is on the
 * classpath.
 */
final class BatchConvertHandler implements Handler {

    static final Address REPLY = Address.parse("pkg:schema/batch-convert-reply@1.0");

    private final PricingCalcCore core = new PricingCalcCore();

    @Override
    public Envelope handle(Envelope request) {
        JsonNode body = request.primary().body();
        String to = body.path("to").asText();
        ObjectNode reply = Envelope.body().put("currency", to);
        var out = reply.putArray("amounts");
        int i = 0;
        for (JsonNode item : body.path("amounts")) {
            String text = item.path("amount").asText();
            String from = item.path("currency").asText();
            BigDecimal amount;
            try {
                amount = new BigDecimal(text);
            } catch (NumberFormatException e) {
                return Envelope.error(request, "item " + i + ": invalid amount '" + text + "'");
            }
            ObjectNode converted = item.deepCopy();
            if (!from.equals(to)) {
                try {
                    converted.put("amount", core.convert(amount, from, to).toPlainString());
                } catch (IllegalArgumentException e) {
                    return Envelope.error(request, "item " + i + ": " + e.getMessage());
                }
            }
            converted.put("currency", to);
            out.add(converted);
            i++;
        }
        return Envelope.reply(request, new Aspect(REPLY, reply));
    }
}

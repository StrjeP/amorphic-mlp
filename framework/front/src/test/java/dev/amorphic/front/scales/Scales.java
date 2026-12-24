package dev.amorphic.front.scales;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.access.Handler;
import dev.amorphic.access.Starter;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.util.Map;

/** Adds up what a list of things weighs. It needs no settings. */
public final class Scales implements Starter {

    @Override
    public Handler start(Map<String, String> settings) {
        return request -> {
            double grams = 0;
            for (JsonNode one : request.primary().body().path("things")) {
                if (!one.path("grams").isNumber()) {
                    return Envelope.error(request, "nobody said what the " + one.path("name").asText() + " weighs");
                }
                grams += one.path("grams").asDouble();
            }
            return grams == 0 ? Envelope.error(request, "there is nothing on the scales")
                    : Envelope.reply(request, new Aspect(Address.parse("pkg:schema/scales-reply@1.0"),
                            Envelope.body().put("grams", grams)));
        };
    }
}

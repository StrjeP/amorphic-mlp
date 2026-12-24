package dev.amorphic.front.larder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.access.Handler;
import dev.amorphic.access.Starter;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;

/** Knows what is on each shelf. It is told where the stock list is, and reads it each time it is asked. */
public final class Larder implements Starter {

    @Override
    public Handler start(Map<String, String> settings) {
        Path stock = Path.of(settings.get("stock"));
        return request -> {
            JsonNode shelf = request.primary().body().path("shelf");
            if (!shelf.isTextual()) {
                return Envelope.error(request, "say which shelf");
            }
            JsonNode has;
            try {
                has = new ObjectMapper().readTree(stock.toFile()).get(shelf.asText());
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return has == null ? Envelope.error(request, "there is no shelf called " + shelf.asText())
                    : Envelope.reply(request, new Aspect(Address.parse("pkg:schema/larder-reply@1.0"),
                            Envelope.body().put("shelf", shelf.asText()).set("has", has)));
        };
    }
}

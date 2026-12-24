package dev.amorphic.making.larder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.access.Handler;
import dev.amorphic.access.Starter;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Map;

/** Knows what is on each shelf, from a stock list that it is told the path of. */
public final class Larder implements Starter {

    /** The stock list it was last given the path of. */
    public static volatile Path stockList;

    @Override
    public Handler start(Map<String, String> settings) {
        stockList = Path.of(settings.get("stock"));
        JsonNode stock;
        try {
            stock = new ObjectMapper().readTree(stockList.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return request -> {
            String shelf = request.primary().body().path("shelf").asText();
            JsonNode has = stock.get(shelf);
            return has == null ? Envelope.error(request, "there is no shelf called " + shelf)
                    : Envelope.reply(request, new Aspect(Address.parse("pkg:schema/shelves@1.0"),
                            Envelope.body().put("shelf", shelf).set("has", has)));
        };
    }
}

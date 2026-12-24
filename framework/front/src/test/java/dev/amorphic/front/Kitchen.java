package dev.amorphic.front;

import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.front.larder.Larder;
import dev.amorphic.front.scales.Scales;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Two modules, and how to ask them. */
final class Kitchen {

    static final String LARDER_REQUEST = """
            { "type": "object", "required": ["shelf"], "additionalProperties": false,
              "properties": { "shelf": { "type": "string" } } }
            """;
    static final String SCALES_REQUEST = """
            { "type": "object", "required": ["things"], "additionalProperties": false,
              "properties": { "things": { "type": "array", "items": { "type": "object" } } } }
            """;
    static final RestForm SHELF = RestForm.of(Address.parse("pkg:schema/larder-request@1.0"), LARDER_REQUEST);
    static final RestForm THINGS = RestForm.of(Address.parse("pkg:schema/scales-request@1.0"), SCALES_REQUEST);
    /** Only this computer can reach it, on whichever port is free. */
    static final InetSocketAddress HERE = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);

    private Kitchen() {}

    static Handler larder(Path dir) throws IOException {
        Path stock = Files.writeString(dir.resolve("stock.json"), """
                { "top": ["flour", "jam"], "jam & bread, 50% off": ["toast"], "crème brûlée": [] }
                """);
        return new Larder().start(Map.of("stock", stock.toString()));
    }

    static Handler scales() {
        return new Scales().start(Map.of());
    }

    static HttpResponse<String> send(HttpRequest.Builder request) {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    static String get(String url) {
        HttpResponse<String> r = send(HttpRequest.newBuilder(URI.create(url)));
        return r.statusCode() + " " + r.body();
    }

    static String post(URI url, String body) {
        HttpResponse<String> r = send(HttpRequest.newBuilder(url).POST(HttpRequest.BodyPublishers.ofString(body)));
        return r.statusCode() + " " + r.body();
    }
}

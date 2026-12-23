package dev.amorphic.governor;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.inventory.Json;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Sends an approved catalogue change to the app's {@code POST /admin/catalogue/changes}, as the governor service. */
public final class HttpCatalogueSink implements CatalogueSink {

    private final String appUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .version(HttpClient.Version.HTTP_1_1).build();

    public HttpCatalogueSink(String appUrl) {
        this.appUrl = appUrl.endsWith("/") ? appUrl.substring(0, appUrl.length() - 1) : appUrl;
    }

    @Override
    public Result append(String catalogue, String entry, Map<String, JsonNode> aspects, String note) {
        var body = Json.MAPPER.createObjectNode().put("catalogue", catalogue).put("entry", entry);
        if (note != null) {
            body.put("note", note);
        }
        var a = body.putObject("aspects");
        aspects.forEach(a::set);
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(appUrl + "/admin/catalogue/changes"))
                    .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonNode n = Json.MAPPER.readTree(r.body());
            return n.path("added").asBoolean(false) ? new Accepted(n.path("changeNumber").asText())
                    : new Refused(n.path("reason").asText("the app answered " + r.statusCode()));
        } catch (Exception e) {
            return new Refused("cannot reach the app at " + appUrl + ": " + e.getMessage());
        }
    }
}

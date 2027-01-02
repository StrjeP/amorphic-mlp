package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.expectation.EvalRunLog;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The inventory's sources when it runs as its own service: the demo app's live address table
 * ({@code GET /admin/address-table}), evidence ({@code GET /evidence}) and the catalogue it is using
 * ({@code GET /catalogue}), read over HTTP.
 */
public final class HttpSources {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private HttpSources() {}

    public static Sources.Routing routing(String appUrl) {
        String target = Http.base(appUrl) + "/admin/address-table";
        return () -> {
            JsonNode applied = Json.MAPPER.readTree(read(target));
            return routingView(applied.get("generation").asLong(), applied.path("source").asText(null),
                    applied.path("table").path("capabilities"));
        };
    }

    public static Sources.Evidence evidence(String appUrl) {
        String target = Http.base(appUrl) + "/evidence";
        return () -> Json.MAPPER.readValue(read(target), EvidenceView.class);
    }

    /** The listing of the catalogue the app is using, and the state of its cache ({@code GET /catalogue}). */
    public static Sources.Catalogues catalogue(String appUrl) {
        String target = Http.base(appUrl) + "/catalogue";
        return () -> CatalogueView.read(read(target));
    }

    /** How each running version did on the test cases it was sent, as the app recorded it ({@code GET /eval-runs}). */
    public static Sources.Runs runs(String appUrl) {
        String target = Http.base(appUrl) + "/eval-runs";
        return () -> {
            List<EvalRunLog.Entry> out = new ArrayList<>();
            Json.MAPPER.readTree(read(target)).forEach(n -> out.add(EvalRunLog.Entry.read(n)));
            return out;
        };
    }

    /** Reads an address table's {@code capabilities} (as JSON) into the roles it routes. */
    public static RoutingView routingView(long generation, String source, JsonNode capabilities) {
        List<RoutingView.Role> roles = new ArrayList<>();
        for (Map.Entry<String, JsonNode> c : capabilities.properties()) {
            for (String role : List.of("serve", "shadow", "canary")) {
                JsonNode r = c.getValue().get(role);
                if (r == null || r.isNull()) {
                    continue;
                }
                JsonNode b = r.path("binding");
                roles.add(new RoutingView.Role(c.getKey(), role, r.path("address").asText(null),
                        b.path("type").asText(null), b.hasNonNull("url") ? b.get("url").asText() : null,
                        r.hasNonNull("weight") ? r.get("weight").asInt() : null));
            }
        }
        return new RoutingView(generation, source, roles);
    }

    private static String read(String target) throws Exception {
        Http.Response r;
        try {
            r = Http.get(target, TIMEOUT);
        } catch (Exception e) {
            throw new IllegalStateException(target + ": " + Http.why(e, TIMEOUT));
        }
        if (r.status() != 200) {
            throw new IllegalStateException(target + " answered HTTP " + r.status());
        }
        return r.body();
    }
}

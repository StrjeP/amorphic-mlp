package dev.amorphic.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** Asks {@code GET {url}/meta} who answers there: its address (or, as written before, its identity) and what it realises. */
public final class HttpMetaProbe implements Sources.Meta {

    @Override
    public MetaCheck ask(String url, Duration timeout) {
        String target = Http.base(url) + "/meta";
        Http.Response r;
        try {
            r = Http.get(target, timeout);
        } catch (Exception e) {
            return MetaCheck.noAnswer(target + ": " + Http.why(e, timeout));
        }
        if (r.status() != 200) {
            return MetaCheck.noAnswer(target + " answered HTTP " + r.status() + ", so it can't say who it is");
        }
        try {
            JsonNode meta = Json.MAPPER.readTree(r.body());
            String identity = (meta.hasNonNull("address") ? meta.path("address") : meta.path("identity")).asText(null);
            String realises = meta.path("realises").asText(null);
            if (identity == null || realises == null) {
                return MetaCheck.noAnswer(target + " didn't say both its address and what it realises");
            }
            return MetaCheck.answered(identity, realises);
        } catch (Exception e) {
            return MetaCheck.noAnswer(target + " didn't answer with JSON");
        }
    }
}

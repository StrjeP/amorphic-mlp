package dev.amorphic.delivery;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Quality;
import java.time.Instant;

/**
 * One delivery: {@code dataset} landed at {@code location} in {@code environment} for {@code cycle}, made by a run
 * ({@code run}, the outcome request's envelope id) of {@code recipe}, at {@code at}, carrying the quality facts of
 * that run. Which environment a recipe delivers to follows its stage: the published recipe to {@value #LIVE}, a
 * recipe widened to shadow to {@value #SHADOW}.
 */
public record Delivery(Address location, String environment, String cycle, Dataset dataset, Address recipe,
        String run, Instant at, Quality quality) {

    public static final String LIVE = "live";
    public static final String SHADOW = "shadow";

    public Delivery {
        if (location == null || !"location".equals(location.kind())) {
            throw new IllegalArgumentException("a delivery lands at a location, pkg:location/<name>; got " + location);
        }
        if (environment == null || cycle == null || dataset == null || at == null) {
            throw new IllegalArgumentException("a delivery names its environment, cycle, dataset and time");
        }
        quality = quality == null ? Quality.NONE : quality;
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode().put("location", location.toString())
                .put("environment", environment).put("cycle", cycle);
        o.set("dataset", dataset.json());
        o.put("recipe", recipe == null ? null : recipe.toString()).put("run", run).put("at", at.toString());
        o.set("quality", quality.json());
        return o;
    }

    public static Delivery read(JsonNode n) {
        String recipe = n.path("recipe").asText(null);
        return new Delivery(Address.parse(n.path("location").asText()), n.path("environment").asText(null),
                n.path("cycle").asText(null), Dataset.read(n.path("dataset")),
                recipe == null ? null : Address.parse(recipe), n.path("run").asText(null),
                Instant.parse(n.path("at").asText()), Quality.read(n.path("quality")));
    }
}

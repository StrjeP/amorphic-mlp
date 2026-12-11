package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Version;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.expectation.Differs;
import dev.amorphic.expectation.Expectation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A fix that is meant to differ (slice 9). Reporting finds that the sum counts a refund as a sale, once the tills send
 * refunds in the same files. Its fix is a new version of its step, {@code reporting-sum-by-region@1.1}, published with
 * the same contract; and a new version of the outcome, the recipe serving with its sum asking for exactly that
 * version, which says where it differs: in words, in the {@code sales} column, and by a rule over the orders
 * ({@code refund = true}). The outcome version goes on trial in shadow, as the planner's did, to be compared night by
 * night against what the recipe serving delivers, and published only once it differs from it as declared.
 */
public final class Fixes {

    static final String REPORTING = "reporting";
    static final Address SUM = Address.parse("pkg:pipeline/reporting-sum-by-region");
    static final Address SUM_FIXED = Address.parse("pkg:pipeline/reporting-sum-by-region@1.1?lang=java");
    static final Address SUM_FIXED_EXACTLY = Address.parse("pkg:pipeline/reporting-sum-by-region@1.1");

    private static final JsonNodeFactory F = JsonNodeFactory.instance;

    private final FileCatalogue published;
    private final FileCatalogue workshop;
    private final Deliveries deliveries;

    public Fixes(FileCatalogue published, FileCatalogue workshop, Deliveries deliveries) {
        this.published = published;
        this.workshop = workshop;
        this.deliveries = deliveries;
    }

    /** What adding the fix did: the step's version and the outcome's, each with the catalogue change it made. */
    public record Added(String step, String stepChange, String outcome, String outcomeChange, String differs) {}

    /** Adds Reporting's refund fix: the step's new version, published, and the outcome's, on trial in shadow. */
    public synchronized Added refunds() {
        published.check();
        workshop.check();
        Address serving = deliveries.servingRecipe();
        if (serving == null) {
            throw new IllegalStateException("no recipe serves the report to fix");
        }
        Entry fixed = Stream.concat(published.current().entries().stream(), workshop.current().entries().stream())
                .filter(e -> e.address().equals(SUM_FIXED)).findFirst().orElse(null);
        String stepChange = "already there";
        if (fixed == null) {
            Entry sum = published.current().entries().stream()
                    .filter(e -> e.address().equals(Address.parse("pkg:pipeline/reporting-sum-by-region@1.0?lang=java")))
                    .findFirst().orElseThrow();
            Map<String, JsonNode> aspects = new LinkedHashMap<>();
            for (String name : List.of("placement", "contract", "cost", "fusion")) {
                if (sum.aspects().containsKey(name)) {
                    aspects.put(name, sum.aspects().get(name).body());
                }
            }
            stepChange = added(published.append(REPORTING, SUM_FIXED, aspects,
                    "Fixes 1.0, which counted a refund as a sale: subtracts it. Reads true, yes or y as a refund."));
        }
        Address outcome = nextMinor();
        Map<String, JsonNode> aspects = new LinkedHashMap<>();
        aspects.put("about", F.objectNode().put("description", "The night's sales by region, for the board, with"
                + " refunds subtracted from sales."));
        aspects.put("recipe", withFixedSum(recipe(serving)));
        aspects.put("visibility", F.objectNode().put("stage", "shadow"));
        Differs differs = new Differs("Refunds are subtracted from sales, not counted as sales.", List.of("sales"),
                "refund = true", List.of());
        aspects.put("differs", differs.json());
        Expectation live = deliveries.expectation(serving);
        ObjectNode expectation = F.objectNode();
        if (live != null) {
            ArrayNode quality = expectation.putArray("quality");
            live.quality().forEach(quality::add);
            expectation.set("deadline", live.json().path("deadline"));
        }
        expectation.putArray("happy").add("promote");
        expectation.putArray("unhappy").add("tell-owners").add("hold");
        expectation.putObject("match").put("runs", 3);
        aspects.put("expectation", expectation);
        String outcomeChange = added(workshop.append(REPORTING, outcome, aspects, "Reporting's refund fix, on trial in"
                + " shadow beside " + serving.version().orElseThrow() + ": meant to differ in sales, where refunds are."));
        return new Added(SUM_FIXED.toString(), stepChange, outcome.toString(), outcomeChange, differs.description()
                + " Columns: sales. Rule: " + differs.rule() + ".");
    }

    private static String added(FileCatalogue.Appended result) {
        return switch (result) {
            case FileCatalogue.Added a -> "change " + a.position();
            case FileCatalogue.Refused r -> throw new IllegalStateException("the catalogue refused it: " + r.reason());
        };
    }

    /** The next minor of the report over every version either catalogue holds. */
    private Address nextMinor() {
        Version highest = Stream.concat(published.current().catalogue().outcomes().stream(),
                workshop.current().catalogue().outcomes().stream()).map(r -> r.address())
                .filter(a -> a.name().equals(Deliveries.REPORT)).map(a -> a.version().orElseThrow())
                .max(Version::compareTo).orElseThrow();
        return Address.parse("pkg:outcome/" + Deliveries.REPORT + "@" + highest.part(0) + "."
                + (highest.part(1) + 1));
    }

    private JsonNode recipe(Address serving) {
        return Stream.concat(workshop.current().entries().stream(), published.current().entries().stream())
                .filter(e -> e.address().equals(serving)).filter(e -> e.aspects().containsKey("recipe"))
                .map(e -> e.aspects().get("recipe").body()).reduce((a, b) -> b).orElseThrow();
    }

    /** The recipe with its sum asking for the fixed version exactly. */
    private static JsonNode withFixedSum(JsonNode recipe) {
        ObjectNode copy = recipe.deepCopy();
        for (JsonNode step : copy.path("steps")) {
            Address capability = Address.parse(step.path("capability").asText());
            if (capability.kind().equals(SUM.kind()) && capability.name().equals(SUM.name())) {
                ((ObjectNode) step).put("capability", SUM_FIXED_EXACTLY.toString());
                if (step.has("planned")) {
                    ((ObjectNode) step).put("planned", SUM_FIXED.toString());
                }
            }
        }
        return copy;
    }
}

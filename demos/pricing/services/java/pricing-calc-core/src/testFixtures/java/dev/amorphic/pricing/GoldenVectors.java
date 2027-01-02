package dev.amorphic.pricing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The test cases of the newest version of the specification (demos/pricing/run/cases), which the system also sends to what
 * is running. Gradle passes the file's path as the pricing.cases property.
 */
public final class GoldenVectors {

    public record Case(String name, String amount, String from, String to, String expected) {
        @Override
        public String toString() {
            return amount + " " + from + "->" + to + " = " + expected + " (" + name + ")";
        }
    }

    private GoldenVectors() {}

    public static List<Case> load() {
        String path = System.getProperty("pricing.cases");
        if (path == null) {
            throw new IllegalStateException("system property pricing.cases is not set");
        }
        try {
            JsonNode root = new ObjectMapper().readTree(Path.of(path).toFile());
            List<Case> cases = new ArrayList<>();
            for (JsonNode c : root.get("cases")) {
                JsonNode ask = c.get("ask");
                cases.add(new Case(c.get("slice").asText(), ask.get("amount").asText(), ask.get("from").asText(),
                        ask.get("to").asText(), c.get("answer").get("amount").asText()));
            }
            if (cases.isEmpty()) {
                throw new IllegalStateException("there are no cases in " + path);
            }
            return cases;
        } catch (IOException e) {
            throw new IllegalStateException("cannot read the cases in " + path, e);
        }
    }
}

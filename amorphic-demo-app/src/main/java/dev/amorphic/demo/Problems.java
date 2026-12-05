package dev.amorphic.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.planner.Clause;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What the planner can be asked to plan for, from {@code problems.yaml}: each problem's have and want, in the terms of
 * the catalogue's contracts, and the outcome a plan for it becomes a recipe of. Read on every request, so an edit
 * applies straight away.
 */
record Problems(Path file) {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    /** One problem: the outcome's name, the schema of its input and its description; have and want. */
    record Problem(String name, Address outcome, Address input, String description, Map<String, Clause> have,
            Set<Clause> want) {}

    Optional<Problem> find(String name) throws IOException {
        JsonNode p = YAML.readTree(Files.readString(file)).path("problems").path(name);
        if (p.isMissingNode()) {
            return Optional.empty();
        }
        Map<String, Clause> have = new LinkedHashMap<>();
        p.path("have").properties().forEach(e -> have.put(e.getKey(), Clause.parse(e.getValue().asText())));
        Set<Clause> want = new LinkedHashSet<>();
        p.path("want").forEach(w -> want.add(Clause.parse(w.asText())));
        return Optional.of(new Problem(name, Address.parse(p.path("outcome").asText()),
                Address.parse(p.path("input").asText()), p.path("description").asText(null), have, want));
    }

    Set<String> names() throws IOException {
        Set<String> names = new LinkedHashSet<>();
        YAML.readTree(Files.readString(file)).path("problems").fieldNames().forEachRemaining(names::add);
        return names;
    }
}

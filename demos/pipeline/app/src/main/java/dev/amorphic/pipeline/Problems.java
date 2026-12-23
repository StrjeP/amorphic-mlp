package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** What the planner can be asked about, from {@code problems.yaml}: what an outcome starts from and must reach. */
public final class Problems {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private final Path file;

    public Problems(Path file) {
        this.file = file;
    }

    /** One problem as written: what is held at the start, what is wanted, and the costs that matter, in order. */
    public record Spec(String name, Map<String, Clause> have, Set<Clause> want, List<String> weigh) {

        /** The same, starting from {@code held} too: something the records say we have, and the file can't. */
        Spec with(String field, Clause held) {
            Map<String, Clause> more = new LinkedHashMap<>(have);
            more.put(field, held);
            return new Spec(name, more, want, weigh);
        }

        /** The same, without {@code field} to start from. */
        Spec without(String field) {
            Map<String, Clause> less = new LinkedHashMap<>(have);
            less.remove(field);
            return new Spec(name, less, want, weigh);
        }

        /**
         * The problem over {@code catalogue}'s actions. Every step runs in this one app, so every catalogued version
         * is available; the planner still leaves out what is withdrawn or planned.
         */
        public Problem over(CatalogueCopy catalogue) {
            List<Action> actions = catalogue.catalogue().actions();
            Set<Address> available = actions.stream().map(Action::address).collect(Collectors.toSet());
            // Every step runs in the app, so all of them are in-process: steps that work row by row can share a pass.
            return new Problem(name, have, want, actions, available, catalogue.changeNumber(), weigh, List.of(), available);
        }
    }

    /** The problem named {@code name}: an outcome's name, such as {@code daily-sales-report}. */
    public Spec get(String name) {
        JsonNode p;
        try {
            p = YAML.readTree(Files.readString(file)).path("problems").path(name);
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + file, e);
        }
        if (p.isMissingNode()) {
            throw new IllegalArgumentException("problems.yaml says nothing about " + name);
        }
        Map<String, Clause> have = new LinkedHashMap<>();
        p.path("have").properties().forEach(e -> have.put(e.getKey(), Clause.parse(e.getValue().asText())));
        Set<Clause> want = new LinkedHashSet<>();
        p.path("want").forEach(w -> want.add(Clause.parse(w.asText())));
        List<String> weigh = new ArrayList<>();
        p.path("weigh").forEach(w -> weigh.add(w.asText()));
        return new Spec(name, have, want, weigh);
    }
}

package dev.amorphic.planner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * A plan: what it is for ({@code name}), what it starts from and must reach, the pinned action versions in the order
 * they run, and the catalogue they were chosen from.
 *
 * <p>A plan is addressed like a topology: {@code pkg:plan/<name>?hash=<sha-256 of its content>}, so the same plan
 * always has the same address. The content is the name, have, want and steps. The catalogue version is recorded but
 * is not part of it: a pinned version's contract never changes (the catalogue refuses that), so the steps already fix
 * every contract, and an unrelated catalogue edit doesn't make a new plan.
 */
public record Plan(String name, Map<String, Clause> have, Set<Clause> want, List<Action> steps,
        String catalogueVersion) {

    public static final String KIND = "plan";

    private static final ObjectMapper CANONICAL = new ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    public Plan {
        Address.of(KIND, name); // a bad name fails here
        have = Map.copyOf(have);
        want = Set.copyOf(want);
        steps = List.copyOf(steps);
    }

    /** The plan for {@code problem} with these steps. */
    public static Plan of(Problem problem, List<Action> steps) {
        return new Plan(problem.name(), problem.have(), problem.want(), steps, problem.catalogueVersion());
    }

    public List<String> addresses() {
        return steps.stream().map(Action::toString).toList();
    }

    /** The plan's content, in a canonical form: clauses as text, want sorted, steps in order. */
    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        o.put("name", name);
        ObjectNode h = o.putObject("have");
        have.forEach((field, clause) -> h.put(field, clause.toString()));
        ArrayNode w = o.putArray("want");
        new TreeSet<>(want).forEach(c -> w.add(c.toString()));
        ArrayNode s = o.putArray("steps");
        steps.forEach(a -> s.add(a.address().toString()));
        return o;
    }

    /** A hash (SHA-256, hex) of the canonical content. */
    public String id() {
        try {
            byte[] canonical = CANONICAL.writeValueAsBytes(CANONICAL.treeToValue(json(), Object.class));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
        } catch (NoSuchAlgorithmException | JsonProcessingException e) {
            throw new IllegalStateException("cannot hash plan", e);
        }
    }

    /** {@code pkg:plan/<name>?hash=<id>}. */
    public Address address() {
        return Address.parse("pkg:" + KIND + "/" + name + "?hash=" + id());
    }

    /**
     * Checks the plan against the problem, whoever made it: it starts from what the problem has and reaches what it
     * wants, each step is a version the planner may use, each step's requires hold when it runs, and at the end every
     * want holds. No faults means the plan works.
     */
    public List<String> faults(Problem problem) {
        List<String> faults = new ArrayList<>();
        if (!have.equals(problem.have()) || !want.equals(problem.want())) {
            faults.add("the plan is for a different have or want than the problem");
        }
        List<Action> usable = problem.usable();
        Facts held = Facts.of(problem.have().values());
        for (int i = 0; i < steps.size(); i++) {
            Action step = steps.get(i);
            String at = "step " + (i + 1) + ", " + step + ", ";
            if (!usable.contains(step)) {
                faults.add(at + "is not a version the planner may use (not catalogued, withdrawn, planned,"
                        + " not available, or not the highest of its major)");
                continue;
            }
            List<Clause> lacking = held.unsatisfied(step.contract().required());
            if (!lacking.isEmpty()) {
                faults.add(at + "requires " + Facts.text(lacking) + ", which nothing earlier ensures");
            }
            held = held.with(step.contract().ensured());
        }
        List<Clause> notReached = held.unsatisfied(problem.want());
        if (!notReached.isEmpty()) {
            faults.add("the plan ends without " + Facts.text(notReached));
        }
        return faults;
    }
}

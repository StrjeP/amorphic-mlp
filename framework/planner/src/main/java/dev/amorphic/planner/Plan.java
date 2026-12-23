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
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A plan: what it is for ({@code name}), what it starts from and must reach, the pinned action versions in the order
 * they run, the dataset each step is given in each field, and the catalogue they were chosen from.
 *
 * <p>Each step is named after its action ({@code prove}), with {@code -2}, {@code -3} when an action runs again on
 * other data (washing a second pan). A dataset is named by where it comes from, {@code input.<field>} or
 * {@code <step>.<field>}. Where {@code with} doesn't say, or a step's entry is empty, the step is given the usual
 * choice: for each field, the latest dataset that satisfies it (the most worked-on), no dataset twice.
 *
 * <p>A plan is addressed like a topology: {@code pkg:plan/<name>?hash=<sha-256 of its content>}, so the same plan
 * always has the same address. The content is the name, have, want and steps, plus the datasets given wherever they
 * aren't the usual choice. The catalogue's change number is recorded but is not part of it: a pinned version's contract never
 * changes (the catalogue refuses that), so the steps already fix every contract, and an unrelated catalogue edit
 * doesn't make a new plan.
 */
public record Plan(String name, Map<String, Clause> have, Set<Clause> want, List<Action> steps,
        String catalogueChangeNumber, List<Map<String, String>> with, List<Bundle> bundles) {

    public static final String KIND = "plan";

    private static final ObjectMapper CANONICAL = new ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    public Plan(String name, Map<String, Clause> have, Set<Clause> want, List<Action> steps, String catalogueChangeNumber) {
        this(name, have, want, steps, catalogueChangeNumber, List.of());
    }

    public Plan(String name, Map<String, Clause> have, Set<Clause> want, List<Action> steps, String catalogueChangeNumber,
            List<Map<String, String>> with) {
        this(name, have, want, steps, catalogueChangeNumber, with, List.of());
    }

    public Plan {
        Address.of(KIND, name); // a bad name fails here
        have = Map.copyOf(have);
        want = Set.copyOf(want);
        steps = List.copyOf(steps);
        List<Map<String, String>> given = with == null ? List.of() : with;
        if (given.size() > steps.size()) {
            throw new IllegalArgumentException("the plan gives datasets for more steps than it has");
        }
        Walk walk = walk(have, steps, given);
        with = walk.with().stream().map(m -> Map.copyOf(new TreeMap<>(m))).toList();
        bundles = bundles == null ? List.of() : List.copyOf(bundles);
        Set<String> inBundles = new java.util.HashSet<>();
        for (Bundle b : bundles) {
            for (String part : b.parts()) {
                if (!walk.names().contains(part) || !inBundles.add(part)) {
                    throw new IllegalArgumentException("bundle " + b.address() + " names " + part
                            + ", which is not a step of the plan or is in another bundle");
                }
            }
        }
    }

    /** The plan for {@code problem} with these steps, as the planner found them. */
    static Plan found(Problem problem, List<Planner.Found> found) {
        return new Plan(problem.name(), problem.have(), problem.want(), found.stream().map(Planner.Found::action).toList(),
                problem.catalogueChangeNumber(), found.stream().map(Planner.Found::with).toList()).fused(problem);
    }

    /** The plan for {@code problem} with these steps, each given the usual choice of datasets. */
    public static Plan of(Problem problem, List<Action> steps) {
        return new Plan(problem.name(), problem.have(), problem.want(), steps, problem.catalogueChangeNumber());
    }

    /**
     * This plan with its steps fused wherever they can share a pass ({@link Bundle}): the same steps, run as fewer
     * passes. The planner gives back plans fused.
     */
    public Plan fused(Problem problem) {
        Plan plain = new Plan(name, have, want, steps, catalogueChangeNumber, with);
        return new Plan(name, have, want, steps, catalogueChangeNumber, with, Bundle.find(plain, problem));
    }

    /** The bundle step {@code name} is a part of, if any. */
    public Optional<Bundle> bundleOf(String name) {
        return bundles.stream().filter(b -> b.parts().contains(name)).findFirst();
    }

    /** What the plan costs by the catalogue: every step's cost, added up, each bundle costing what it does in place of its parts. */
    public Cost cost() {
        List<String> names = names();
        Cost cost = bundles.stream().map(Bundle::cost).reduce(Cost.NONE, Cost::plus);
        for (int i = 0; i < steps.size(); i++) {
            if (bundleOf(names.get(i)).isEmpty()) {
                cost = cost.plus(steps.get(i).cost());
            }
        }
        return cost;
    }

    public List<String> addresses() {
        return steps.stream().map(Action::toString).toList();
    }

    /** Each step's name, in order. */
    public List<String> names() {
        return walk(have, steps, with).names();
    }

    /** What is held once every step has run, or as far as the plan gets. */
    public Datasets held() {
        return walk(have, steps, with).held();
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
        // Only a fused plan names its bundles, so a plan with none keeps its address.
        if (!bundles.isEmpty()) {
            ArrayNode bs = o.putArray("bundles");
            bundles.forEach(b -> b.parts().forEach(bs.addArray()::add));
        }
        // Only an unusual choice of datasets is part of the content, so a plan that makes none keeps its address.
        Walk walk = walk(have, steps, with);
        if (!walk.usual().equals(walk.with())) {
            ArrayNode ws = o.putArray("with");
            for (int i = 0; i < steps.size(); i++) {
                ObjectNode step = ws.addObject();
                if (!walk.with().get(i).equals(walk.usual().get(i))) {
                    new TreeMap<>(walk.with().get(i)).forEach(step::put);
                }
            }
        }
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
     * wants, each step is a version the planner may use, each step is given datasets that hold what it requires, and
     * at the end every want holds. No faults means the plan works.
     */
    public List<String> faults(Problem problem) {
        List<String> faults = new ArrayList<>();
        if (!have.equals(problem.have()) || !want.equals(problem.want())) {
            faults.add("the plan is for a different have or want than the problem");
        }
        List<Action> usable = problem.usable();
        for (int i = 0; i < steps.size(); i++) {
            if (!usable.contains(steps.get(i))) {
                faults.add("step " + (i + 1) + ", " + steps.get(i) + ", is not a version the planner may use (not"
                        + " catalogued, withdrawn, planned, not available, or not the highest of its major)");
            }
        }
        Walk walk = walk(have, steps, with);
        walk.fault().ifPresent(faults::add);
        for (Rested r : walk.rested()) {
            if (!problem.mayRelyOn(r.check(), r.found())) {
                faults.add("step " + (r.index() + 1) + ", " + r.check() + ", rests on finding " + r.found().source()
                        + " " + r.found().condition() + ": nothing earlier makes it so, and no run shows the check"
                        + " passes on such data");
            }
        }
        if (!bundles.isEmpty()) {
            List<Bundle> possible = Bundle.find(new Plan(name, have, want, steps, catalogueChangeNumber, with), problem);
            for (Bundle b : bundles) {
                if (!possible.contains(b)) {
                    faults.add("the steps " + String.join(", ", b.parts()) + " can't share a pass: each must say it"
                            + " can (fusion), run in-process, and take the rows the one before gives back, which go"
                            + " nowhere else");
                }
            }
        }
        if (walk.fault().isEmpty()) {
            List<Clause> notReached = walk.held().facts().unsatisfied(problem.want());
            if (!notReached.isEmpty()) {
                faults.add("the plan ends without " + Facts.text(notReached));
            }
        }
        return faults;
    }

    /**
     * The plan run on paper: each step's name, the datasets it was given (as recorded, or the usual choice), the usual
     * choice at that point, and what is held after. Stops at the first step that can't run, naming it.
     */
    private record Walk(List<String> names, List<Map<String, String>> with, List<Map<String, String>> usual,
            Datasets held, Optional<String> fault, List<Rested> rested) {}

    /** Step {@code index} (from 0), a check, found a fact nothing earlier claimed. */
    private record Rested(int index, Action check, Datasets.Found found) {}

    private static Walk walk(Map<String, Clause> have, List<Action> steps, List<Map<String, String>> given) {
        Datasets held = Datasets.of(have);
        List<String> names = new ArrayList<>();
        List<Map<String, String>> with = new ArrayList<>();
        List<Map<String, String>> usual = new ArrayList<>();
        Optional<String> fault = Optional.empty();
        List<Rested> rested = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            Action step = steps.get(i);
            String name = Datasets.stepName(step, names);
            names.add(name);
            Map<String, String> u = held.usual(step).orElse(Map.of());
            Map<String, String> g = i < given.size() && !given.get(i).isEmpty() ? given.get(i) : u;
            usual.add(u);
            with.add(g);
            if (fault.isPresent()) {
                continue;
            }
            List<Clause> lacking = new ArrayList<>();
            for (Map.Entry<String, Clause> r : step.contract().requires().entrySet()) {
                String source = g.get(r.getKey());
                if (source == null || held.get(source).filter(r.getValue()::heldBy).isEmpty()) {
                    lacking.add(r.getValue());
                }
            }
            if (!lacking.isEmpty() || g.values().stream().distinct().count() < g.size()) {
                fault = Optional.of("step " + (i + 1) + ", " + step + ", " + (lacking.isEmpty()
                        ? "is given the same dataset in two fields"
                        : "requires " + Facts.text(lacking) + ", which nothing earlier ensures"));
                continue;
            }
            Datasets.Applied applied = held.apply(name, step, g);
            for (Datasets.Found f : applied.found()) {
                rested.add(new Rested(i, step, f));
            }
            held = applied.after();
        }
        return new Walk(names, with, usual, held, fault, List.copyOf(rested));
    }
}

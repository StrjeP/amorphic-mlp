package dev.amorphic.composer;

import com.fasterxml.jackson.annotation.JsonProperty;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Candidate;
import dev.amorphic.addressing.Visibility;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How to reach an outcome (spec 04, section 4): a list of steps, each taking from the input or from earlier steps, so
 * the steps form a graph ({@link #feeds()}): steps that don't depend on each other may run at the same time
 * ({@link #waves()}). The outcome's result is the last step's output, or, with {@code result}, gathered from
 * several steps. Pass 1 has one recipe per outcome version, kept in the catalogue beside the outcome.
 *
 * @param address     the outcome, under its own kind: {@code pkg:outcome/<name>@<version>}
 * @param input       the schema of the outcome's input
 * @param description what the outcome is, in plain words
 * @param plan        the plan the recipe was made from ({@code pkg:plan/<name>?hash=...}), or null for one written
 *                    by hand. Every call a run makes is recorded with it, so evidence ties back to the plan.
 * @param visibility  who may have this recipe, and for what (stage and callers); everyone when it doesn't say. A
 *                    recipe the planner makes starts private to the planner.
 * @param result      how the result is gathered from several steps, or null when it is the last step's output
 * @param withdrawn   why the recipe was withdrawn (its entry's {@code lifecycle}), or null: a floating request skips it
 */
public record Recipe(Address address, Address input, String description, List<Step> steps, Address plan,
        Visibility visibility, Result result, String withdrawn) implements Candidate {

    public static final String KIND = "outcome";

    /**
     * One step: a capability address (any rung, resolved when the run starts), the schema of the primary aspect it is
     * sent, and how that primary aspect is built ({@code with}: its field to expression, see {@link Scope}).
     *
     * <p>With {@code each}, the step runs once for each item of a list, and its output is the list of results in
     * the same order. With {@code passThrough} as well, items meeting its condition are already done: they go on
     * unchanged and no call is made for them.
     *
     * <p>{@code planned}, in a recipe made from a plan, is the exact version the plan chose. The step still asks for
     * {@code capability} (the plan's major, which every version in it keeps the contract of), so the routing may
     * serve, shadow or canary any version within it; serving another than {@code planned} is a departure from the
     * plan, recorded as evidence. Null in a recipe written by hand.
     *
     * <p>{@code bundle}, in a recipe made from a fused plan, names the bundle the step is a part of
     * ({@code pkg:bundle/...}): its parts run as one pass over their data where each can ({@link Fusible}), and one
     * by one otherwise.
     *
     * <p>A step may need another recipe's result instead of a capability ({@link #needsRecipe}): its {@code capability}
     * is then an outcome, {@code pkg:outcome/<name>}. It says what is needed, and not how that is made (spec 10,
     * section 5).
     */
    public record Step(String name, Address capability, Address schema, String each,
            @JsonProperty("pass-through") PassThrough passThrough, Map<String, String> with, Address planned,
            Address bundle) {

        public Step(String name, Address capability, Address schema, String each, PassThrough passThrough,
                Map<String, String> with, Address planned) {
            this(name, capability, schema, each, passThrough, with, planned, null);
        }

        public Step(String name, Address capability, Address schema, String each, PassThrough passThrough,
                Map<String, String> with) {
            this(name, capability, schema, each, passThrough, with, null);
        }

        public Step {
            with = with == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(with));
            if (planned != null && capability != null && !capability.matches(planned)) {
                throw new IllegalArgumentException("step '" + name + "' asks for " + capability + " but its plan chose "
                        + planned + ", which that doesn't cover");
            }
        }

        /** Whether it needs the result of another recipe: it asks for an outcome, and the composer makes it. */
        public boolean needsRecipe() {
            return capability != null && KIND.equals(capability.kind());
        }

        public boolean fansOut() {
            return each != null;
        }

        /** The earlier steps this one takes from: the heads of its expressions, other than the input and the item. */
        public Set<String> takesFrom() {
            Set<String> out = new java.util.TreeSet<>();
            List<String> expressions = new ArrayList<>(with.values());
            if (each != null) {
                expressions.add(each);
            }
            if (passThrough != null) {
                expressions.add(passThrough.when());
                expressions.add(passThrough.equals());
            }
            expressions.forEach(e -> {
                String head = e.split("\\.")[0];
                if (!Scope.RESERVED.contains(head)) {
                    out.add(head);
                }
            });
            return out;
        }
    }

    /**
     * The result gathered from several steps: an object of the schema given, each field taken by an expression over
     * the input and the steps ({@code { bread: bake.bread, salad: toss.salad }}). The composer only gathers it;
     * it computes nothing. With {@link #WHOLE} as its only field, the result is what that expression gives, as it is
     * ({@code { "*": taste.bread }}).
     */
    public record Result(Address schema, Map<String, String> with) {

        public static final String WHOLE = "*";

        public Result {
            with = with == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(with));
            if (with.containsKey(WHOLE) && with.size() > 1) {
                throw new IllegalArgumentException("a result is one thing as it is ('" + WHOLE + "') or has fields, not both");
            }
        }
    }

    /** Items whose {@code when} equals {@code equals} need no call (both are expressions, see {@link Scope}). */
    public record PassThrough(String when, String equals) {}

    public Recipe(Address address, Address input, String description, List<Step> steps) {
        this(address, input, description, steps, null);
    }

    public Recipe(Address address, Address input, String description, List<Step> steps, Address plan) {
        this(address, input, description, steps, plan, null);
    }

    public Recipe(Address address, Address input, String description, List<Step> steps, Address plan,
            Visibility visibility) {
        this(address, input, description, steps, plan, visibility, null);
    }

    public Recipe(Address address, Address input, String description, List<Step> steps, Address plan,
            Visibility visibility, Result result) {
        this(address, input, description, steps, plan, visibility, result, null);
    }

    @Override
    public boolean isWithdrawn() {
        return withdrawn != null;
    }

    public Recipe {
        visibility = visibility == null ? Visibility.EVERYONE : visibility;
        if (plan != null && !"plan".equals(plan.kind())) {
            throw new IllegalArgumentException("the recipe for " + address + " names " + plan + " as its plan; a plan is"
                    + " pkg:plan/<name>?hash=...");
        }
        if (address == null || !KIND.equals(address.kind()) || address.version().isEmpty()) {
            throw new IllegalArgumentException("a recipe is for an outcome at an exact version, as pkg:" + KIND
                    + "/<name>@<version>; got " + address);
        }
        if (steps == null || steps.isEmpty()) {
            throw new IllegalArgumentException("the recipe for " + address + " has no steps");
        }
        steps = List.copyOf(steps);
        Set<String> earlier = new HashSet<>();
        for (Step s : steps) {
            String where = "the recipe for " + address + ", step '" + s.name() + "'";
            if (s.name() == null || s.name().isBlank() || s.name().contains(".")) {
                throw new IllegalArgumentException("the recipe for " + address + " has a step without a plain name");
            }
            if (Scope.RESERVED.contains(s.name()) || !earlier.add(s.name())) {
                throw new IllegalArgumentException(where + ": the name is reserved or used twice");
            }
            if (s.capability() == null || s.schema() == null) {
                throw new IllegalArgumentException(where + ": needs a capability and a schema");
            }
            if (s.passThrough() != null && !s.fansOut()) {
                throw new IllegalArgumentException(where + ": pass-through needs 'each'");
            }
            Set<String> known = new HashSet<>(earlier);
            known.remove(s.name());
            if (s.fansOut()) {
                Scope.check(s.each(), known, false, where);
            }
            if (s.passThrough() != null) {
                Scope.check(s.passThrough().when(), known, true, where);
                Scope.check(s.passThrough().equals(), known, true, where);
            }
            s.with().values().forEach(e -> Scope.check(e, known, s.fansOut(), where));
        }
        if (result != null) {
            String where = "the recipe for " + address + ", its result";
            if (result.schema() == null || result.with().isEmpty()) {
                throw new IllegalArgumentException(where + ": needs a schema and at least one field");
            }
            result.with().values().forEach(e -> Scope.check(e, earlier, false, where));
        } else if (steps.get(steps.size() - 1).fansOut()) {
            throw new IllegalArgumentException("the recipe for " + address
                    + ": the last step gives the result, so it can't fan out (add a step that combines them)");
        }
        checkBundles(address, steps, result);
    }

    /**
     * A bundle's parts form a chain: two or more, none fanning out, each after the first taking from the one before
     * and from no other part, and only the last taken from outside the bundle (by a step or the result), since the
     * rest give their rows to the next part and nothing else.
     */
    private static void checkBundles(Address address, List<Step> steps, Result result) {
        Map<Address, List<String>> bundles = bundles(steps);
        Map<String, Address> partOf = new LinkedHashMap<>();
        bundles.forEach((b, parts) -> parts.forEach(p -> partOf.put(p, b)));
        Map<String, Step> byName = new LinkedHashMap<>();
        steps.forEach(s -> byName.put(s.name(), s));
        bundles.forEach((b, parts) -> {
            String where = "the recipe for " + address + ", bundle " + b;
            if (parts.size() < 2) {
                throw new IllegalArgumentException(where + ": a bundle has two parts or more");
            }
            for (int i = 0; i < parts.size(); i++) {
                Step s = byName.get(parts.get(i));
                if (s.fansOut()) {
                    throw new IllegalArgumentException(where + ": '" + s.name() + "' fans out, so it can't share a pass");
                }
                if (s.needsRecipe()) {
                    throw new IllegalArgumentException(where + ": '" + s.name() + "' needs another recipe's result, so it"
                            + " can't share a pass");
                }
                Set<String> fromParts = new HashSet<>(s.takesFrom());
                fromParts.retainAll(parts);
                Set<String> expected = i == 0 ? Set.of() : Set.of(parts.get(i - 1));
                if (!fromParts.equals(expected)) {
                    throw new IllegalArgumentException(where + ": '" + s.name() + "' must take "
                            + (i == 0 ? "from no other part" : "from '" + parts.get(i - 1) + "', and no other part"));
                }
            }
        });
        List<Set<String>> takers = new ArrayList<>();
        steps.forEach(s -> takers.add(s.takesFrom().stream()
                .filter(t -> partOf.containsKey(t) && !partOf.get(t).equals(s.bundle()))
                .collect(java.util.stream.Collectors.toSet())));
        if (result != null) {
            Set<String> heads = new HashSet<>();
            result.with().values().forEach(e -> heads.add(e.split("\\.")[0]));
            takers.add(heads);
        }
        for (Set<String> taken : takers) {
            for (String t : taken) {
                Address b = partOf.get(t);
                if (b != null && !bundles.get(b).get(bundles.get(b).size() - 1).equals(t)) {
                    throw new IllegalArgumentException("the recipe for " + address + ": '" + t + "' is inside bundle "
                            + b + ", so only the next part may take from it");
                }
            }
        }
    }

    private static Map<Address, List<String>> bundles(List<Step> steps) {
        Map<Address, List<String>> m = new LinkedHashMap<>();
        steps.stream().filter(s -> s.bundle() != null)
                .forEach(s -> m.computeIfAbsent(s.bundle(), b -> new ArrayList<>()).add(s.name()));
        return m;
    }

    /** Each bundle and its parts, in step order: the steps that run as one pass where they can. */
    public Map<Address, List<String>> bundles() {
        return bundles(steps);
    }

    public String name() {
        return address.name();
    }

    /** The step called {@code name}. */
    public Step step(String name) {
        return steps.stream().filter(s -> s.name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(address + " has no step '" + name + "'"));
    }

    /** Which steps each step takes from, in step order: the recipe as a graph. */
    public Map<String, Set<String>> feeds() {
        Map<String, Set<String>> m = new LinkedHashMap<>();
        steps.forEach(s -> m.put(s.name(), s.takesFrom()));
        return m;
    }

    /**
     * The steps in waves: each wave's steps take only from the input and earlier waves, so they may run at the same
     * time. A recipe whose every step takes from the one before has one step per wave.
     */
    public List<List<String>> waves() {
        Map<String, Integer> wave = new LinkedHashMap<>();
        List<List<String>> out = new ArrayList<>();
        for (Step s : steps) {
            int w = s.takesFrom().stream().mapToInt(wave::get).max().orElse(-1) + 1;
            wave.put(s.name(), w);
            while (out.size() <= w) {
                out.add(new ArrayList<>());
            }
            out.get(w).add(s.name());
        }
        return out.stream().map(List::copyOf).toList();
    }

    /**
     * A recipe that needs itself, however far down, could never be started (spec 10, section 5): the first such loop
     * among {@code recipes}, from a recipe back to itself, or empty if there is none. A step that would accept several
     * versions is followed to each of them, since any may be chosen; a withdrawn one only counts if it is asked for
     * exactly.
     */
    public static List<Address> loop(List<Recipe> recipes) {
        Set<Address> clear = new HashSet<>();
        for (Recipe r : recipes) {
            List<Address> found = loop(r, recipes, new ArrayList<>(), clear);
            if (!found.isEmpty()) {
                return found;
            }
        }
        return List.of();
    }

    private static List<Address> loop(Recipe at, List<Recipe> recipes, List<Address> above, Set<Address> clear) {
        int before = above.indexOf(at.address());
        above.add(at.address());
        if (before >= 0) {
            return List.copyOf(above.subList(before, above.size()));
        }
        if (!clear.contains(at.address())) {
            for (Step s : at.steps()) {
                for (Recipe r : recipes) {
                    if (s.needsRecipe() && s.capability().matches(r.address())
                            && (!r.isWithdrawn() || s.capability().isPinned())) {
                        List<Address> found = loop(r, recipes, above, clear);
                        if (!found.isEmpty()) {
                            return found;
                        }
                    }
                }
            }
            clear.add(at.address());
        }
        above.removeLast();
        return List.of();
    }

    /** A loop in words: {@code a needs b, which needs a}. */
    public static String inWords(List<Address> loop) {
        StringBuilder out = new StringBuilder(loop.get(0).toString());
        for (int i = 1; i < loop.size(); i++) {
            out.append(i == 1 ? " needs " : ", which needs ").append(loop.get(i));
        }
        return out.toString();
    }

    /** The order of the steps by name, for messages. */
    public Map<String, Integer> order() {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < steps.size(); i++) {
            m.put(steps.get(i).name(), i);
        }
        return m;
    }
}

package dev.amorphic.planner;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * What is held at a point in a plan, dataset by dataset (decision 18 of the data pipeline plan). A dataset is known by
 * where it comes from: a field of the input ({@code input.flour}) or of a step's output ({@code prove.dough}), the
 * same expressions a recipe uses. A step that gives one thing back, with no field for it, names it alone
 * ({@code prove}, {@link Contract#WHOLE}). Facts belong to a dataset, not to a schema: washing one pan doesn't wash the other.
 *
 * <p>Datasets are kept in the order they appeared, so the latest (the most worked-on) can be preferred. Nothing is
 * ever taken away: a check or an update adds conditions to the dataset it was sent, a transform adds a new dataset.
 * Each condition also remembers where it came from, and whether a check found it or a step claimed it, for
 * explanations; that takes no part in equality.
 */
public final class Datasets {

    /**
     * Where a condition held on a dataset came from: the step that ensured it, the transforms that kept it since, and
     * whether it was {@code found} by a check (it holds on runs where the check passed) rather than claimed by a step
     * that makes it so (it holds on every run).
     */
    public record Origin(String ensuredBy, List<String> keptBy, boolean found) {
        public Origin {
            keptBy = List.copyOf(keptBy);
        }

        public Origin(String ensuredBy, List<String> keptBy) {
            this(ensuredBy, keptBy, false);
        }

        Origin keptBy(String step) {
            List<String> more = new ArrayList<>(keptBy);
            more.add(step);
            return new Origin(ensuredBy, more, found);
        }
    }

    /** Where every input dataset's conditions come from. */
    public static final String INPUT = "input";

    private final LinkedHashMap<String, Clause> held;
    private final Map<String, Map<String, Origin>> origins;
    /** A check's output under its own name ({@code <step>.<field>}) is the dataset it was sent: name to dataset. */
    private final Map<String, String> aliases;

    private Datasets(LinkedHashMap<String, Clause> held, Map<String, Map<String, Origin>> origins,
            Map<String, String> aliases) {
        this.held = held;
        this.origins = origins;
        this.aliases = aliases;
    }

    /** What the input holds: each field is a dataset of its own, {@code input.<field>}. */
    public static Datasets of(Map<String, Clause> have) {
        LinkedHashMap<String, Clause> held = new LinkedHashMap<>();
        Map<String, Map<String, Origin>> origins = new LinkedHashMap<>();
        new java.util.TreeMap<>(have).forEach((field, clause) -> {
            String source = INPUT + "." + field;
            held.put(source, clause);
            Map<String, Origin> o = new LinkedHashMap<>();
            clause.conditions().forEach(c -> o.put(c, new Origin(INPUT, List.of())));
            origins.put(source, o);
        });
        return new Datasets(held, origins, Map.of());
    }

    /** Every dataset and what it holds, oldest first. */
    public Map<String, Clause> all() {
        return Collections.unmodifiableMap(held);
    }

    /**
     * What {@code source} holds. A check's output, named as a recipe names it ({@code cleaning-check.orders}), is the
     * dataset the check was sent.
     */
    public Optional<Clause> get(String source) {
        return Optional.ofNullable(held.get(resolve(source)));
    }

    /** The dataset {@code source} names: itself, or for a check's output, the dataset the check was sent. */
    public String resolve(String source) {
        return aliases.getOrDefault(source, source);
    }

    /** Where {@code condition}, held on {@code source}, came from. */
    public Optional<Origin> origin(String source, String condition) {
        return Optional.ofNullable(origins.getOrDefault(resolve(source), Map.of()).get(condition));
    }

    /** The facts held, one per dataset, for evaluating clauses such as a problem's wants. */
    public Facts facts() {
        return Facts.of(held.values());
    }

    /** The datasets that satisfy {@code wanted}, latest first. */
    public List<String> candidates(Clause wanted) {
        List<String> out = new ArrayList<>();
        held.forEach((source, clause) -> {
            if (wanted.heldBy(clause)) {
                out.add(0, source);
            }
        });
        return out;
    }

    /**
     * The usual choice of datasets for {@code action}: for each field it requires, in field order, the latest dataset
     * that satisfies it and isn't already given to another field. Empty if a field has none.
     */
    public Optional<Map<String, String>> usual(Action action) {
        Map<String, String> chosen = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();
        for (Map.Entry<String, Clause> e : action.contract().requires().entrySet()) {
            Optional<String> pick = candidates(e.getValue()).stream().filter(s -> !taken.contains(s)).findFirst();
            if (pick.isEmpty()) {
                return Optional.empty();
            }
            chosen.put(e.getKey(), pick.get());
            taken.add(pick.get());
        }
        return Optional.of(chosen);
    }

    /**
     * Every choice of datasets for {@code action}: one satisfying dataset per field, no dataset given to two fields.
     * The usual choice comes first.
     */
    public List<Map<String, String>> choices(Action action) {
        List<Map.Entry<String, Clause>> fields = new ArrayList<>(action.contract().requires().entrySet());
        List<Map<String, String>> out = new ArrayList<>();
        choose(fields, 0, new LinkedHashMap<>(), out);
        return out;
    }

    private void choose(List<Map.Entry<String, Clause>> fields, int i, LinkedHashMap<String, String> so,
            List<Map<String, String>> out) {
        if (i == fields.size()) {
            out.add(Map.copyOf(so));
            return;
        }
        for (String source : candidates(fields.get(i).getValue())) {
            if (!so.containsValue(source)) {
                so.put(fields.get(i).getKey(), source);
                choose(fields, i + 1, so, out);
                so.remove(fields.get(i).getKey());
            }
        }
    }

    /**
     * What running a step gives: what is held after it, what it ensured that was already held, and what a check
     * found that nothing had claimed ({@code found}).
     */
    public record Applied(Datasets after, boolean newSomething, Map<String, Clause> outputs,
            List<AlreadyHeld> alreadyHeld, List<Found> found) {}

    /** A condition a check found on a dataset where nothing had claimed it; {@code before} is what the dataset held. */
    public record Found(String source, String condition, Clause before) {}

    /** A condition a step ensured on a dataset that already held it, and where it had come from. */
    public record AlreadyHeld(String source, String condition, Origin origin) {}

    /**
     * Runs {@code action} as the step called {@code step}, given {@code with} (field to dataset). A check adds what it
     * ensures to the datasets it was sent; a transform adds a dataset per field it ensures, {@code <step>.<field>},
     * holding what it ensures plus what it keeps. {@code newSomething} is false when the step adds nothing: a check
     * whose conditions were all held already, or a transform whose every output is already held by some dataset.
     */
    public Applied apply(String step, Action action, Map<String, String> given) {
        Contract c = action.contract();
        Map<String, String> with = new LinkedHashMap<>();
        given.forEach((field, source) -> with.put(field, resolve(source)));
        for (Map.Entry<String, Clause> e : c.requires().entrySet()) {
            String source = with.get(e.getKey());
            Clause dataset = source == null ? null : held.get(source);
            if (dataset == null || !e.getValue().heldBy(dataset)) {
                throw new IllegalArgumentException(step + "." + e.getKey() + ": " + (source == null ? "no dataset given"
                        : source + " doesn't hold " + e.getValue()));
            }
        }
        LinkedHashMap<String, Clause> next = new LinkedHashMap<>(held);
        Map<String, Map<String, Origin>> nextOrigins = new LinkedHashMap<>();
        origins.forEach((s, o) -> nextOrigins.put(s, new LinkedHashMap<>(o)));
        Map<String, String> nextAliases = new LinkedHashMap<>(aliases);
        Map<String, Clause> outputs = new LinkedHashMap<>();
        List<AlreadyHeld> already = new ArrayList<>();
        List<Found> found = new ArrayList<>();
        boolean added = false;

        for (Map.Entry<String, Clause> e : c.ensures().entrySet()) {
            Clause ensured = e.getValue();
            if (c.passesThrough()) {
                String source = with.get(e.getKey());
                Clause before = next.get(source);
                Map<String, Origin> o = nextOrigins.computeIfAbsent(source, k -> new LinkedHashMap<>());
                for (String condition : ensured.conditions()) {
                    if (before.conditions().contains(condition)) {
                        already.add(new AlreadyHeld(source, condition, o.get(condition)));
                    } else {
                        o.put(condition, new Origin(step, List.of(), c.isCheck()));
                        if (c.isCheck()) {
                            found.add(new Found(source, condition, before));
                        }
                        added = true;
                    }
                }
                Clause after = before.with(ensured.conditions());
                next.put(source, after);
                nextAliases.put(step + "." + e.getKey(), source);
                outputs.put(e.getKey(), after);
            } else {
                Map<String, Origin> o = new LinkedHashMap<>();
                ensured.conditions().forEach(cond -> o.put(cond, new Origin(step, List.of())));
                Set<String> conditions = new TreeSet<>(ensured.conditions());
                Contract.Keep keep = c.keeps().get(e.getKey());
                if (keep != null) {
                    for (String cond : keep.conditions()) {
                        List<String> sources = keep.from().stream().map(with::get).toList();
                        if (!o.containsKey(cond) && sources.stream().allMatch(s -> held.get(s).conditions().contains(cond))) {
                            conditions.add(cond);
                            // Kept from the first input named: when several held it, any of them will do.
                            o.put(cond, origins.get(sources.get(0)).get(cond).keptBy(step));
                        }
                    }
                }
                Clause out = Clause.of(ensured.schema(), conditions);
                String source = output(step, e.getKey());
                if (held.values().stream().noneMatch(out::heldBy)) {
                    added = true;
                }
                next.put(source, out);
                nextOrigins.put(source, o);
                outputs.put(e.getKey(), out);
            }
        }
        return new Applied(new Datasets(next, nextOrigins, Map.copyOf(nextAliases)), added, outputs, already,
                List.copyOf(found));
    }

    /** The dataset that {@code step} gives back in {@code field}, named as a recipe names it. */
    static String output(String step, String field) {
        return field.equals(Contract.WHOLE) ? step : step + "." + field;
    }

    /** A step name for {@code action} not used yet among {@code taken}: its name, else its name with -2, -3... */
    static String stepName(Action action, Collection<String> taken) {
        String name = action.name();
        for (int n = 2; taken.contains(name); n++) {
            name = action.name() + "-" + n;
        }
        return name;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Datasets d && held.equals(d.held);
    }

    @Override
    public int hashCode() {
        return held.hashCode();
    }

    @Override
    public String toString() {
        return held.toString();
    }
}

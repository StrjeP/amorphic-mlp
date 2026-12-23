package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.Collection;
import java.util.Collections;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * One part of a contract, or of a request's have and want: a schema and, optionally, conditions on it.
 * Written {@code <schema> [is <condition>, <condition>...]}, for example {@code pkg:schema/dough@1.0 is proved} or
 * {@code pkg:schema/orders@1.0 is complete, deduplicated}.
 *
 * <p>For now a condition is a name, and a clause names a set of them, all of which must hold. A clause is always
 * {@link #evaluate evaluated} against what is held, never taken apart by its caller, so a condition can later
 * become an expression without the planner changing.
 *
 * <p>A clause also describes what is held about one dataset: its schema and every condition it holds.
 */
public record Clause(Address schema, SortedSet<String> conditions) implements Comparable<Clause> {

    private static final String IS = " is ";

    public Clause {
        Objects.requireNonNull(schema, "schema");
        if (!schema.isPinned()) {
            throw new IllegalArgumentException(schema + ": a schema must name one version");
        }
        TreeSet<String> named = new TreeSet<>();
        for (String c : conditions == null ? java.util.List.<String>of() : conditions) {
            String name = c == null ? "" : c.strip();
            if (name.isEmpty()) {
                throw new IllegalArgumentException(schema + ": a condition needs a name");
            }
            if (name.contains(",")) {
                throw new IllegalArgumentException(schema + ": '" + name + "' is more than one condition");
            }
            named.add(name);
        }
        conditions = Collections.unmodifiableSortedSet(named);
    }

    public static Clause of(Address schema) {
        return new Clause(schema, new TreeSet<>());
    }

    public static Clause of(Address schema, Collection<String> conditions) {
        return new Clause(schema, new TreeSet<>(conditions));
    }

    public static Clause parse(String text) {
        int at = text.indexOf(IS);
        if (at < 0) {
            return of(Address.parse(text.strip()));
        }
        String names = text.substring(at + IS.length());
        TreeSet<String> conditions = new TreeSet<>();
        for (String c : names.split(",", -1)) {
            if (c.isBlank()) {
                throw new IllegalArgumentException(text + ": a condition needs a name");
            }
            conditions.add(c.strip());
        }
        return new Clause(Address.parse(text.substring(0, at).strip()), conditions);
    }

    /** This clause with more conditions. */
    public Clause with(Collection<String> more) {
        TreeSet<String> all = new TreeSet<>(conditions);
        all.addAll(more);
        return new Clause(schema, all);
    }

    /**
     * Whether this clause holds, given the facts held. Each fact describes one dataset; the clause holds when one
     * of them is of the same schema and holds every condition the clause names (a bare clause: any of that schema).
     */
    public boolean evaluate(Facts held) {
        return held.all().stream().anyMatch(this::heldBy);
    }

    /** Whether {@code dataset}, a description of one dataset, satisfies this clause. */
    public boolean heldBy(Clause dataset) {
        return dataset.schema.equals(schema) && dataset.conditions.containsAll(conditions);
    }

    @Override
    public int compareTo(Clause other) {
        return toString().compareTo(other.toString());
    }

    @Override
    public String toString() {
        return schema + (conditions.isEmpty() ? "" : IS + String.join(", ", conditions));
    }
}

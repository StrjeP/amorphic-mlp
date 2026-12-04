package dev.amorphic.planner;

import dev.amorphic.addressing.Address;
import java.util.Objects;
import java.util.Optional;

/**
 * One part of a contract, or of a request's have and want: a schema and, optionally, a condition on it.
 * Written {@code <schema> [is <condition>]}, for example {@code pkg:schema/dough@1.0 is proved}.
 *
 * <p>For now a condition is a name. A clause is always {@link #evaluate evaluated} against what is held,
 * never taken apart by its caller, so a condition can later become an expression without the planner changing.
 */
public record Clause(Address schema, Optional<String> condition) implements Comparable<Clause> {

    private static final String IS = " is ";

    public Clause {
        Objects.requireNonNull(schema, "schema");
        if (!schema.isPinned()) {
            throw new IllegalArgumentException(schema + ": a schema must name one version");
        }
        condition = condition.map(String::strip);
        if (condition.isPresent() && condition.get().isEmpty()) {
            throw new IllegalArgumentException(schema + ": a condition needs a name");
        }
    }

    public static Clause of(Address schema) {
        return new Clause(schema, Optional.empty());
    }

    public static Clause parse(String text) {
        int at = text.indexOf(IS);
        if (at < 0) {
            return of(Address.parse(text.strip()));
        }
        return new Clause(Address.parse(text.substring(0, at).strip()), Optional.of(text.substring(at + IS.length())));
    }

    /**
     * Whether this clause holds, given the facts held. A bare clause holds when the schema is held in any
     * condition; a clause with a condition holds when that very fact is held.
     */
    public boolean evaluate(Facts held) {
        if (condition.isEmpty()) {
            return held.all().stream().anyMatch(f -> f.schema.equals(schema));
        }
        return held.all().contains(this);
    }

    @Override
    public int compareTo(Clause other) {
        return toString().compareTo(other.toString());
    }

    @Override
    public String toString() {
        return schema + condition.map(c -> IS + c).orElse("");
    }
}

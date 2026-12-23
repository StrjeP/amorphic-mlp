package dev.amorphic.planner;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What is held at a point in a plan: a set of clauses taken as true. Facts only grow; no action takes
 * one away (the invariant every action keeps).
 */
public record Facts(Set<Clause> all) {

    public Facts {
        all = Set.copyOf(all);
    }

    public static Facts of(Collection<Clause> clauses) {
        return new Facts(Set.copyOf(clauses));
    }

    public boolean satisfy(Clause clause) {
        return clause.evaluate(this);
    }

    public boolean satisfyAll(Collection<Clause> clauses) {
        return clauses.stream().allMatch(this::satisfy);
    }

    /** The clauses given that these facts do not satisfy, sorted so messages read the same every time. */
    public List<Clause> unsatisfied(Collection<Clause> clauses) {
        return new TreeSet<>(clauses.stream().filter(c -> !satisfy(c)).toList()).stream().toList();
    }

    public Facts with(Collection<Clause> more) {
        Set<Clause> next = new HashSet<>(all);
        next.addAll(more);
        return new Facts(next);
    }

    static String text(Collection<Clause> clauses) {
        return String.join(", ", new TreeSet<>(clauses).stream().map(Clause::toString).toList());
    }
}

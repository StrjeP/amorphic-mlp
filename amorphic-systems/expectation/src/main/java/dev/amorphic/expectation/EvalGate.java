package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.expectation.EvalRun.Case;
import dev.amorphic.expectation.EvalRun.Result;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Whether a candidate does as well as what is published, case by case. Both are put through the same cases, so only the
 * cases that changed say anything: <b>lost</b> (right before, wrong now) and <b>gained</b> (wrong before, right now).
 *
 * <p>A slice holds the candidate when chance alone would seldom lose that many against so few gained. If neither were
 * better, each changed case would be as likely lost as gained, like a coin toss, so the chance is that of at least so
 * many tails in so many tosses (McNemar's test, in its exact form, one-sided). A slice where no case may be lost at all
 * ({@link #noneLost}) holds on the first. A hold by chance waits until the slice is complete, every case answered by
 * both: looking again after each answer would give bad luck many more tries at holding a good candidate. An unsteady case, in either run, counts on neither side.
 *
 * <pre>{ "chance": 0.05, "none-lost": ["farewells"] }</pre>
 *
 * @param chance   hold when chance would lose that many less often than this
 * @param noneLost the slices where any lost case holds
 */
public record EvalGate(double chance, Set<String> noneLost) {

    public EvalGate {
        if (!(chance > 0 && chance < 1)) {
            throw new IllegalArgumentException("the gate's chance is between 0 and 1; got " + chance);
        }
        noneLost = noneLost == null ? Set.of() : java.util.Collections.unmodifiableSet(new LinkedHashSet<>(noneLost));
    }

    public enum Held {
        NOT_HELD,
        /** A case was lost in a slice where none may be. */
        NONE_MAY_BE_LOST,
        /** The slice is complete, and chance would seldom lose that many. */
        SELDOM_BY_CHANCE
    }

    /**
     * What changed in one slice.
     *
     * @param cases    how many cases were compared
     * @param of       how many cases the slice has in all
     * @param lost     the cases right before and wrong now
     * @param gained   the cases wrong before and right now
     * @param unsteady the cases set aside, unsteady in either run
     * @param chance   how often chance alone would lose at least this many of the changed cases; 1 when none is lost
     */
    public record Slice(String name, int cases, int of, List<String> lost, List<String> gained, List<String> unsteady,
            double chance, Held held) {

        public Slice {
            lost = List.copyOf(lost);
            gained = List.copyOf(gained);
            unsteady = List.copyOf(unsteady);
        }

        /** Whether every case of the slice has been answered by both. */
        public boolean complete() {
            return cases == of;
        }

        /** Not complete, and losing more than it gains: a warning, never a hold. */
        public boolean losingSoFar() {
            return !complete() && lost.size() > gained.size();
        }

        /** The chance as people say it: 256, for "1 time in 256". */
        public long oneTimeIn() {
            return Math.round(1 / chance);
        }
    }

    public record Verdict(EvalRun published, EvalRun candidate, List<Slice> slices) {

        public Verdict {
            slices = List.copyOf(slices);
        }

        public boolean held() {
            return slices.stream().anyMatch(s -> s.held() != Held.NOT_HELD);
        }
    }

    /**
     * Compares {@code candidate} with {@code published}, slice by slice in the published run's order.
     *
     * @throws IllegalArgumentException if they weren't put through the same cases, or the gate names a slice they lack
     */
    public Verdict judge(EvalRun published, EvalRun candidate) {
        return judge(published, candidate, Map.of());
    }

    /**
     * As {@link #judge(EvalRun, EvalRun)}, for runs that may not be finished.
     *
     * @param sizes how many cases each slice has in all; a slice it doesn't name is taken to be complete
     */
    public Verdict judge(EvalRun published, EvalRun candidate, Map<String, Integer> sizes) {
        Map<String, Case> now = candidate.byId();
        if (!published.evalSet().equals(candidate.evalSet()) || !published.byId().keySet().equals(now.keySet())) {
            throw new IllegalArgumentException(candidate.instance() + " and " + published.instance()
                    + " weren't put through the same cases, so they can't be compared");
        }
        Map<String, List<Case>> slices = new LinkedHashMap<>();
        for (Case before : published.cases()) {
            if (!before.slice().equals(now.get(before.id()).slice())) {
                throw new IllegalArgumentException("case " + before.id() + " is in a different slice in each run");
            }
            slices.computeIfAbsent(before.slice(), s -> new ArrayList<>()).add(before);
        }
        noneLost.stream().filter(s -> !slices.containsKey(s)).findFirst().ifPresent(s -> {
            throw new IllegalArgumentException("the gate allows no case lost in '" + s + "', and no case is in it");
        });
        return new Verdict(published, candidate,
                slices.entrySet().stream().map(e -> slice(e.getKey(), e.getValue(), now,
                        sizes.getOrDefault(e.getKey(), e.getValue().size()))).toList());
    }

    private Slice slice(String name, List<Case> before, Map<String, Case> now, int of) {
        if (before.size() > of) {
            throw new IllegalArgumentException("'" + name + "' has " + of + " cases, and the runs have " + before.size());
        }
        List<String> lost = new ArrayList<>();
        List<String> gained = new ArrayList<>();
        List<String> unsteady = new ArrayList<>();
        for (Case was : before) {
            Result is = now.get(was.id()).result();
            if (was.result() == Result.UNSTEADY || is == Result.UNSTEADY) {
                unsteady.add(was.id());
            } else if (was.result() != is) {
                (is == Result.WRONG ? lost : gained).add(was.id());
            }
        }
        double p = chanceOf(lost.size(), lost.size() + gained.size());
        Held held = !lost.isEmpty() && noneLost.contains(name) ? Held.NONE_MAY_BE_LOST
                : before.size() == of && p < chance ? Held.SELDOM_BY_CHANCE : Held.NOT_HELD;
        return new Slice(name, before.size(), of, lost, gained, unsteady, p, held);
    }

    /** How often {@code tosses} of a fair coin give at least {@code tails} tails. */
    static double chanceOf(int tails, int tosses) {
        if (tails == 0) {
            return 1;
        }
        double exactly = Math.pow(0.5, tosses);
        double atLeast = 0;
        // Adds up tosses, tosses - 1, ... tails, each worked out from the one before.
        for (int k = tosses; k >= tails; k--) {
            atLeast += exactly;
            exactly = exactly * k / (tosses - k + 1);
        }
        return atLeast;
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode().put("chance", chance);
        noneLost.forEach(o.putArray("none-lost")::add);
        return o;
    }

    public static EvalGate read(JsonNode n) {
        if (n == null || !n.path("chance").isNumber()) {
            throw new IllegalArgumentException("an eval gate has a chance, such as 0.05");
        }
        Set<String> none = new LinkedHashSet<>();
        n.path("none-lost").forEach(s -> none.add(s.asText()));
        return new EvalGate(n.path("chance").asDouble(), none);
    }
}

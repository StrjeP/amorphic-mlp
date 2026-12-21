package dev.amorphic.expectation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * How far a piece of work has got, whoever does it: new, started, running, complete, and then success or failed.
 *
 * <p>This is not whether the promise that rests on it will be kept, which is where its expectation stands
 * ({@link Expectation.State}). The two move apart: work can be running while the promise is in danger, and can fail while
 * there is still time to do it again.
 *
 * <p>Complete is their word, or the thing itself arriving; success is what our own check then found. So nobody we ask can
 * say that their work succeeded.
 *
 * <p>How closely work can be followed depends on who does it. Only what was seen is in {@link #reached}: a parcel that
 * simply arrives is complete with nothing between, since nobody told us that it was on its way.
 *
 * @param state   where it is
 * @param since   since when
 * @param reached the states seen on this try, first to last, ending with {@code state}
 * @param tries   how many times it has been started: more than one once something failed, and more was heard after it
 */
public record Work(State state, Instant since, List<Reached> reached, int tries) {

    public enum State {
        /** Promised, and asked of nobody yet. */
        NEW,
        /** Asked for. */
        STARTED,
        /** By their word, they have it in hand. */
        RUNNING,
        /** By their word it is done, or it is here. */
        COMPLETE,
        /** It is here, and passed our checks. */
        SUCCESS,
        /** It is here, and didn't; or it stopped on the way, where we could see it stop. Something better may still come. */
        FAILED
    }

    /** A state seen: when, and what was said or found; null where there is no more to say. */
    public record Reached(State state, Instant at, String why) {}

    public Work {
        reached = List.copyOf(reached);
        if (reached.isEmpty() || reached.get(reached.size() - 1).state() != state) {
            throw new IllegalArgumentException("work is where it was last seen");
        }
    }

    /** Work promised at {@code at}: new. */
    public static Work promised(Instant at) {
        return new Work(State.NEW, at, List.of(new Reached(State.NEW, at, null)), 1);
    }

    /** It is asked for. */
    public Work asked(Instant at) {
        return state == State.NEW ? to(State.STARTED, at, null) : this;
    }

    /** Whoever does it says something of it: that it is in hand, or, where {@code done}, that it is done. */
    public Work told(Instant at, String says, boolean done) {
        if (state == State.SUCCESS) {
            return this;
        }
        Work w = again();
        State next = done ? State.COMPLETE : State.RUNNING;
        return w.state.compareTo(next) < 0 ? w.to(next, at, says) : w;
    }

    /** It is here, and we have checked it. */
    public Work checked(Instant at, boolean passed, String found) {
        if (state == State.SUCCESS) {
            return this;
        }
        Work w = again();
        if (w.state != State.COMPLETE) {
            w = w.to(State.COMPLETE, at, null);
        }
        return w.to(passed ? State.SUCCESS : State.FAILED, at, found);
    }

    /** It stopped before it was complete, for {@code why}: only seen where the work is followed that closely. */
    public Work stopped(Instant at, String why) {
        return state == State.SUCCESS || state == State.FAILED ? this : to(State.FAILED, at, why);
    }

    /** Whether it is over: nothing more is to come of it. */
    public boolean over() {
        return state == State.SUCCESS;
    }

    /** When it was first at {@code wanted} or beyond, on this try; empty if it isn't yet. */
    public Optional<Instant> at(State wanted) {
        return reached.stream().filter(r -> r.state().compareTo(wanted) >= 0).map(Reached::at).findFirst();
    }

    /**
     * Several pieces of work as one, promised at {@code promised}: as far as the one furthest behind, and failed while any
     * of them is.
     */
    public static Work together(Instant promised, List<Work> parts) {
        Work w = promised(promised);
        for (State s : List.of(State.STARTED, State.RUNNING, State.COMPLETE)) {
            List<Optional<Instant>> at = parts.stream().map(p -> p.at(s)).toList();
            if (at.stream().allMatch(Optional::isPresent) && parts.stream()
                    .anyMatch(p -> p.reached().stream().anyMatch(r -> r.state() == s))) {
                w = w.to(s, at.stream().map(Optional::get).max(Instant::compareTo).orElseThrow(), null);
            }
        }
        Optional<Work> failed = parts.stream().filter(p -> p.state() == State.FAILED).findFirst();
        if (failed.isPresent()) {
            return w.to(State.FAILED, failed.get().since(), failed.get().reached().get(failed.get().reached().size() - 1).why());
        }
        return !parts.isEmpty() && parts.stream().allMatch(Work::over)
                ? w.to(State.SUCCESS, parts.stream().map(Work::since).max(Instant::compareTo).orElseThrow(), null) : w;
    }

    /** Started again, from when it failed; as it is if it hasn't. */
    private Work again() {
        return state != State.FAILED ? this
                : new Work(State.STARTED, since, List.of(reached.get(0), new Reached(State.STARTED, since, null)), tries + 1);
    }

    private Work to(State next, Instant at, String why) {
        List<Reached> all = new ArrayList<>(reached);
        all.add(new Reached(next, at, why));
        return new Work(next, at, all, tries);
    }
}

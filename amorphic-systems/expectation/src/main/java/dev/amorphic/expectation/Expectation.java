package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.envelope.Quality;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * An outcome qualified by what "done properly" means, and what to do when it is, or isn't: a quality pass (named
 * conditions that must hold on what arrives), a deadline with two boundaries, and the happy and unhappy policies.
 * The body of an outcome's {@code expectation} aspect:
 *
 * <pre>{ "quality": ["cooked", "plated"], "deadline": { "chase": "18:45", "give-up": "19:30" },
 *   "happy": ["deliver"], "unhappy": ["tell-owners", "hand-to-person"], "match": { "runs": 7 } }</pre>
 *
 * <p>{@code match} is for a recipe on trial beside the one serving: how many cycles in a row its result must match
 * before its happy path proposes promotion. Null when the expectation is not a trial's. {@code fallback} says how
 * long this recipe is held as the fallback once another replaces it, per cycle ({@link Fallback}); null if it says
 * nothing. {@code evals} is the gate a new version of one of its steps must pass on cases with known answers before it is
 * tried beside what serves ({@link EvalGate}); null if it has none. {@code live} is how long it is then tried for
 * ({@link Live}); null if it doesn't say.
 *
 * <p>Every real expectation has a time boundary, and the absence of an arrival is a state to act on: {@link #judge}
 * says where a cycle stands at a moment, whether or not anything has arrived. Only an outcome that isn't made in cycles,
 * and so has nothing to be late for, may leave the deadline out, and then only where {@code evals} says what is expected.
 */
public record Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
        Match match, Fallback fallback, EvalGate evals, Live live) {

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match, Fallback fallback, EvalGate evals) {
        this(quality, deadline, happy, unhappy, match, fallback, evals, null);
    }

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match, Fallback fallback) {
        this(quality, deadline, happy, unhappy, match, fallback, null);
    }

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match) {
        this(quality, deadline, happy, unhappy, match, null);
    }

    public Expectation {
        quality = quality == null ? List.of() : List.copyOf(quality);
        happy = happy == null ? List.of() : List.copyOf(happy);
        unhappy = unhappy == null ? List.of() : List.copyOf(unhappy);
        if (deadline == null && evals == null) {
            throw new IllegalArgumentException("an expectation has a deadline: every real expectation has a time"
                    + " boundary");
        }
        happy.stream().filter(a -> !a.happy()).findFirst().ifPresent(a -> {
            throw new IllegalArgumentException("'" + a.word() + "' belongs on the unhappy path");
        });
        unhappy.stream().filter(Action::happy).findFirst().ifPresent(a -> {
            throw new IllegalArgumentException("'" + a.word() + "' belongs on the happy path");
        });
    }

    /**
     * Two boundaries: by {@code chase} (amber) nothing yet means telling the owners; by {@code giveUp} (red) nothing
     * yet means a breach, and the unhappy path.
     */
    public record Deadline(LocalTime chase, LocalTime giveUp) {

        public Deadline {
            if (chase == null || giveUp == null) {
                throw new IllegalArgumentException("a deadline has a chase and a give-up time");
            }
        }

        /** The first chase time at or after {@code start}, in {@code zone}. */
        public Instant chase(Instant start, ZoneId zone) {
            return next(chase, start, zone);
        }

        /** The first give-up time at or after the chase. */
        public Instant giveUp(Instant start, ZoneId zone) {
            return next(giveUp, chase(start, zone), zone);
        }

        private static Instant next(LocalTime time, Instant from, ZoneId zone) {
            ZonedDateTime at = from.atZone(zone).with(time);
            return at.toInstant().isBefore(from) ? at.plusDays(1).toInstant() : at.toInstant();
        }
    }

    /** For a recipe on trial: the cycles in a row its result must match the serving recipe's. */
    public record Match(int runs) {

        public Match {
            if (runs < 1) {
                throw new IllegalArgumentException("a match is over one run or more");
            }
        }
    }

    /**
     * For a version on trial whose answers may rightly differ from the serving one's: how many live requests both must
     * have answered before it may be published. Unlike a {@link Match}, they needn't be the same.
     */
    public record Live(int compared) {

        public Live {
            if (compared < 1) {
                throw new IllegalArgumentException("a live trial compares one request or more");
            }
        }
    }

    /** What arrived for a cycle: when, and the quality facts it carries. */
    public record Arrival(Instant at, Quality quality) {

        public Arrival {
            quality = quality == null ? Quality.NONE : quality;
        }
    }

    /** Where a cycle stands. */
    public enum State {
        /** Nothing yet, and the chase time hasn't come. */
        WAITING,
        /** Nothing yet, past the chase time (amber). */
        CHASING,
        /** Arrived in time, with the quality pass held. */
        MET,
        /** Nothing by the give-up time, arrived after it, or arrived without the quality pass (red). */
        BREACHED
    }

    /** Where a cycle stands, the actions its policies take, and why, in words. */
    public record Verdict(State state, List<Action> actions, List<String> reasons) {

        public Verdict {
            actions = List.copyOf(actions);
            reasons = List.copyOf(reasons);
        }

        public boolean met() {
            return state == State.MET;
        }

        public boolean breached() {
            return state == State.BREACHED;
        }
    }

    /**
     * Where the cycle that started at {@code start} stands at {@code now}: {@code arrival} is what arrived for it, or
     * null if nothing has (an arrival after {@code now} hasn't arrived yet). The deadline's times are read in
     * {@code zone}, each the first at or after the cycle's start.
     */
    public Verdict judge(Instant start, ZoneId zone, Arrival arrival, Instant now) {
        if (deadline == null) {
            throw new IllegalStateException("this expectation has no deadline, so no cycle can be judged by it");
        }
        Instant chase = deadline.chase(start, zone);
        Instant giveUp = deadline.giveUp(start, zone);
        if (arrival == null || arrival.at().isAfter(now)) {
            if (now.isBefore(chase)) {
                return new Verdict(State.WAITING, List.of(), List.of("nothing yet; the chase is at " + deadline.chase()));
            }
            if (now.isBefore(giveUp)) {
                return new Verdict(State.CHASING, List.of(Action.TELL_OWNERS),
                        List.of("nothing by the chase at " + deadline.chase() + "; the owners are told"));
            }
            return new Verdict(State.BREACHED, unhappy, List.of("nothing by " + deadline.giveUp() + ": given up"));
        }
        List<String> reasons = new ArrayList<>();
        if (!arrival.at().isBefore(giveUp)) {
            reasons.add("arrived at " + arrival.at().atZone(zone).toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                    + ", after " + deadline.giveUp());
        }
        reasons.addAll(failures(arrival.quality()));
        if (!reasons.isEmpty()) {
            return new Verdict(State.BREACHED, unhappy, reasons);
        }
        List<String> met = new ArrayList<>();
        met.add(quality.isEmpty() ? "arrived in time" : "arrived in time, " + String.join(", ", quality) + " held");
        if (!arrival.at().isBefore(chase)) {
            met.add("after the chase at " + deadline.chase());
        }
        return new Verdict(State.MET, happy, met);
    }

    /** What the quality pass finds wrong with {@code facts}, in words: none if every condition held, and none failed. */
    public List<String> failures(Quality facts) {
        List<String> out = new ArrayList<>();
        for (String condition : quality) {
            List<Quality.Fact> about = facts.facts().stream().filter(f -> f.condition().equals(condition)).toList();
            if (about.isEmpty()) {
                out.add("nothing says it is " + condition);
            }
            about.stream().filter(f -> !f.held()).forEach(f -> out.add(condition + " failed on " + f.dataset()
                    + (f.step() == null ? "" : ", found by " + f.step())));
        }
        return out;
    }

    /** Whether every condition of the quality pass held in both: the facts of two results match, as far as it asks. */
    public boolean factsMatch(Quality a, Quality b) {
        return failures(a).isEmpty() && failures(b).isEmpty();
    }

    public ObjectNode json() {
        ObjectNode o = JsonNodeFactory.instance.objectNode();
        quality.forEach(o.putArray("quality")::add);
        if (deadline != null) {
            o.putObject("deadline").put("chase", deadline.chase().toString())
                    .put("give-up", deadline.giveUp().toString());
        }
        happy.forEach(a -> o.withArray("happy").add(a.word()));
        unhappy.forEach(a -> o.withArray("unhappy").add(a.word()));
        if (match != null) {
            o.putObject("match").put("runs", match.runs());
        }
        if (fallback != null) {
            o.set("fallback", fallback.json());
        }
        if (evals != null) {
            o.set("evals", evals.json());
        }
        if (live != null) {
            o.putObject("live").put("compared", live.compared());
        }
        return o;
    }

    /** Reads an {@code expectation} aspect's body. */
    public static Expectation read(JsonNode n) {
        List<String> quality = new ArrayList<>();
        n.path("quality").forEach(q -> quality.add(q.asText()));
        List<Action> happy = new ArrayList<>();
        n.path("happy").forEach(a -> happy.add(Action.of(a.asText())));
        List<Action> unhappy = new ArrayList<>();
        n.path("unhappy").forEach(a -> unhappy.add(Action.of(a.asText())));
        JsonNode d = n.path("deadline");
        Deadline deadline;
        try {
            deadline = d.isMissingNode() ? null
                    : new Deadline(LocalTime.parse(d.path("chase").asText()), LocalTime.parse(d.path("give-up").asText()));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("a deadline's times are like 06:00: " + e.getMessage(), e);
        }
        Match match = n.has("match") ? new Match(n.path("match").path("runs").asInt()) : null;
        Fallback fallback = n.has("fallback") ? Fallback.read(n.path("fallback")) : null;
        EvalGate evals = n.has("evals") ? EvalGate.read(n.path("evals")) : null;
        Live live = n.has("live") ? new Live(n.path("live").path("compared").asInt()) : null;
        return new Expectation(quality, deadline, happy, unhappy, match, fallback, evals, live);
    }
}

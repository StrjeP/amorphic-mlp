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
 * ({@link Live}); null if it doesn't say. {@code milestones} are what we should be told on the way, and by when
 * ({@link Milestone}), first to last; empty when there is nothing to hear before it arrives. {@code may-leave} is for what
 * goes to somebody outside: the only columns it may hold. Nothing meets the expectation until a check ({@link #leaving})
 * has found no others, whatever else is right with it; empty when it says nothing about leaving. {@code again} is how many
 * times {@code try-again} may be done ({@link Again}); null unless the unhappy path has it.
 *
 * <p>Every real expectation has a time boundary, and the absence of an arrival is a state to act on: {@link #judge}
 * says where a cycle stands at a moment, whether or not anything has arrived. Only an outcome that isn't made in cycles,
 * and so has nothing to be late for, may leave the deadline out, and then only where {@code evals} says what is expected.
 */
public record Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
        Match match, Fallback fallback, EvalGate evals, Live live, List<Milestone> milestones, List<String> mayLeave,
        Again again) {

    /** The condition a check of what is about to leave finds. */
    public static final String MAY_LEAVE = "may-leave";
    private static final String AT_LEAST = "at-least";

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match, Fallback fallback, EvalGate evals, Live live, List<Milestone> milestones,
            List<String> mayLeave) {
        this(quality, deadline, happy, unhappy, match, fallback, evals, live, milestones, mayLeave, null);
    }

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match, Fallback fallback, EvalGate evals, Live live, List<Milestone> milestones) {
        this(quality, deadline, happy, unhappy, match, fallback, evals, live, milestones, List.of());
    }

    public Expectation(List<String> quality, Deadline deadline, List<Action> happy, List<Action> unhappy,
            Match match, Fallback fallback, EvalGate evals, Live live) {
        this(quality, deadline, happy, unhappy, match, fallback, evals, live, List.of());
    }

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
        milestones = milestones == null ? List.of() : List.copyOf(milestones);
        mayLeave = mayLeave == null ? List.of() : List.copyOf(mayLeave);
        for (int i = 1; i < milestones.size(); i++) {
            if (milestones.get(i).before().compareTo(milestones.get(i - 1).before()) >= 0) {
                throw new IllegalArgumentException("milestones come one after another: '" + milestones.get(i).name()
                        + "' is not after '" + milestones.get(i - 1).name() + "'");
            }
            if (milestones.get(i - 1).done()) {
                throw new IllegalArgumentException("nothing is left to hear once it is done, but '" + milestones.get(i).name()
                        + "' comes after '" + milestones.get(i - 1).name() + "'");
            }
        }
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
        if (unhappy.contains(Action.TRY_AGAIN) != (again != null)) {
            throw new IllegalArgumentException(again == null ? "'try-again' needs a limit: again, with how many times"
                    : "again is the limit of 'try-again', which the unhappy path doesn't have");
        }
    }

    /**
     * What the unhappy path asks for once this has been tried again {@code tried} times. While tries are left, that is to
     * try again, and to tell the owners if it says so: the rest waits, since it may not be needed. Once none are left it is
     * the rest, and a person has it. Without {@code try-again}, it is always the whole path.
     */
    public List<Action> unhappy(int tried) {
        if (again == null) {
            return unhappy;
        }
        if (tried < again.times()) {
            return unhappy.stream().filter(a -> a == Action.TRY_AGAIN || a == Action.TELL_OWNERS).toList();
        }
        List<Action> rest = new ArrayList<>(unhappy);
        rest.remove(Action.TRY_AGAIN);
        if (!rest.contains(Action.HAND_TO_PERSON)) {
            rest.add(Action.HAND_TO_PERSON);
        }
        return List.copyOf(rest);
    }

    /**
     * Two boundaries: by {@code chase} (amber) nothing yet means telling the owners; by {@code giveUp} (red) nothing
     * yet means a breach, and the unhappy path. Each is a time of day, for a cycle of a night, or a length of time after
     * the cycle's start, for one that lasts for days.
     */
    public record Deadline(Boundary chase, Boundary giveUp) {

        public Deadline {
            if (chase == null || giveUp == null) {
                throw new IllegalArgumentException("a deadline has a chase and a give-up time");
            }
        }

        /** The chase: its first time at or after {@code start}, in {@code zone}, or its length of time after it. */
        public Instant chase(Instant start, ZoneId zone) {
            return chase.after(start, start, zone);
        }

        /** The give-up time: the first at or after the chase, or its length of time after {@code start}. */
        public Instant giveUp(Instant start, ZoneId zone) {
            return giveUp.after(start, chase(start, zone), zone);
        }
    }

    /** When a deadline falls: a time of day ({@code 06:00}), or a length of time ({@code P1DT6H}). */
    public sealed interface Boundary permits At, After {

        /** When it falls for a cycle that started at {@code start}, no earlier than {@code from}. */
        Instant after(Instant start, Instant from, ZoneId zone);

        /** {@code moment}, when it falls, in words: a time of day alone where it is one, and with its day otherwise. */
        String words(Instant moment, ZoneId zone);

        static Boundary parse(String text) {
            return text.startsWith("P") ? new After(java.time.Duration.parse(text)) : new At(LocalTime.parse(text));
        }
    }

    /** A time of day. */
    public record At(LocalTime time) implements Boundary {

        @Override
        public Instant after(Instant start, Instant from, ZoneId zone) {
            ZonedDateTime at = from.atZone(zone).with(time);
            return at.toInstant().isBefore(from) ? at.plusDays(1).toInstant() : at.toInstant();
        }

        @Override
        public String words(Instant moment, ZoneId zone) {
            return time.toString();
        }

        @Override
        public String toString() {
            return time.toString();
        }
    }

    /** A length of time after the cycle's start; its days are days of the calendar, however long the clocks make them. */
    public record After(java.time.Duration length) implements Boundary {

        private static final java.time.format.DateTimeFormatter DAY =
                java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM HH:mm", java.util.Locale.UK);

        public After {
            if (length.isNegative() || length.isZero()) {
                throw new IllegalArgumentException("a deadline falls after the start, not " + length + " after it");
            }
        }

        @Override
        public Instant after(Instant start, Instant from, ZoneId zone) {
            return start.atZone(zone).plusDays(length.toDays()).plus(length.minusDays(length.toDays())).toInstant();
        }

        @Override
        public String words(Instant moment, ZoneId zone) {
            return DAY.format(moment.atZone(zone));
        }

        /** As it is written, in days and what is left over: {@code P1DT6H}, where Java says {@code PT30H}. */
        @Override
        public String toString() {
            java.time.Duration rest = length.minusDays(length.toDays());
            return length.toDays() == 0 ? length.toString()
                    : "P" + length.toDays() + "D" + (rest.isZero() ? "" : rest.toString().substring(1));
        }
    }

    /**
     * Something we should have been told by a moment before the day it is for, worked back from it: ordered for Friday, a
     * thing is confirmed by Monday. Being told is no more than that. It moves an expectation along, and never meets it.
     *
     * @param before how long before the start
     * @param done   whether it is their word that the work is done, so that what is left is for us to check it: only the
     *               last can be
     * @param atLeast how long they are given to say so, from being asked, however late that was; null where the day alone
     *                decides
     */
    public record Milestone(String name, java.time.Duration before, boolean done, java.time.Duration atLeast) {

        public Milestone(String name, java.time.Duration before) {
            this(name, before, false, null);
        }

        public Milestone {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a milestone has a name");
            }
            if (before.isNegative() || before.isZero()) {
                throw new IllegalArgumentException("a milestone falls before the day it is for, not " + before + " before it");
            }
            if (atLeast != null && (atLeast.isNegative() || atLeast.isZero())) {
                throw new IllegalArgumentException("they are given some time to say it, not " + atLeast);
            }
        }

        /** When we should have been told by, for a cycle that starts at {@code start}, of what was asked at {@code asked}. */
        public Instant by(Instant start, ZoneId zone, Instant asked) {
            Instant by = start.atZone(zone).minusDays(before.toDays()).minus(before.minusDays(before.toDays())).toInstant();
            Instant fair = atLeast == null ? by
                    : asked.atZone(zone).plusDays(atLeast.toDays()).plus(atLeast.minusDays(atLeast.toDays())).toInstant();
            return fair.isAfter(by) ? fair : by;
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

    /** The limit of {@code try-again}: how many times, after the first. */
    public record Again(int times) {

        public Again {
            if (times < 1) {
                throw new IllegalArgumentException("trying again is done once or more, not " + times + " times");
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
        /**
         * Nothing yet, and by what we have been told it can't be met, while there is still time to do something. Only one
         * kept open can be ({@link OpenExpectations#told}); {@link #judge} never says so.
         */
        IN_DANGER,
        /** Nothing yet, past the chase time (amber). */
        CHASING,
        /** Arrived in time, with the quality pass held. */
        MET,
        /** Nothing by the give-up time, arrived after it, or arrived without the quality pass (red). */
        BREACHED,
        /** No longer wanted. Only one kept open can be ({@link OpenExpectations#callOff}); {@link #judge} never says so. */
        CALLED_OFF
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
     * {@code zone}, each the first at or after the cycle's start. Its actions are for something not tried again yet; for
     * one that has been, ask {@link #unhappy(int)}.
     */
    public Verdict judge(Instant start, ZoneId zone, Arrival arrival, Instant now) {
        if (deadline == null) {
            throw new IllegalStateException("this expectation has no deadline, so no cycle can be judged by it");
        }
        Instant chase = deadline.chase(start, zone);
        Instant giveUp = deadline.giveUp(start, zone);
        if (arrival == null || arrival.at().isAfter(now)) {
            if (now.isBefore(chase)) {
                return new Verdict(State.WAITING, List.of(), List.of("nothing yet; the chase is at " + deadline.chase().words(chase, zone)));
            }
            if (now.isBefore(giveUp)) {
                return new Verdict(State.CHASING, List.of(Action.TELL_OWNERS),
                        List.of("nothing by the chase at " + deadline.chase().words(chase, zone) + "; the owners are told"));
            }
            return new Verdict(State.BREACHED, unhappy(0), List.of("nothing by " + deadline.giveUp().words(giveUp, zone) + ": given up"));
        }
        List<String> reasons = new ArrayList<>();
        if (!arrival.at().isBefore(giveUp)) {
            // On another day, a time of day alone would mislead.
            Boundary by = arrival.at().atZone(zone).toLocalDate().equals(giveUp.atZone(zone).toLocalDate())
                    && deadline.giveUp() instanceof At
                    ? new At(arrival.at().atZone(zone).toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES))
                    : new After(java.time.Duration.ofDays(1));
            reasons.add("arrived at " + by.words(arrival.at(), zone) + ", after "
                    + (by instanceof At ? deadline.giveUp() : by).words(giveUp, zone));
        }
        reasons.addAll(failures(arrival.quality()));
        if (!reasons.isEmpty()) {
            return new Verdict(State.BREACHED, unhappy(0), reasons);
        }
        List<String> met = new ArrayList<>();
        met.add(quality.isEmpty() ? "arrived in time" : "arrived in time, " + String.join(", ", quality) + " held");
        if (!arrival.at().isBefore(chase)) {
            met.add("after the chase at " + deadline.chase().words(chase, zone));
        }
        return new Verdict(State.MET, happy, met);
    }

    /** What the quality pass finds wrong with {@code facts}, in words: none if every condition held, and none failed. */
    public List<String> failures(Quality facts) {
        List<String> out = new ArrayList<>();
        List<String> needed = new ArrayList<>(quality);
        if (!mayLeave.isEmpty() && !needed.contains(MAY_LEAVE)) {
            needed.add(MAY_LEAVE);
        }
        for (String condition : needed) {
            List<Quality.Fact> about = facts.facts().stream().filter(f -> f.condition().equals(condition)).toList();
            if (about.isEmpty()) {
                out.add(condition.equals(MAY_LEAVE) ? "nothing says it holds only what may leave"
                        : "nothing says it is " + condition);
            }
            about.stream().filter(f -> !f.held()).forEach(f -> out.add(condition + " failed on " + f.dataset()
                    + (f.step() == null ? "" : ", found by " + f.step())));
        }
        return out;
    }

    /**
     * Checks what is about to leave, by its columns: whether it holds only what may. An expectation that says nothing about
     * leaving lets nothing leave.
     */
    public Quality.Fact leaving(String dataset, List<String> columns) {
        long others = columns.stream().filter(c -> !mayLeave.contains(c)).count();
        return Quality.Fact.of(dataset, MAY_LEAVE, others == 0 && !mayLeave.isEmpty(),
                java.util.Map.of("columns", (long) columns.size(), "not_allowed", others));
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
        milestones.forEach(m -> {
            ObjectNode each = o.withArray("milestones").addObject().put("name", m.name())
                    .put("before", new After(m.before()).toString());
            if (m.done()) {
                each.put("done", true);
            }
            if (m.atLeast() != null) {
                each.put(AT_LEAST, new After(m.atLeast()).toString());
            }
        });
        mayLeave.forEach(c -> o.withArray(MAY_LEAVE).add(c));
        if (again != null) {
            o.putObject("again").put("times", again.times());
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
                    : new Deadline(Boundary.parse(d.path("chase").asText()), Boundary.parse(d.path("give-up").asText()));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("a deadline's times are like 06:00, or P1DT6H after the start: " + e.getMessage(), e);
        }
        Match match = n.has("match") ? new Match(n.path("match").path("runs").asInt()) : null;
        Fallback fallback = n.has("fallback") ? Fallback.read(n.path("fallback")) : null;
        EvalGate evals = n.has("evals") ? EvalGate.read(n.path("evals")) : null;
        Live live = n.has("live") ? new Live(n.path("live").path("compared").asInt()) : null;
        List<Milestone> milestones = new ArrayList<>();
        n.path("milestones").forEach(m -> milestones.add(new Milestone(m.path("name").asText(),
                java.time.Duration.parse(m.path("before").asText()), m.path("done").asBoolean(),
                m.has(AT_LEAST) ? java.time.Duration.parse(m.path(AT_LEAST).asText()) : null)));
        List<String> mayLeave = new ArrayList<>();
        n.path(MAY_LEAVE).forEach(c -> mayLeave.add(c.asText()));
        return new Expectation(quality, deadline, happy, unhappy, match, fallback, evals, live, milestones, mayLeave,
                n.has("again") ? new Again(n.path("again").path("times").asInt()) : null);
    }
}

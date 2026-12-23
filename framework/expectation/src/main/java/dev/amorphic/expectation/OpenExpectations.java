package dev.amorphic.expectation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Quality;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Expectations that stay open for longer than a run: something asked of somebody, by a time, that we can only follow as
 * far as they let us see. The catalogue says what is always expected of an outcome; each of these is one case of it.
 *
 * <p>What is kept is what happened, one line at a time and never changed: it was opened, on these terms; it was chased;
 * we were told something of it; something arrived; it was given up. Where each stands is read from those lines at any
 * moment asked about, and never stored, so the two can't disagree. The terms are those it was opened with: a later
 * change to the catalogue changes what is asked next, not what was asked already. They change only by being revised
 * ({@link #revise}), which records what they were, why, and who agreed; and only while there is something still to
 * come.
 *
 * <p>What we are told can put one in danger ({@link #told}): by their own word it can't be met. Nothing is late yet, so
 * there is time to do something: give it a new date, or split it, revising it to what they can do and opening another for
 * the rest, which serves the same one.
 *
 * <p>Two things are said of each, and they move apart: where the expectation stands ({@link Expectation.State}: whether
 * what is expected will come), and how far the work it waits for has got ({@link Work}).
 *
 * <p>Being told is kept apart from knowing. What somebody says of it ({@link #told}) moves it along its milestones, and is
 * shown as their word; only what arrives, and passes our own checks, meets it. Not being told by a milestone's time is
 * noticed as nothing arriving is, so trouble is heard of before it is late.
 *
 * <p>One can also be in danger from what it rests on, without anybody saying a word of it. Whoever knows what rests on what
 * says so ({@link #restingOn}); it is worked out each time, and only its being noticed, and its being over, are recorded.
 *
 * <p>One may serve another ({@link Opening#serves}): tea is served when the cake is here and the kettle has boiled. One
 * that others serve is judged by them alone.
 */
public final class OpenExpectations {

    public static final String SCHEMA = "pkg:schema/open-expectation@1.0";

    /** What can happen to one. */
    public static final String OPENED = "opened";
    public static final String CHASED = "chased";
    public static final String TOLD = "told";
    public static final String ARRIVED = "arrived";
    public static final String GIVEN_UP = "given-up";
    public static final String IN_DANGER = "in-danger";
    public static final String CLEARED = "cleared";
    public static final String REVISED = "revised";
    public static final String CALLED_OFF = "called-off";

    /**
     * What is expected, as it was when it was opened.
     *
     * @param expectation its address, {@code pkg:expectation/<outcome>?id=<cycle>} ({@link #id})
     * @param outcome     the outcome it is a case of
     * @param of          who it is asked of, or null when it is ours
     * @param what        what is expected, in words
     * @param start       when its cycle starts, which its deadline is counted from
     * @param zone        where its times are read
     * @param terms       the outcome's {@code expectation} then
     * @param serves      the address of the one that rests on it, or null
     * @param from        the address of the one it was split from, or null
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Opening(String expectation, String outcome, String of, String what, Instant start, String zone,
            JsonNode terms, String serves, String from) {

        public Opening(String expectation, String outcome, String of, String what, Instant start, String zone,
                JsonNode terms, String serves) {
            this(expectation, outcome, of, what, start, zone, terms, serves, null);
        }

        public Opening {
            Expectation read = Expectation.read(terms);
            if (read.deadline() == null) {
                throw new IllegalArgumentException(expectation + " has no deadline, so it could be waited for for ever");
            }
        }

        /** The same, but for {@code what} by {@code start}: its terms, and whom it is asked of, stay. */
        public Opening changed(String what, Instant start) {
            return new Opening(expectation, outcome, of, what, start, zone, terms, serves, from);
        }

        public Expectation expects() {
            return Expectation.read(terms);
        }

        public Instant chase() {
            return expects().deadline().chase(start, ZoneId.of(zone));
        }

        public Instant giveUp() {
            return expects().deadline().giveUp(start, ZoneId.of(zone));
        }
    }

    /**
     * One thing that happened.
     *
     * @param happened {@link #OPENED}, {@link #CHASED}, {@link #TOLD}, {@link #IN_DANGER}, {@link #CLEARED}, {@link #REVISED},
     *                 {@link #ARRIVED}, {@link #GIVEN_UP} or {@link #CALLED_OFF}
     * @param step     the milestone it is about: the one we were told of, or were chasing; null where it is about none
     * @param why      in words, where there is more to say
     * @param arrived  what arrived, or told us: a reference to it
     * @param facts    what our own checks found of it
     * @param opening  on the line that opens it, and on one that revises it: what is expected from then on
     * @param doubt    why, by what we were told, it can't be met; null if it can
     * @param by       who agreed to a revision, or to call it off
     * @param coming   when they say it will come, if they did
     * @param cause    the address of the one the danger starts with, where it comes from what this one rests on
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Event(String schema, Instant at, String expectation, String happened, String step, String why,
            String arrived, List<Quality.Fact> facts, Opening opening, String doubt, String by,
            Instant coming, String cause) {

        Event(Instant at, String expectation, String happened, String step, String why, String arrived,
                List<Quality.Fact> facts, Opening opening) {
            this(SCHEMA, at, expectation, happened, step, why, arrived, facts, opening, null, null, null, null);
        }
    }

    /** A revision: what was expected before it, and by when; when it was made, why, and who agreed. */
    public record Revision(Instant at, String by, String why, String was, Instant start) {}

    /**
     * A milestone on the way.
     *
     * @param by   when we should have been told by
     * @param told when we were, or null if we haven't been
     * @param says what we were told, in their words or ours: nothing we know
     */
    public record Step(String name, Instant by, Instant told, String says) {}

    /**
     * Where one stands at a moment.
     *
     * @param since   since when it has stood there
     * @param arrived when what met it, or came too late, arrived; null if nothing has
     * @param actions what its policies ask for
     * @param reasons why, in words
     * @param found   what was said of what met it when it arrived, or null
     * @param steps   its milestones, first to last
     * @param danger  why it can't be met, by what we have been told or by what it rests on; null if nothing says so
     * @param revised how it has been revised, oldest first
     * @param parts   those that serve it, which it is judged by; empty for one judged by what arrives
     * @param work    how far the work has got
     */
    public record Standing(Opening opening, Expectation.State state, Instant since, Instant arrived, List<Action> actions,
            List<String> reasons, String found, List<Step> steps, String danger, List<Revision> revised,
            List<Standing> parts, Work work) {

        /** The milestone we should have been told of by {@code now}, and haven't: the last there is, or empty. */
        Optional<Step> overdue(Instant now) {
            return OpenExpectations.overdue(steps, now);
        }

        /** Whether anything is still to come: it is neither met nor given up. */
        public boolean open() {
            return state == Expectation.State.WAITING || state == Expectation.State.IN_DANGER
                    || state == Expectation.State.CHASING;
        }
    }

    /**
     * One in danger from what it rests on.
     *
     * @param why   in words
     * @param cause the address of the one the trouble started with
     */
    public record Held(String why, String cause) {}

    /** Says whether what one rests on puts it in danger. */
    public interface Resting {
        Optional<Held> held(Opening opening, Instant now);
    }

    private final JsonLines<Event> log;
    private volatile Resting resting = (o, now) -> Optional.empty();

    public OpenExpectations(Path file) {
        this.log = new JsonLines<>(file, Event.class);
    }

    /** Has {@code resting} asked, of each one still waited for, whether what it rests on puts it in danger. */
    public void restingOn(Resting resting) {
        this.resting = resting;
    }

    /** {@code outcome}'s expectation for {@code cycle}: {@code pkg:expectation/<outcome>?id=<cycle>}. */
    public static String id(Address outcome, String cycle) {
        return Address.of("expectation", outcome.name()).with("id", cycle).toString();
    }

    /** Opens one, unless it is open already. Returns whether it was opened now. */
    public synchronized boolean open(Opening opening, Instant at) {
        if (opening(opening.expectation()).isPresent()) {
            return false;
        }
        log.add(new Event(at, opening.expectation(), OPENED, null, null, null, null, opening));
        return true;
    }

    /**
     * Records that we were told of {@code step}: {@code says} is what, and {@code what} the message that said so. Returns
     * whether it was recorded now: the same message tells us once.
     */
    public synchronized boolean told(String expectation, Instant at, String step, String what, String says) {
        return told(expectation, at, step, what, says, null);
    }

    /**
     * The same, where what we were told may mean it can't be met: {@code doubt} says why, or is null if it can. The latest
     * word stands, until it is revised.
     */
    public synchronized boolean told(String expectation, Instant at, String step, String what, String says, String doubt) {
        Opening o = opening(expectation).orElseThrow(() -> new IllegalArgumentException("nothing is expected as " + expectation));
        if (o.expects().milestones().stream().noneMatch(m -> m.name().equals(step))) {
            throw new IllegalArgumentException("'" + step + "' isn't a milestone of " + expectation);
        }
        if (events(expectation, TOLD).stream().anyMatch(e -> what.equals(e.arrived()))) {
            return false;
        }
        log.add(new Event(SCHEMA, at, expectation, TOLD, step, says, what, null, null, doubt, null, null, null));
        return true;
    }

    /**
     * Records that we were told when it will come: {@code coming}, by {@code says}, in the message {@code what}. It is
     * their word, so it moves no deadline of ours, but those that rest on it may count on it until it is past.
     */
    public synchronized boolean willCome(String expectation, Instant at, String what, String says, Instant coming) {
        opening(expectation).orElseThrow(() -> new IllegalArgumentException("nothing is expected as " + expectation));
        if (events(expectation, TOLD).stream().anyMatch(e -> what.equals(e.arrived()))) {
            return false;
        }
        log.add(new Event(SCHEMA, at, expectation, TOLD, null, says, what, null, null, null, null, coming, null));
        return true;
    }

    /**
     * How long those that rest on {@code expectation} may have to wait for it, as far as anybody can say at {@code
     * now}: until the time we were last told, if that isn't past, or else until it would be given up. Empty if it isn't
     * late.
     */
    public synchronized Optional<Delay> delay(String expectation, Instant now) {
        Optional<Standing> found = standing(expectation, now);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Standing s = found.get();
        if (!s.parts().isEmpty()) {
            return Delay.worst(s.parts().stream().flatMap(p -> delay(p.opening().expectation(), now).stream()).toList());
        }
        if (s.arrived() != null || s.state() == Expectation.State.CALLED_OFF) {
            return Optional.empty();
        }
        Opening o = s.opening();
        Optional<Event> word = lastWord(expectation, now).filter(e -> e.coming() != null && e.coming().isAfter(now));
        if (s.state() == Expectation.State.WAITING && word.filter(e -> e.coming().isAfter(o.chase())).isEmpty()) {
            return Optional.empty();
        }
        Instant until = word.map(Event::coming).orElse(s.danger() == null && now.isBefore(o.giveUp()) ? o.giveUp() : null);
        return Optional.of(new Delay(expectation, o.what(), word.map(Event::why).orElse(null), until));
    }

    /**
     * Records that {@code what} arrived for one, and what our checks found of it. What fails them doesn't meet it, and
     * something better may still come. Returns whether it was recorded now: the same thing arrives once.
     */
    public synchronized boolean arrived(String expectation, Instant at, String what, Quality found, String why) {
        opening(expectation).orElseThrow(() -> new IllegalArgumentException("nothing is expected as " + expectation));
        if (events(expectation, ARRIVED).stream().anyMatch(e -> what.equals(e.arrived()))) {
            return false;
        }
        log.add(new Event(at, expectation, ARRIVED, null, why, what, found.facts(), null));
        return true;
    }

    /**
     * Revises one to {@code to}, for {@code why}, agreed by {@code by}. What it was stays on record. Returns whether it was
     * revised now, or was so already; refused once it is met or given up, since what is over isn't changed.
     */
    public synchronized boolean revise(Opening to, Instant at, String why, String by) {
        Opening was = opening(to.expectation()).orElseThrow(() -> new IllegalArgumentException("nothing is expected as "
                + to.expectation()));
        if (was.equals(to)) {
            return false;
        }
        Expectation.State state = standing(was, at).state();
        if (state == Expectation.State.MET || state == Expectation.State.BREACHED) {
            throw new IllegalStateException(to.expectation() + " is over, so it can't be revised");
        }
        log.add(new Event(SCHEMA, at, to.expectation(), REVISED, null, why, null, null, to, null, by, null, null));
        return true;
    }

    /**
     * Calls one off, for {@code why}, agreed by {@code by}: from then on nobody waits for it, and what it serves is
     * judged by the others that serve it. Returns whether it was called off now, or was so already; refused once it is
     * met or given up.
     */
    public synchronized boolean callOff(String expectation, Instant at, String why, String by) {
        Opening o = opening(expectation).orElseThrow(() -> new IllegalArgumentException("nothing is expected as " + expectation));
        if (!events(expectation, CALLED_OFF).isEmpty()) {
            return false;
        }
        if (!standing(o, at).open()) {
            throw new IllegalStateException(expectation + " is over, so it can't be called off");
        }
        log.add(new Event(SCHEMA, at, expectation, CALLED_OFF, null, why, null, null, null, null, by, null, null));
        return true;
    }

    /**
     * Notices what hasn't happened: records each one that is past its chase, or its give-up time, with nothing to show
     * for it, or that we should have been told more of by now, and each that is in danger, once each, and each that
     * what it rests on no longer puts in danger. Returns those recorded now, for somebody to act on.
     */
    public synchronized List<Event> look(Instant now) {
        List<Event> out = new ArrayList<>();
        for (Opening o : openings()) {
            if (!serving(o.expectation(), now).isEmpty()) {
                continue;
            }
            Standing s = standing(o, now);
            List<Event> noticed = inDanger(o.expectation());
            if (s.danger() != null && noticed.stream().noneMatch(e -> s.danger().equals(e.why()))) {
                String cause = resting.held(o, now).filter(h -> h.why().equals(s.danger())).map(Held::cause).orElse(null);
                Event e = new Event(SCHEMA, now, o.expectation(), IN_DANGER, null, s.danger(), null, null, null, null, null, null,
                        cause);
                log.add(e);
                out.add(e);
            }
            if (s.state() == Expectation.State.WAITING && !noticed.isEmpty() && noticed.get(noticed.size() - 1).cause() != null) {
                String cause = noticed.get(noticed.size() - 1).cause();
                Event e = new Event(SCHEMA, now, o.expectation(), CLEARED, null, over(cause, now), null, null, null, null, null,
                        null, cause);
                log.add(e);
                out.add(e);
            }
            String happened = switch (s.state()) {
                case CHASING -> CHASED;
                case BREACHED -> GIVEN_UP;
                default -> null;
            };
            String step = CHASED.equals(happened) ? s.overdue(now).map(Step::name).orElse(null) : null;
            if (happened != null && since(o.expectation(), happened).stream()
                    .noneMatch(e -> java.util.Objects.equals(e.step(), step))) {
                Event e = new Event(now, o.expectation(), happened, step, String.join("; ", s.reasons()), null, null, null);
                log.add(e);
                out.add(e);
            }
        }
        return out;
    }

    /** Where {@code expectation} stands at {@code now}, or empty if it had not been opened. */
    public synchronized Optional<Standing> standing(String expectation, Instant now) {
        return opened(now).stream().filter(o -> o.expectation().equals(expectation)).findFirst().map(o -> standing(o, now));
    }

    /** Every one opened by {@code now} that serves no other, by when its cycle starts, each with those that serve it. */
    public synchronized List<Standing> all(Instant now) {
        return opened(now).stream().filter(o -> o.serves() == null).sorted(Comparator.comparing(Opening::start))
                .map(o -> standing(o, now)).toList();
    }

    /** Everything that happened, oldest first. */
    public List<Event> events() {
        return log.all();
    }

    /** Why {@code cause} no longer puts anything in danger. */
    private String over(String cause, Instant now) {
        return standing(cause, now).map(s -> s.arrived() != null ? s.opening().what() + " has come"
                : delay(cause, now).map(Delay::says).orElse(null)).orElse("what it rests on is here, or will be in time");
    }

    /** Each time it was noticed to be in danger, since that was last over. */
    private List<Event> inDanger(String expectation) {
        List<Event> out = new ArrayList<>(since(expectation, IN_DANGER));
        since(expectation, CLEARED).stream().reduce((a, b) -> b).ifPresent(c -> out.removeIf(e -> !e.at().isAfter(c.at())));
        return out;
    }

    private Standing standing(Opening o, Instant now) {
        List<Opening> serving = serving(o.expectation(), now);
        if (!serving.isEmpty()) {
            return together(o, serving.stream().map(p -> standing(p, now)).toList(), now);
        }
        Optional<Event> off = events(o.expectation(), CALLED_OFF).stream().filter(e -> !e.at().isAfter(now)).findFirst();
        if (off.isPresent()) {
            return new Standing(o, Expectation.State.CALLED_OFF, off.get().at(), null, List.of(), List.of(off.get().why()), null,
                    steps(o, now), null, revised(o.expectation(), now), List.of(), work(o, now));
        }
        Expectation terms = o.expects();
        List<Event> came = events(o.expectation(), ARRIVED).stream().filter(e -> !e.at().isAfter(now)).toList();
        List<String> refused = new ArrayList<>();
        Event good = null;
        for (Event e : came) {
            List<String> failures = terms.failures(new Quality(e.facts()));
            if (failures.isEmpty()) {
                good = e;
                break;
            }
            refused.add("what came doesn't meet it: " + (e.why() == null ? String.join(", ", failures) : e.why()));
        }
        Expectation.Verdict v = terms.judge(o.start(), ZoneId.of(o.zone()), good == null ? null
                : new Expectation.Arrival(good.at(), new Quality(good.facts())), now);
        List<String> reasons = new ArrayList<>(refused);
        List<Step> steps = steps(o, now);
        String danger = v.state() == Expectation.State.WAITING || v.state() == Expectation.State.CHASING
                ? danger(o, now) : null;
        List<Revision> revised = revised(o.expectation(), now);
        Optional<Step> late = v.state() == Expectation.State.WAITING ? overdue(steps, now) : Optional.empty();
        if (late.isPresent()) {
            Step s = late.get();
            reasons.add("not " + s.name() + " by " + new Expectation.After(java.time.Duration.ofDays(1)).words(s.by(),
                    ZoneId.of(o.zone())) + "; the owners are told");
            return new Standing(o, Expectation.State.CHASING, s.by(), null, List.of(Action.TELL_OWNERS), reasons, null, steps,
                    danger, revised, List.of(), work(o, now));
        }
        if (good != null && good.why() != null) {
            reasons.add(good.why());
        }
        reasons.addAll(v.reasons());
        Expectation.State state = v.state() == Expectation.State.WAITING && danger != null ? Expectation.State.IN_DANGER
                : v.state();
        Instant since = switch (state) {
            case IN_DANGER -> lastWord(o.expectation(), now).filter(e -> e.doubt() != null).map(Event::at)
                    .orElseGet(() -> inDanger(o.expectation()).stream().map(Event::at).filter(at -> !at.isAfter(now)).findFirst()
                            .orElse(now));
            case WAITING -> events(o.expectation(), OPENED).get(0).at();
            case CHASING -> o.chase();
            case MET -> good.at();
            case BREACHED, CALLED_OFF -> o.giveUp(); // judged, it is never called off
        };
        return new Standing(o, state, since, good == null ? null : good.at(), v.actions(), reasons,
                good == null ? null : good.why(), steps, danger, revised, List.of(), work(o, now));
    }

    /**
     * Why it can't be met: by the last word we had by {@code now}, unless it has been revised since, or by what it
     * rests on.
     */
    private String danger(Opening o, Instant now) {
        return lastWord(o.expectation(), now).map(Event::doubt)
                .orElseGet(() -> resting.held(o, now).map(Held::why).orElse(null));
    }

    private Optional<Event> lastWord(String expectation, Instant now) {
        return since(expectation, TOLD).stream().filter(e -> !e.at().isAfter(now)).reduce((a, b) -> b);
    }

    /**
     * How far the work had got by {@code now}, from what had happened by then. One asked of somebody was asked as it was
     * opened; one of our own is new until something serves it, or it is made. Told that it is done with a doubt, they have
     * done only some of it.
     */
    private Work work(Opening o, Instant now) {
        Expectation terms = o.expects();
        Work w = null;
        for (Event e : log.all().stream().filter(e -> e.expectation().equals(o.expectation()) && !e.at().isAfter(now))
                .sorted(Comparator.comparing(Event::at)).toList()) {
            if (w == null) {
                w = Work.wanted(e.at());
                w = o.of() == null ? w : w.asked(e.at());
            }
            if (e.happened().equals(TOLD)) {
                w = w.told(e.at(), e.why(), e.doubt() == null && terms.milestones().stream()
                        .anyMatch(m -> m.name().equals(e.step()) && m.done()));
            } else if (e.happened().equals(ARRIVED)) {
                w = w.checked(e.at(), terms.failures(new Quality(e.facts())).isEmpty(), e.why());
            }
        }
        return w;
    }

    private List<Revision> revised(String expectation, Instant now) {
        List<Revision> out = new ArrayList<>();
        Opening was = null;
        for (Event e : log.all()) {
            if (e.expectation().equals(expectation) && e.opening() != null && !e.at().isAfter(now)) {
                if (was != null) {
                    out.add(new Revision(e.at(), e.by(), e.why(), was.what(), was.start()));
                }
                was = e.opening();
            }
        }
        return out;
    }

    /** Its milestones, each with what we had been told of it by {@code now}: the first word of each stands. */
    private List<Step> steps(Opening o, Instant now) {
        List<Event> told = events(o.expectation(), TOLD).stream().filter(e -> !e.at().isAfter(now)).toList();
        Instant asked = events(o.expectation(), OPENED).get(0).at();
        return o.expects().milestones().stream().map(m -> {
            Optional<Event> word = told.stream().filter(e -> m.name().equals(e.step())).findFirst();
            return new Step(m.name(), m.by(o.start(), ZoneId.of(o.zone()), asked), word.map(Event::at).orElse(null),
                    word.map(Event::why).orElse(null));
        }).toList();
    }

    /** The last milestone whose time has come with no word of it, nor of one after it. */
    private static Optional<Step> overdue(List<Step> steps, Instant now) {
        Step late = null;
        for (Step s : steps) {
            if (s.told() != null) {
                late = null;
            } else if (!now.isBefore(s.by())) {
                late = s;
            }
        }
        return Optional.ofNullable(late);
    }

    /**
     * As the worst of its parts: met once they all are, and given up as soon as one is. One called off no longer counts,
     * unless they all are.
     */
    private Standing together(Opening o, List<Standing> parts, Instant now) {
        Expectation.State state = parts.stream().map(Standing::state)
                .max(Comparator.comparingInt(OpenExpectations::badness)).orElseThrow();
        List<Standing> why = parts.stream().filter(p -> p.state() == state).toList();
        // It is met when the last of them is, and in trouble from the first that is.
        Instant since = state == Expectation.State.MET || state == Expectation.State.CALLED_OFF
                ? why.stream().map(Standing::since).max(Comparator.naturalOrder()).orElseThrow()
                : why.stream().map(Standing::since).min(Comparator.naturalOrder()).orElseThrow();
        Expectation terms = o.expects();
        return new Standing(o, state, since, state == Expectation.State.MET ? since : null,
                state == Expectation.State.MET ? terms.happy() : state == Expectation.State.BREACHED ? terms.unhappy() : List.of(),
                why.stream().map(p -> p.opening().what()).toList(), null, List.of(),
                parts.stream().map(Standing::danger).filter(java.util.Objects::nonNull).findFirst().orElse(null),
                revised(o.expectation(), now), parts, Work.together(work(o, now).at(Work.State.NEW).orElseThrow(),
                        state == Expectation.State.CALLED_OFF ? parts.stream().map(Standing::work).toList() : parts.stream()
                                .filter(p -> p.state() != Expectation.State.CALLED_OFF).map(Standing::work).toList()));
    }

    private static int badness(Expectation.State s) {
        return switch (s) {
            case CALLED_OFF -> -1;
            case MET -> 0;
            case WAITING -> 1;
            case IN_DANGER -> 2;
            case CHASING -> 3;
            case BREACHED -> 4;
        };
    }

    private List<Opening> openings() {
        return opened(Instant.MAX);
    }

    /** Each one opened by {@code now}, in the order they were opened, as last revised by then. */
    private List<Opening> opened(Instant now) {
        java.util.Map<String, Opening> out = new java.util.LinkedHashMap<>();
        log.all().stream().filter(e -> e.opening() != null && !e.at().isAfter(now))
                .forEach(e -> out.put(e.expectation(), e.opening()));
        return List.copyOf(out.values());
    }

    private Optional<Opening> opening(String expectation) {
        return openings().stream().filter(o -> o.expectation().equals(expectation)).findFirst();
    }

    private List<Opening> serving(String expectation, Instant now) {
        return opened(now).stream().filter(o -> expectation.equals(o.serves())).toList();
    }

    private List<Event> events(String expectation, String happened) {
        return log.all().stream().filter(e -> e.expectation().equals(expectation) && e.happened().equals(happened)).toList();
    }

    /** What has happened to it since it was last revised, or since it was opened. */
    private List<Event> since(String expectation, String happened) {
        List<Event> out = new ArrayList<>();
        for (Event e : log.all()) {
            if (e.expectation().equals(expectation)) {
                if (e.happened().equals(REVISED)) {
                    out.clear();
                } else if (e.happened().equals(happened)) {
                    out.add(e);
                }
            }
        }
        return out;
    }
}

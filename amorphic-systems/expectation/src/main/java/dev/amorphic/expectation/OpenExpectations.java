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
 * something arrived; it was given up. Where each stands is read from those lines at any moment asked about, and never
 * stored, so the two can't disagree. The terms are those it was opened with: a later change to the catalogue changes what
 * is asked next, not what was asked already.
 *
 * <p>One may serve another ({@link Opening#serves}): tea is served when the cake is here and the kettle has boiled. One
 * that others serve is judged by them alone.
 */
public final class OpenExpectations {

    public static final String SCHEMA = "pkg:schema/open-expectation@1.0";

    /** What can happen to one. */
    public static final String OPENED = "opened";
    public static final String CHASED = "chased";
    public static final String ARRIVED = "arrived";
    public static final String GIVEN_UP = "given-up";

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
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Opening(String expectation, String outcome, String of, String what, Instant start, String zone,
            JsonNode terms, String serves) {

        public Opening {
            Expectation read = Expectation.read(terms);
            if (read.deadline() == null) {
                throw new IllegalArgumentException(expectation + " has no deadline, so it could be waited for for ever");
            }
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
     * @param happened {@link #OPENED}, {@link #CHASED}, {@link #ARRIVED} or {@link #GIVEN_UP}
     * @param why      in words, where there is more to say
     * @param arrived  what arrived: a reference to it
     * @param facts    what our own checks found of it
     * @param opening  on the line that opens it
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Event(String schema, Instant at, String expectation, String happened, String why, String arrived,
            List<Quality.Fact> facts, Opening opening) {}

    /**
     * Where one stands at a moment.
     *
     * @param since   since when it has stood there
     * @param arrived when what met it, or came too late, arrived; null if nothing has
     * @param actions what its policies ask for
     * @param reasons why, in words
     * @param parts   those that serve it, which it is judged by; empty for one judged by what arrives
     */
    public record Standing(Opening opening, Expectation.State state, Instant since, Instant arrived, List<Action> actions,
            List<String> reasons, List<Standing> parts) {

        /** Whether anything is still to come: it is neither met nor given up. */
        public boolean open() {
            return state == Expectation.State.WAITING || state == Expectation.State.CHASING;
        }
    }

    private final JsonLines<Event> log;

    public OpenExpectations(Path file) {
        this.log = new JsonLines<>(file, Event.class);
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
        log.add(new Event(SCHEMA, at, opening.expectation(), OPENED, null, null, null, opening));
        return true;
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
        log.add(new Event(SCHEMA, at, expectation, ARRIVED, why, what, found.facts(), null));
        return true;
    }

    /**
     * Notices what hasn't happened: records each one that is past its chase, or its give-up time, with nothing to show for
     * it, once each. Returns those recorded now, for somebody to act on.
     */
    public synchronized List<Event> look(Instant now) {
        List<Event> out = new ArrayList<>();
        for (Opening o : openings()) {
            if (o.start().isAfter(now) || !serving(o.expectation(), now).isEmpty()) {
                continue;
            }
            Standing s = standing(o, now);
            String happened = switch (s.state()) {
                case CHASING -> CHASED;
                case BREACHED -> GIVEN_UP;
                default -> null;
            };
            if (happened != null && events(o.expectation(), happened).isEmpty()) {
                Event e = new Event(SCHEMA, now, o.expectation(), happened, String.join("; ", s.reasons()), null, null, null);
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

    private Standing standing(Opening o, Instant now) {
        List<Opening> serving = serving(o.expectation(), now);
        if (!serving.isEmpty()) {
            return together(o, serving.stream().map(p -> standing(p, now)).toList());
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
            refused.add("what came was refused: " + (e.why() == null ? String.join(", ", failures) : e.why()));
        }
        Expectation.Verdict v = terms.judge(o.start(), ZoneId.of(o.zone()), good == null ? null
                : new Expectation.Arrival(good.at(), new Quality(good.facts())), now);
        List<String> reasons = new ArrayList<>(refused);
        reasons.addAll(v.reasons());
        Instant since = switch (v.state()) {
            case WAITING -> o.start();
            case CHASING -> o.chase();
            case MET -> good.at();
            case BREACHED -> o.giveUp();
        };
        return new Standing(o, v.state(), since, good == null ? null : good.at(), v.actions(), reasons, List.of());
    }

    /** As the worst of its parts: met once they all are, and given up as soon as one is. */
    private static Standing together(Opening o, List<Standing> parts) {
        Expectation.State state = parts.stream().map(Standing::state)
                .max(Comparator.comparingInt(OpenExpectations::badness)).orElseThrow();
        List<Standing> why = parts.stream().filter(p -> p.state() == state).toList();
        // It is met when the last of them is, and in trouble from the first that is.
        Instant since = state == Expectation.State.MET
                ? why.stream().map(Standing::since).max(Comparator.naturalOrder()).orElseThrow()
                : why.stream().map(Standing::since).min(Comparator.naturalOrder()).orElseThrow();
        Expectation terms = o.expects();
        return new Standing(o, state, since, state == Expectation.State.MET ? since : null,
                state == Expectation.State.MET ? terms.happy() : state == Expectation.State.BREACHED ? terms.unhappy() : List.of(),
                why.stream().map(p -> p.opening().what()).toList(), parts);
    }

    private static int badness(Expectation.State s) {
        return switch (s) {
            case MET -> 0;
            case WAITING -> 1;
            case CHASING -> 2;
            case BREACHED -> 3;
        };
    }

    private List<Opening> openings() {
        return log.all().stream().filter(e -> e.happened().equals(OPENED)).map(Event::opening).toList();
    }

    private List<Opening> opened(Instant now) {
        return log.all().stream().filter(e -> e.happened().equals(OPENED) && !e.at().isAfter(now)).map(Event::opening).toList();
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
}

package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.expectation.Delay;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.Rests;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * How the pipelines rest on one another (act 3, slice 1), for the latest night and its month: each outcome that others
 * rest on or that rests on others, where it stands, and by when it needs what it rests on. To the next pipeline, a
 * pipeline is somebody outside: each says only what it rests on itself, and the network is what those come to together.
 * Worked out each time it is asked for, and stored nowhere.
 *
 * <p>Something late travels along it (slice 2). Each hears only of what it rests on itself, and until when; it absorbs that
 * if there is time, and only if not is its own expectation in danger, which those that rest on it then hear of in turn.
 */
final class Network {

    private static final ZoneId ZONE = Deliveries.ZONE;

    private final FileCatalogue published;
    private final Links links;
    private final OpenExpectations open;
    private final Expectations expectations;
    private final Vat vat;
    private final NightlyRuns runs;

    Network(FileCatalogue published, Links links, OpenExpectations open, Expectations expectations, Vat vat, NightlyRuns runs) {
        this.published = published;
        this.links = links;
        this.open = open;
        this.expectations = expectations;
        this.vat = vat;
        this.runs = runs;
        open.restingOn(this::held);
    }

    /**
     * One pipeline's outcome, for one cycle.
     *
     * @param giveUp when it is given up, or null if nothing says
     * @param needs  how long it takes once what it rests on is there, or null if it rests on nothing
     * @param by     the latest that what it rests on will do
     * @param danger why what it rests on puts it in danger, or null: there is time, or it is late or done already
     */
    public record Node(String name, String what, String cycle, String state, Instant giveUp, String needs, Instant by,
            String danger, List<Link> on) {}

    /**
     * One outcome that another rests on.
     *
     * @param cycles how many of its cycles are meant, and {@code here} how many of them are done
     * @param late   how many are late, and {@code until} when the last of those may be here: null where nobody can say
     * @param goesOn what the other goes on with if it isn't there, or null where it can't be done without
     */
    public record Link(String name, String what, int cycles, int here, int late, Instant until, String goesOn) {}

    /**
     * @param nodes  each after all it rests on
     * @param causes where what is late started, in words
     */
    public record View(String day, String night, String month, List<Node> nodes, List<String> causes) {}

    View view(String day) {
        Expectations.View seen = expectations.view(day);
        if (seen.day() == null) {
            throw new IllegalArgumentException("there has been no morning yet: start the books, and run a night");
        }
        LocalDate morning = LocalDate.parse(seen.day());
        Instant now = Expectations.lookedAt(morning);
        String night = runs.runs().stream().map(NightlyRuns.RunRecord::night).filter(n -> n.compareTo(seen.day()) < 0)
                .max(String::compareTo).orElseThrow();
        String month = YearMonth.from(LocalDate.parse(night)).toString();
        JsonNode uses = links.uses();
        Map<String, Rests> rests = links.all();
        Map<String, Entry> outcomes = new TreeMap<>();
        published.current().entries().stream().filter(e -> e.address().kind().equals("outcome"))
                .forEach(e -> outcomes.put(e.address().name(), e));
        List<Node> out = new ArrayList<>();
        Map<String, String> causes = new LinkedHashMap<>();
        for (String name : inOrder(rests, outcomes)) {
            Rests on = rests.get(name);
            String cycle = on != null && on.on().stream().anyMatch(o -> o.cycles() == Rests.Cycles.EACH_DAY) ? month : night;
            Standing s = standing(name, outcomes.get(name), cycle, now);
            Optional<String> danger = on == null || s.giveUp() == null || s.state() != Expectation.State.WAITING
                    && s.state() != Expectation.State.IN_DANGER ? Optional.empty()
                            : on.heldUp(s.giveUp(), ZONE, late(name, on, cycle, now, List.of())).map(d -> why(on, d, s.giveUp()));
            out.add(new Node(name, called(uses, outcomes.get(name)), cycle,
                    word(danger.isPresent() ? Expectation.State.IN_DANGER : s.state()), s.giveUp(),
                    on == null ? null : on.needs().toString(), on == null || s.giveUp() == null ? null : on.latest(s.giveUp(), ZONE),
                    danger.orElse(null),
                    on == null ? List.of() : on.on().stream().filter(o -> outcomes.containsKey(o.outcome().name())).map(o -> {
                        Entry other = outcomes.get(o.outcome().name());
                        // One it goes on without has cycles of its own, such as a week's list: only the latest is used.
                        List<String> cycles = o.needed() ? o.cyclesFor(cycle) : List.of();
                        List<Delay> late = cycles.stream().flatMap(c -> delay(other.address().name(), c, now, List.of(name)).stream())
                                .toList();
                        late.forEach(d -> causes.putIfAbsent(d.expectation(), started(d, now)));
                        return new Link(other.address().name(), called(uses, other), cycles.size(), (int) cycles.stream()
                                .filter(c -> done(other, c, now)).count(), late.size(),
                                Delay.worst(late).map(Delay::until).orElse(null), o.goesOn());
                    }).toList()));
        }
        return new View(seen.day(), night, month, out, List.copyOf(causes.values()));
    }

    /** Every outcome that rests on another that is needed, or that one rests on, each after all of those it needs. */
    private static List<String> inOrder(Map<String, Rests> rests, Map<String, Entry> outcomes) {
        List<String> out = new ArrayList<>();
        rests.keySet().forEach(name -> add(name, rests, outcomes, out, new ArrayList<>()));
        return out;
    }

    private static void add(String name, Map<String, Rests> rests, Map<String, Entry> outcomes, List<String> out,
            List<String> via) {
        if (via.contains(name)) {
            throw new IllegalStateException("outcomes rest on each other in a circle: " + String.join(", ", via) + ", " + name);
        }
        if (out.contains(name) || !outcomes.containsKey(name)) {
            return;
        }
        via.add(name);
        if (rests.containsKey(name)) {
            rests.get(name).on().stream().filter(Rests.On::needed)
                    .forEach(o -> add(o.outcome().name(), rests, outcomes, out, via));
        }
        via.remove(name);
        out.add(name);
    }

    private static String called(JsonNode uses, Entry e) {
        return uses.path("outcome/" + e.address().name()).path("called")
                .asText(e.aspects().get("about").body().path("description").asText());
    }

    private record Standing(Expectation.State state, Instant giveUp) {}

    /** Where {@code cycle} of an outcome stands: as it was opened, or as it would be if it hasn't been yet. */
    private Standing standing(String name, Entry e, String cycle, Instant now) {
        Optional<OpenExpectations.Standing> opened = open.standing(OpenExpectations.id(e.address(), cycle), now);
        if (opened.isPresent()) {
            return new Standing(opened.get().state(), opened.get().opening().giveUp());
        }
        JsonNode terms = e.aspects().containsKey("expectation") ? e.aspects().get("expectation").body() : null;
        if (terms == null) {
            return new Standing(null, null);
        }
        if (cycle.length() == 7) {
            YearMonth month = YearMonth.parse(cycle);
            Instant start = name.equals(Popularity.TITLES) ? Popularity.start(month) : vat.start(month);
            Expectation expected = Expectation.read(terms);
            return new Standing(expected.judge(start, ZONE, null, now).state(), expected.deadline().giveUp(start, ZONE));
        }
        Instant start = Deliveries.cycleStart(cycle);
        return new Standing(expectations.ours(cycle, now).stream().filter(o -> o.outcome().contains("/" + name + "@"))
                .map(o -> Expectation.State.valueOf(o.state().toUpperCase(Locale.ROOT))).findFirst().orElse(null),
                Expectation.read(terms).deadline().giveUp(start, ZONE));
    }

    /** Whether {@code cycle} of it is there to be used, however late it came. */
    private boolean done(Entry e, String cycle, Instant now) {
        Optional<OpenExpectations.Standing> opened = open.standing(OpenExpectations.id(e.address(), cycle), now);
        return opened.isPresent()
                ? opened.get().parts().isEmpty() ? opened.get().arrived() != null
                        : opened.get().parts().stream().allMatch(p -> p.arrived() != null)
                : expectations.delivered(e.address().name(), cycle, now);
    }

    /** Whether what {@code o} rests on puts it in danger, for {@link OpenExpectations} to ask. */
    private Optional<OpenExpectations.Held> held(OpenExpectations.Opening o, Instant now) {
        String name = Address.parse(o.outcome()).name();
        return links.of(name).flatMap(rests -> rests.heldUp(o.giveUp(), ZONE, late(name, rests, cycle(o.expectation()), now,
                List.of())).map(d -> new OpenExpectations.Held(why(rests, d, o.giveUp()), d.expectation())));
    }

    /** What is late of all that {@code cycle} of {@code name} can't do without. */
    private List<Delay> late(String name, Rests rests, String cycle, Instant now, List<String> via) {
        if (via.contains(name)) {
            throw new IllegalStateException("outcomes rest on each other in a circle: " + String.join(", ", via) + ", " + name);
        }
        List<String> on = new ArrayList<>(via);
        on.add(name);
        return rests.on().stream().filter(Rests.On::needed).flatMap(o -> o.cyclesFor(cycle).stream()
                .flatMap(c -> delay(o.outcome().name(), c, now, on).stream())).toList();
    }

    /**
     * What those that rest on {@code cycle} of {@code name} hear: empty if it is here, or not due, or can still be in
     * time. If what it rests on holds it up, it is that; or else its own trouble.
     */
    private Optional<Delay> delay(String name, String cycle, Instant now, List<String> via) {
        if (cycle.length() == 10 && Expectations.lookedAt(LocalDate.parse(cycle).plusDays(1)).isAfter(now)) {
            return Optional.empty(); // a night to come
        }
        Optional<Entry> found = published.current().entries().stream().filter(e -> e.address().kind().equals("outcome")
                && e.address().name().equals(name)).reduce((a, b) -> b);
        if (found.isEmpty() || done(found.get(), cycle, now)) {
            return Optional.empty();
        }
        Standing s = standing(name, found.get(), cycle, now);
        Optional<Rests> rests = links.of(name);
        if (rests.isPresent() && s.giveUp() != null) {
            Optional<Delay> passed = rests.get().heldUp(s.giveUp(), ZONE, late(name, rests.get(), cycle, now, via))
                    .map(d -> rests.get().passedOn(d, ZONE));
            if (passed.isPresent()) {
                return passed;
            }
        }
        String id = OpenExpectations.id(found.get().address(), cycle);
        if (open.standing(id, now).isPresent()) {
            return open.delay(id, now);
        }
        return s.state() != Expectation.State.CHASING && s.state() != Expectation.State.BREACHED ? Optional.empty()
                : Optional.of(new Delay(id, called(links.uses(), found.get()), null, now.isBefore(s.giveUp()) ? s.giveUp() : null));
    }

    private static String cycle(String expectation) {
        return expectation.replaceFirst(".*[?]id=", "");
    }

    /** What started it, and the night it is for. */
    private static String what(Delay d) {
        String cycle = cycle(d.expectation());
        return d.what() + (cycle.length() == 10 ? " for " + Expectations.day(LocalDate.parse(cycle)) : "") + " is late";
    }

    private static String why(Rests rests, Delay d, Instant giveUp) {
        return "all it rests on must be here by " + when(rests.latest(giveUp, ZONE)) + ", and "
                + (d.until() == null ? "nobody can say when it will be" : "may not be until " + when(d.until())) + ", because "
                + what(d).replaceFirst("^The ", "the ") + (d.says() == null ? "" : " (" + d.says() + ")");
    }

    private String started(Delay d, Instant now) {
        Instant until = open.delay(d.expectation(), now).map(Delay::until).orElse(null);
        return what(d) + ". " + (d.says() != null ? d.says() : until == null ? "Nobody can say when it will be here"
                : "There is no word of when it will come, and it is given up on " + when(until)) + ".";
    }

    /** {@code at}, as it is said: Wednesday 3 March 06:00. */
    static String when(Instant at) {
        return Expectations.day(Expectations.day(at)) + " " + at.atZone(ZONE).toLocalTime();
    }

    private static String word(Expectation.State state) {
        return state == null ? "not known" : state.name().toLowerCase(Locale.ROOT);
    }
}

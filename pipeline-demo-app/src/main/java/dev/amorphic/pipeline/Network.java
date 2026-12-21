package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.Rests;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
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
 */
final class Network {

    private static final ZoneId ZONE = Deliveries.ZONE;

    private final FileCatalogue published;
    private final Links links;
    private final OpenExpectations open;
    private final Promises promises;
    private final Vat vat;
    private final NightlyRuns runs;

    Network(FileCatalogue published, Links links, OpenExpectations open, Promises promises, Vat vat, NightlyRuns runs) {
        this.published = published;
        this.links = links;
        this.open = open;
        this.promises = promises;
        this.vat = vat;
        this.runs = runs;
    }

    /**
     * One pipeline's outcome, for one cycle.
     *
     * @param giveUp when it is given up, or null if nothing says
     * @param needs  how long it takes once what it rests on is there, or null if it rests on nothing
     * @param by     the latest that what it rests on will do
     */
    public record Node(String name, String what, String cycle, String state, Instant giveUp, String needs, Instant by,
            List<Link> on) {}

    /**
     * One outcome that another rests on.
     *
     * @param cycles how many of its cycles are meant, and {@code here} how many of them are done
     * @param goesOn what the other goes on with if it isn't there, or null where it can't be done without
     */
    public record Link(String name, String what, int cycles, int here, String goesOn) {}

    /** @param nodes each after all it rests on */
    public record View(String day, String night, String month, List<Node> nodes) {}

    View view(String day) {
        Promises.View seen = promises.view(day);
        if (seen.day() == null) {
            throw new IllegalArgumentException("there has been no morning yet: start the books, and run a night");
        }
        LocalDate morning = LocalDate.parse(seen.day());
        Instant now = Promises.lookedAt(morning);
        String night = runs.runs().stream().map(NightlyRuns.RunRecord::night).filter(n -> n.compareTo(seen.day()) < 0)
                .max(String::compareTo).orElseThrow();
        String month = YearMonth.from(LocalDate.parse(night)).toString();
        JsonNode uses = links.uses();
        Map<String, Rests> rests = links.all();
        Map<String, Entry> outcomes = new TreeMap<>();
        published.current().entries().stream().filter(e -> e.address().kind().equals("outcome"))
                .forEach(e -> outcomes.put(e.address().name(), e));
        List<Node> out = new ArrayList<>();
        for (String name : inOrder(rests, outcomes)) {
            Rests on = rests.get(name);
            String cycle = on != null && on.on().stream().anyMatch(o -> o.cycles() == Rests.Cycles.EACH_DAY) ? month : night;
            Standing s = standing(name, outcomes.get(name), cycle, now);
            out.add(new Node(name, called(uses, outcomes.get(name)), cycle, word(s.state()), s.giveUp(),
                    on == null ? null : on.needs().toString(), on == null || s.giveUp() == null ? null : on.latest(s.giveUp(), ZONE),
                    on == null ? List.of() : on.on().stream().filter(o -> outcomes.containsKey(o.outcome().name())).map(o -> {
                        Entry other = outcomes.get(o.outcome().name());
                        // One it goes on without has cycles of its own, such as a week's list: only the latest is used.
                        List<String> cycles = o.needed() ? o.cyclesFor(cycle) : List.of();
                        return new Link(other.address().name(), called(uses, other), cycles.size(), (int) cycles.stream()
                                .filter(c -> done(other, c, now)).count(), o.goesOn());
                    }).toList()));
        }
        return new View(seen.day(), night, month, out);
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

    /** Where {@code cycle} of an outcome stands: as it was promised, or by what would be promised if it hasn't been yet. */
    private Standing standing(String name, Entry e, String cycle, Instant now) {
        Optional<OpenExpectations.Standing> promised = open.standing(OpenExpectations.id(e.address(), cycle), now);
        if (promised.isPresent()) {
            return new Standing(promised.get().state(), promised.get().opening().giveUp());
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
        return new Standing(promises.ours(cycle, now).stream().filter(o -> o.outcome().contains("/" + name + "@"))
                .map(o -> Expectation.State.valueOf(o.state().toUpperCase(Locale.ROOT))).findFirst().orElse(null),
                Expectation.read(terms).deadline().giveUp(start, ZONE));
    }

    /** Whether {@code cycle} of it is there to be used, however late it came. */
    private boolean done(Entry e, String cycle, Instant now) {
        Optional<OpenExpectations.Standing> promised = open.standing(OpenExpectations.id(e.address(), cycle), now);
        return promised.isPresent()
                ? promised.get().parts().isEmpty() ? promised.get().arrived() != null
                        : promised.get().parts().stream().allMatch(p -> p.arrived() != null)
                : promises.delivered(e.address().name(), cycle, now);
    }

    private static String word(Expectation.State state) {
        return state == null ? "not known" : state.name().toLowerCase(Locale.ROOT);
    }
}

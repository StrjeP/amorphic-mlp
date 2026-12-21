package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.OpenExpectations.Opening;
import dev.amorphic.expectation.OpenExpectations.Standing;
import dev.amorphic.expectation.Work;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import dev.amorphic.records.JsonLines;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What is expected, of us and of others, and what each expectation waits for (act 2). Each morning after a night's run
 * the post is opened: what came is checked and kept, what hasn't come by its time is noticed and chased, and next
 * week's lists are asked for. None of it holds a night's work up.
 *
 * <p>Mornings are simulated, as nights are, at {@link #LOOKED}. A run that skips nights still has every morning between
 * them, one after another, so nothing is noticed later than it would have been.
 */
public final class Expectations {

    /** When we look at the post, each morning. */
    static final LocalTime LOOKED = LocalTime.of(6, 0);
    /** Asked for this many days ahead, so that what is wanted next can be seen. */
    private static final int AHEAD = 6;
    /** Mornings go on for at most this many days after the last night. */
    private static final int MOST_WITHOUT = 40;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK);
    private static final Pattern LIST = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})(-\\d+)?\\.csv");

    private final FileCatalogue published;
    private final Outsiders outsiders;
    private final BookList list;
    private final Orders orders;
    private final Vat vat;
    private final Popularity popularity;
    private final Books books;
    private final Shops shops;
    private final NightlyRuns runs;
    private final Deliveries deliveries;
    private final DeliveryLog log;
    private final DatasetStore store;
    private final Path env;
    private final OpenExpectations open;
    private final JsonLines<Morning> mornings;
    private String failure;

    Expectations(FileCatalogue published, Outsiders outsiders, BookList list, Orders orders, Vat vat,
            Popularity popularity, OpenExpectations open, Books books, Shops shops, NightlyRuns runs, Deliveries deliveries, DeliveryLog log,
            DatasetStore store, Path env, Path records) {
        this.orders = orders;
        this.vat = vat;
        this.popularity = popularity;
        this.open = open;
        this.published = published;
        this.outsiders = outsiders;
        this.list = list;
        this.books = books;
        this.shops = shops;
        this.runs = runs;
        this.deliveries = deliveries;
        this.log = log;
        this.store = store;
        this.env = env;
        this.mornings = new JsonLines<>(records.resolve("mornings.jsonl"), Morning.class);
    }

    /** One morning: what came, and what was chased or given up. */
    public record Morning(String day, List<String> came, List<String> noticed) {}

    /** An outcome of our own, made every night: how its latest night stands, and how far the work of it got. */
    public record Ours(String outcome, String what, String night, String state, List<String> reasons, Work work) {}

    /** One expectation, or one thing it rests on, on each morning that it stood differently from the morning before. */
    public record Story(String id, String what, String of, String on, List<Then> days) {}

    /**
     * How it stood on the morning of {@code day}.
     *
     * @param said what was said, found or agreed that put it there, or null
     */
    public record Then(String day, String state, String said, Work work) {}

    /**
     * @param day     the morning looked at, or null before there has been one
     * @param ours    what we make ourselves, every night
     * @param asked   what rests on others, by when it is for
     * @param failure what stopped the last morning, or null
     */
    public record View(String day, List<Ours> ours, List<Waited> asked, List<Morning> mornings, String failure) {}

    /**
     * One expectation that rests on others, or one of the things it rests on.
     *
     * @param id     its expectation's address
     * @param of     who it is asked of, or null for what is expected of us
     * @param on     the day it is for
     * @param since  since when it has stood as it does
     * @param giveUp when it is given up
     * @param found  what we found of what came, or null
     * @param steps  what we should be told on the way, and what we have been
     * @param danger why it can't be met, by what we have been told, or null
     * @param revised what it was before, each time it was changed: why, and who agreed
     * @param work   how far the work has got, whoever does it: apart from whether the expectation will be met
     */
    public record Waited(String id, String what, String of, String on, String state, Instant since, Instant chase, Instant giveUp,
            List<String> reasons, String found, List<OpenExpectations.Step> steps, String danger,
            List<OpenExpectations.Revision> revised, List<Waited> parts, Work work) {

        static Waited of(Standing s) {
            Opening o = s.opening();
            return new Waited(o.expectation(), o.what(), o.of(), cycle(o).toString(), s.state().name().toLowerCase(Locale.ROOT), s.since(),
                    o.chase(), o.giveUp(), s.reasons(), s.found(), s.steps(), s.danger(), s.revised(),
                    s.parts().stream().map(Waited::of).toList(), s.work());
        }
    }

    static Instant lookedAt(LocalDate day) {
        return day.atTime(LOOKED).atZone(Deliveries.ZONE).toInstant();
    }

    /** Publishes what is asked of the suppliers, the wholesalers and the accountant, and has the mornings there have been. */
    public synchronized List<String> start() {
        List<String> changes;
        try {
            changes = new ArrayList<>(Books.publish(published, new ObjectMapper(new YAMLFactory())
                    .readTree(Files.readString(env.resolve("suppliers.yaml")))));
            changes.addAll(orders.publish());
            changes.addAll(vat.publish());
        } catch (IOException e) {
            throw new UncheckedIOException("can't read suppliers.yaml", e);
        }
        books.nights().stream().map(Books.Night::night).max(String::compareTo).ifPresent(this::afterNight);
        return changes;
    }

    /**
     * Has every morning up to the one after {@code night}, from the Monday of the first week whose sales say what was
     * sold. What goes wrong is kept to be shown, and that morning is had again next time.
     */
    public synchronized void afterNight(String night) {
        Optional<LocalDate> first = books.nights().stream().map(n -> LocalDate.parse(n.night())).min(LocalDate::compareTo)
                .map(d -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
        if (first.isEmpty() || BookList.weekly(published).isEmpty()) {
            return;
        }
        haveMornings(last().map(d -> d.plusDays(1)).orElse(first.get()), LocalDate.parse(night).plusDays(1));
    }

    /**
     * Has every morning up to {@code until}, though no night is run before them: what others owe us still comes, or
     * doesn't. Only once the shops' files have ended: a night they have files for is to be run.
     */
    public synchronized View mornings(String until) {
        LocalDate last = last().orElseThrow(() -> new IllegalArgumentException(
                "there has been no morning yet: start the books, and run a night"));
        LocalDate day;
        try {
            day = LocalDate.parse(until);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + until + "' isn't a day: give a date, such as 2027-03-05");
        }
        LocalDate night = books.nights().stream().map(n -> LocalDate.parse(n.night())).max(LocalDate::compareTo).orElseThrow();
        if (day.isAfter(night.plusDays(MOST_WITHOUT))) {
            throw new IllegalArgumentException("that is more than " + MOST_WITHOUT + " days after the last night, " + night);
        }
        for (LocalDate d = last; d.isBefore(day); d = d.plusDays(1)) {
            if (filesFor(d.toString())) {
                throw new IllegalArgumentException("the shops have files for the night of " + d + ": run it first");
            }
        }
        haveMornings(last.plusDays(1), day);
        return view(null);
    }

    private boolean filesFor(String night) {
        return Files.isDirectory(env.resolve("data").resolve("shops").resolve(night));
    }

    private void haveMornings(LocalDate from, LocalDate until) {
        try {
            for (LocalDate day = from; !day.isAfter(until); day = day.plusDays(1)) {
                morning(day);
            }
            failure = null;
        } catch (RuntimeException e) {
            failure = e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    public String failure() {
        return failure;
    }

    private Optional<LocalDate> last() {
        List<Morning> all = mornings.all();
        return all.isEmpty() ? Optional.empty() : Optional.of(LocalDate.parse(all.get(all.size() - 1).day()));
    }

    private void morning(LocalDate day) {
        Instant now = lookedAt(day);
        for (BookList.AskedOf a : BookList.weekly(published)) {
            ask(a, day);
        }
        orders.send(now);
        List<String> waiting = months(day);
        outsiders.morning(day);
        List<String> came = new ArrayList<>(shops.takeIn(now));
        List<String> noticed = new ArrayList<>();
        // A night held for a shop's file is run as soon as it is here, and what waited for the night goes on.
        for (String night : shops.ready(runs.runs())) {
            String stopped = runs.run(night).failure();
            noticed.add("the night of " + DAY.format(LocalDate.parse(night)) + (stopped == null
                    ? " was held, and has been run now that every shop's file is in" : " was run again, and stopped: " + stopped));
            waiting = months(day);
        }
        noticed.addAll(0, waiting);
        for (BookList.AskedOf a : BookList.weekly(published)) {
            came.addAll(open(a, now));
        }
        came.addAll(orders.takeIn(now));
        came.addAll(vat.takeIn(now));
        for (OpenExpectations.Event e : open.look(now)) {
            Standing s = open.standing(e.expectation(), now).orElseThrow();
            if (e.cause() != null) {
                noticed.add(s.opening().what() + (e.happened().equals(OpenExpectations.CLEARED) ? ": out of danger, since "
                        : ": in danger, since ") + e.why());
                continue;
            }
            if (e.happened().equals(OpenExpectations.IN_DANGER)) {
                noticed.add(s.opening().what() + ", is in danger: " + e.why());
                continue;
            }
            if (s.opening().of() == null) {
                noticed.add(s.opening().what() + ", for " + DAY.format(cycle(s.opening())) + ": not done, so we are late");
                continue;
            }
            boolean refused = open.events().stream().anyMatch(x -> x.expectation().equals(e.expectation())
                    && x.happened().equals(OpenExpectations.ARRIVED));
            noticed.add(s.opening().what() + (e.step() != null ? ": no word that it is " + e.step() + ", so "
                    : " for " + DAY.format(cycle(s.opening())) + (refused ? ": not enough that we can use has come, so "
                            : " hasn't come, so ")) + s.opening().of()
                    + (e.happened().equals(OpenExpectations.CHASED) ? " has been chased" : " has been given up on"));
        }
        chase(now);
        popularity.tell(now);
        mornings.add(new Morning(day.toString(), came, noticed));
    }

    /** Sends out what is made of a whole month, if it is over and every night of it is here. Returns what can't go. */
    private List<String> months(LocalDate day) {
        List<String> cant = new ArrayList<>(vat.send(day));
        cant.addAll(popularity.send(day));
        return cant;
    }

    /** Opens what is expected of {@code a} for its latest day and the next, and what of ours rests on it. */
    private void ask(BookList.AskedOf a, LocalDate day) {
        LocalDate next = day.plusDays(AHEAD).with(TemporalAdjusters.previousOrSame(a.asked().every()));
        for (LocalDate cycle : List.of(next.minusWeeks(1), next)) {
            if (cycle.isBefore(first())) {
                continue;
            }
            Instant start = cycle.atStartOfDay(Deliveries.ZONE).toInstant();
            String serves = null;
            if (a.asked().serves() != null) {
                Entry ours = published.current().entries().stream().filter(e -> e.address().equals(a.asked().serves()))
                        .findFirst().orElseThrow();
                serves = OpenExpectations.id(ours.address(), cycle.toString());
                open.open(new Opening(serves, ours.address().toString(), null, about(ours), start,
                        Deliveries.ZONE.getId(), ours.aspects().get("expectation").body(), null), lookedAt(day));
            }
            open.open(new Opening(OpenExpectations.id(a.entry().address(), cycle.toString()), a.entry().address().toString(),
                    a.asked().of(), a.what(), start, Deliveries.ZONE.getId(), a.entry().aspects().get("expectation").body(),
                    serves), lookedAt(day));
        }
    }

    private static String about(Entry e) {
        return e.aspects().get("about").body().path("description").asText();
    }

    private LocalDate first() {
        return books.nights().stream().map(n -> LocalDate.parse(n.night())).min(LocalDate::compareTo).orElseThrow()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** Takes in what {@code a}'s supplier has sent by {@code now}: checked first, and kept only if it passes. */
    private List<String> open(BookList.AskedOf a, Instant now) {
        List<String> out = new ArrayList<>();
        for (Outsiders.Came c : outsiders.from(a.asked().of())) {
            Matcher name = LIST.matcher(c.name());
            if (c.at().isAfter(now) || !name.matches()) {
                continue;
            }
            String cycle = name.group(1);
            String id = OpenExpectations.id(a.entry().address(), cycle);
            if (open.standing(id, now).isEmpty()) {
                continue; // not asked for
            }
            String stored = "lists/" + Outsiders.slug(a.asked().of()) + "/" + c.name();
            if (open.events().stream().anyMatch(e -> e.expectation().equals(id) && stored.equals(e.arrived()))) {
                continue; // taken in before
            }
            BookList.Checked checked;
            Table table = null;
            try {
                table = Table.parse(c.text(), c.name());
                checked = list.check(a.asked().of(), stored, table, now);
            } catch (IllegalArgumentException e) {
                checked = new BookList.Checked(Quality.Fact.of(stored, "complete", false, java.util.Map.of()), e.getMessage());
            }
            Quality found = Quality.of(checked.fact());
            if (checked.problem() == null) {
                // Kept before it is recorded: a line that says it came must have something to show.
                store.write(stored, table);
                if (log.deliveries().stream().noneMatch(d -> stored.equals(d.dataset().stored()))) {
                    String what = a.entry().address().name();
                    log.append(new Delivery(a.location(), Delivery.LIVE, cycle, new Dataset(Dataset.id(what, cycle,
                            log.count(what, cycle) + 1), null, stored, Dataset.hash(store.bytes(stored))), null, null,
                            c.at(), found));
                }
            } else {
                outsiders.to(a.asked().of(), day(now) + "-refused-" + c.name().replace(".csv", ".txt"),
                        "Your list for " + DAY.format(LocalDate.parse(cycle)) + " can't be used: " + checked.problem()
                                + ". Please send it again.\n");
            }
            open.arrived(id, c.at(), stored, found, checked.problem());
            out.add(a.what() + " for " + DAY.format(LocalDate.parse(cycle))
                    + (checked.problem() == null ? "" : ": refused, " + checked.problem()));
        }
        return out;
    }

    /** Sends a chase for each one on record: written down first, so one that was never sent is sent now, and only once. */
    private void chase(Instant now) {
        for (OpenExpectations.Event e : open.events()) {
            if (e.happened().equals(OpenExpectations.CHASED)) {
                Standing s = open.standing(e.expectation(), now).orElseThrow();
                if (s.opening().of() == null) {
                    continue; // ours to do: there is nobody to chase
                }
                String what = s.opening().what();
                boolean order = !e.expectation().contains("/list-from-");
                outsiders.to(s.opening().of(), day(e.at()) + "-chase-" + e.expectation().replaceFirst(".*[?]id=", "")
                        + (e.step() == null ? "" : "-" + e.step()) + ".txt", (Shops.owes(s.opening()) ? Shops.chasing(s.opening()) : order ? what : "Your list for "
                                + DAY.format(cycle(s.opening()))) + (Shops.owes(s.opening()) ? "" : e.step() == null ? " hasn't come."
                                        : ": you haven't told us it is " + e.step() + ".") + " We need it by " + s.opening().expects().deadline().giveUp()
                                .words(s.opening().giveUp(), Deliveries.ZONE) + ".\n");
            }
        }
    }

    static String day(LocalDate day) {
        return DAY.format(day);
    }

    static LocalDate day(Instant at) {
        return at.atZone(Deliveries.ZONE).toLocalDate();
    }

    private static LocalDate cycle(Opening o) {
        return day(o.start());
    }

    /** @param day the morning asked about, or null for the latest there has been */
    public synchronized View view(String day) {
        LocalDate asked = parse(day);
        if (asked == null) {
            return new View(null, List.of(), List.of(), List.of(), failure);
        }
        Instant now = lookedAt(asked);
        return new View(asked.toString(), ours(now), open.all(now).stream().filter(s -> !Shops.uneventful(s, asked)).map(Waited::of).toList(),
                mornings.all().stream().filter(m -> m.day().compareTo(asked.toString()) <= 0).toList(), failure);
    }

    /**
     * Each expectation, and each thing one rests on, that {@code named} names, morning by morning: by its number, such
     * as an order's or a day, or by any words of what it is.
     */
    public synchronized List<Story> stories(String named) {
        String wanted = named.toLowerCase(Locale.ROOT).strip();
        Map<String, Story> out = new java.util.LinkedHashMap<>();
        Map<String, Then> latest = new java.util.HashMap<>();
        LocalDate last = last().orElse(LocalDate.MIN);
        java.util.Set<String> uneventful = last().isEmpty() ? java.util.Set.of() : open.all(lookedAt(last)).stream()
                .filter(s -> Shops.uneventful(s, last)).map(s -> s.opening().expectation()).collect(java.util.stream.Collectors.toSet());
        for (Morning m : mornings.all()) {
            for (Standing whole : open.all(lookedAt(LocalDate.parse(m.day())))) {
                if (uneventful.contains(whole.opening().expectation())) {
                    continue; // a night whose files all came in time, one of many
                }
                for (Standing s : java.util.stream.Stream.concat(java.util.stream.Stream.of(whole), whole.parts().stream()).toList()) {
                    Opening o = s.opening();
                    String cycle = o.expectation().replaceFirst(".*[?]id=", "").toLowerCase(Locale.ROOT);
                    // As it was named at any time: an order that was split is still the order it was.
                    if (!out.containsKey(o.expectation()) && !cycle.equals(wanted)
                            && !o.what().toLowerCase(Locale.ROOT).contains(wanted)) {
                        continue;
                    }
                    List<Then> days = new ArrayList<>(out.containsKey(o.expectation()) ? out.get(o.expectation()).days() : List.of());
                    Instant now = lookedAt(LocalDate.parse(m.day()));
                    // A way out chosen the same morning leaves it on track by the end of it: both are part of the story.
                    if (s.state() != Expectation.State.IN_DANGER) {
                        inDanger(s, now).ifPresent(why -> days.add(new Then(m.day(), word(Expectation.State.IN_DANGER), why, s.work())));
                    }
                    Then then = new Then(m.day(), word(s.state()), said(s, now), s.work());
                    Then was = latest.put(o.expectation(), then);
                    boolean answered = !days.isEmpty() && days.get(days.size() - 1).day().equals(m.day());
                    if (was == null || answered || !was.state().equals(then.state()) || !was.work().equals(then.work())) {
                        days.add(then);
                    }
                    out.put(o.expectation(), new Story(o.expectation(), o.what(), o.of(), cycle(o).toString(), days));
                }
            }
        }
        return List.copyOf(out.values());
    }

    private static String word(Expectation.State state) {
        return state.name().toLowerCase(Locale.ROOT);
    }

    /** Why it, or something it rests on, was found to be in danger on the morning of {@code now}; empty if it wasn't. */
    private Optional<String> inDanger(Standing s, Instant now) {
        List<String> about = java.util.stream.Stream.concat(java.util.stream.Stream.of(s), s.parts().stream())
                .map(x -> x.opening().expectation()).toList();
        return open.events().stream().filter(e -> e.happened().equals(OpenExpectations.IN_DANGER) && e.at().equals(now)
                && about.contains(e.expectation())).map(OpenExpectations.Event::why).findFirst();
    }

    /** What put it where it is: why it is in danger or called off, how it was changed that morning, or what was last heard. */
    private String said(Standing s, Instant now) {
        if (s.danger() != null) {
            return s.danger();
        }
        if (s.state() == Expectation.State.CALLED_OFF) {
            return s.parts().isEmpty() ? s.reasons().get(0) : null;
        }
        Optional<OpenExpectations.Revision> changed = s.revised().stream().filter(r -> r.at().equals(now)).reduce((a, b) -> b);
        if (changed.isPresent()) {
            Opening o = s.opening();
            return "now " + (changed.get().start().equals(o.start()) ? o.what() : "for " + DAY.format(cycle(o)))
                    + ": agreed by " + changed.get().by();
        }
        Optional<OpenExpectations.Event> cleared = open.events().stream().filter(e -> e.happened()
                .equals(OpenExpectations.CLEARED) && e.at().equals(now) && e.expectation().equals(s.opening().expectation()))
                .findFirst();
        if (cleared.isPresent()) {
            return cleared.get().why();
        }
        List<Work.Reached> reached = s.work().reached();
        return reached.get(reached.size() - 1).why();
    }

    /** What the governor proposes to buy, as of the latest morning. */
    public synchronized List<Governance.Proposal> proposals() {
        return orders.proposals(last().orElse(null));
    }

    /** Each order's expectation, and the item it is for. */
    synchronized Map<String, String> ordered() {
        Map<String, String> out = new TreeMap<>();
        orders.made().forEach(o -> out.put(o.expectation(), o.item()));
        return out;
    }

    /** Approves an order the governor proposes, or a way out for one in danger, on the latest morning. */
    public synchronized Governance.Outcome approve(String id, String by) {
        return orders.approve(id, by, last().orElse(null));
    }

    public synchronized Vat.View vat() {
        return vat.view(last().map(Expectations::lookedAt).orElse(null));
    }

    /** The popular books, as they were last sent. */
    public synchronized Popularity.View popularity() {
        return popularity.view(last().map(Expectations::lookedAt).orElse(null));
    }

    /** Agrees, as {@code by}, that the site may have the popular books, and sends the latest month there is, if one is over. */
    public synchronized Popularity.View agreeToPopularity(String by) {
        LocalDate day = last().orElseThrow(() -> new IllegalArgumentException(
                "there are no sales by book to start from yet: start the books, and run a night"));
        popularity.agree(by, day);
        popularity.send(day);
        return popularity();
    }

    public BookList.View bookList(String day) {
        LocalDate asked = parse(day);
        return list.view(asked == null ? null : lookedAt(asked));
    }

    private LocalDate parse(String day) {
        LocalDate last = last().orElse(null);
        if (day == null) {
            return last;
        }
        LocalDate asked;
        try {
            asked = LocalDate.parse(day);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + day + "' isn't a day: give a date, such as 2027-02-09");
        }
        if (last == null || asked.isAfter(last)) {
            throw new IllegalArgumentException(last == null ? "there has been no morning yet: start the books, and run a night"
                    : "the latest morning is " + last + ": run more nights to go on");
        }
        return asked;
    }

    /** The night before {@code now}, for each outcome we make every night. */
    private List<Ours> ours(Instant now) {
        return ours(day(now).minusDays(1).toString(), now);
    }

    /** {@code night}, for each outcome we make every night, as it stood at {@code now}. */
    List<Ours> ours(String night, Instant now) {
        List<Ours> out = new ArrayList<>();
        if (!filesFor(night)) {
            return out; // no shop sent anything, so nothing was to be made
        }
        Address report = deliveries.servingRecipe();
        out.add(ours("The daily sales report", report, report == null ? null : deliveries.expectation(report),
                deliveries.location(), night, now));
        published.current().entries().stream().filter(e -> e.address().kind().equals("outcome")
                && e.address().name().equals(Books.SALES)).findFirst().ifPresent(e -> out.add(ours("Sales by book",
                        e.address(), Expectation.read(e.aspects().get("expectation").body()), Books.LOCATION, night, now)));
        return out;
    }

    /** Whether {@code night} of the report, or of the sales by book, had been delivered by {@code now}, in time or not. */
    boolean delivered(String name, String night, Instant now) {
        Address location = name.equals(Books.SALES) ? Books.LOCATION : deliveries.location();
        return log.of(location, Delivery.LIVE, night).filter(d -> !d.at().isAfter(now)).isPresent();
    }

    private Ours ours(String what, Address outcome, Expectation expected, Address location, String night, Instant now) {
        if (expected == null || location == null) {
            return new Ours(outcome == null ? null : outcome.toString(), what, night, "not known", List.of("nothing says what is expected"),
                    Work.wanted(Deliveries.cycleStart(night)));
        }
        Instant start = Deliveries.cycleStart(night);
        Optional<Delivery> came = log.of(location, Delivery.LIVE, night).filter(d -> !d.at().isAfter(now));
        Expectation.Verdict v = expected.judge(start, Deliveries.ZONE,
                came.map(d -> new Expectation.Arrival(d.at(), d.quality())).orElse(null), now);
        // Ours, so every state of it is seen: a run that stopped says where.
        Work work = Work.wanted(start);
        Optional<String> stopped = location.equals(Books.LOCATION)
                ? books.nights().stream().filter(n -> n.night().equals(night)).reduce((a, b) -> b).map(n -> said(n.failure()))
                : runs.runs().stream().filter(r -> r.night().equals(night) && !Delivery.SHADOW.equals(r.environment()))
                        .reduce((a, b) -> b).map(r -> said(r.failure()));
        if (came.isPresent()) {
            work = work.asked(start).told(start, null, false).checked(came.get().at(),
                    expected.failures(came.get().quality()).isEmpty(), null);
        } else if (stopped.isPresent()) {
            work = work.asked(start).told(start, null, false).stopped(start, stopped.get());
        }
        return new Ours(outcome.toString(), what, night, v.state().name().toLowerCase(Locale.ROOT), v.reasons(), work);
    }

    private static String said(String failure) {
        return failure == null ? "it wasn't delivered" : failure;
    }
}

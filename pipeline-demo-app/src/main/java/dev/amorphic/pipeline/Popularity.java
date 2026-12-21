package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Decisions;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.expectation.OpenExpectations;
import dev.amorphic.expectation.OpenExpectations.Opening;
import dev.amorphic.expectation.OpenExpectations.Standing;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The popular books of a month, for a site that ranks them (act 2, slice 5). It is a new reader of data that is there
 * already: the planner is told what the delivery log holds, and starts from that, so no sales file is read again.
 *
 * <p>It is also data leaving the building. Nothing goes until a person has agreed to it, and then only what the outcome's
 * expectation says may leave, checked at the door whatever the step that made it says.
 */
public final class Popularity {

    static final String TITLES = "popular-titles";
    static final Address OUTCOME = Address.parse("pkg:outcome/popular-titles@1.*");
    static final Address LOCATION = Address.parse("pkg:location/to-the-popularity-site");
    private static final Address INPUT = Address.parse("pkg:schema/kept-sales@1.0");
    private static final Address SCHEMA = Address.parse("pkg:schema/popular-titles@1.0");
    private static final String SHARE = "share";
    /** Expected by this day of the next month. */
    private static final int BY = 3;
    private static final int TOP = 10;

    private final Composer composer;
    private final FileCatalogue published;
    private final Problems problems;
    private final Outsiders outsiders;
    private final BookList list;
    private final Approvals approvals;
    private final Decisions decisions;
    private final OpenExpectations open;
    private final DeliveryLog log;
    private final KeptSales kept;
    private final DatasetStore store;
    private final Path env;
    private final Path records;

    Popularity(Composer composer, FileCatalogue published, Problems problems, Outsiders outsiders, BookList list,
            Approvals approvals, Decisions decisions, OpenExpectations open, DeliveryLog log, DatasetStore store, Path env,
            Path records) {
        this.composer = composer;
        this.published = published;
        this.problems = problems;
        this.outsiders = outsiders;
        this.list = list;
        this.approvals = approvals;
        this.decisions = decisions;
        this.open = open;
        this.log = log;
        this.kept = new KeptSales(log);
        this.store = store;
        this.env = env;
        this.records = records;
    }

    /** One book, as it leaves. */
    public record Title(String item, String title, int copies) {}

    /**
     * How the report is made.
     *
     * @param have   what the planner was told we hold of the nights so far
     * @param passes whole reads of the shops' orders it takes
     * @param nightFromFiles what one night would take, if it were made from the shops' files again
     */
    public record Way(String recipe, String plan, List<String> steps, String have, long passes, long nightFromFiles) {}

    /**
     * @param by       who asks
     * @param asks     what for
     * @param mayLeave the only columns that may go
     * @param shops    the shops counted, once it is sent, and before that those that have agreed
     * @param agreed   who agreed to send it, or null: until then nothing goes
     * @param month    the latest month expected, or null
     * @param state    where that expectation stands
     * @param missing  the month's nights with no sales added up: nothing goes until there are none
     * @param refused  why what was made wasn't sent, or null
     * @param leftOut  the shops whose sales aren't in it
     * @param books    how many books it names, and {@code copies} how many were sold of them
     * @param top      the first of them
     */
    public record View(String by, String asks, List<String> mayLeave, List<String> shops, String agreed, Way way,
            String month, String expected, String state, List<String> missing, String refused, String sent,
            List<String> leftOut, int books, int copies, List<Title> top) {}

    /** Read each time, since a person changes it: a shop that agrees, or no longer does, counts from the next month sent. */
    private JsonNode file() {
        Path file = env.resolve("popularity.yaml");
        try {
            return new ObjectMapper(new YAMLFactory()).readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + file, e);
        }
    }

    private static List<String> shops(JsonNode file) {
        List<String> out = new ArrayList<>();
        file.path("shops").path("agreed").forEach(s -> out.add(s.asText()));
        return out;
    }

    private Optional<Entry> outcome() {
        return published.current().entries().stream().filter(e -> e.address().kind().equals("outcome")
                && e.address().name().equals(TITLES)).findFirst();
    }

    private Optional<String> agreed() {
        return decisions.all().stream().filter(d -> SHARE.equals(d.kind()) && LOCATION.equals(d.subject()))
                .map(dev.amorphic.approval.Decision::by).findFirst();
    }

    /** What we hold of {@code nights}, as a problem for the planner. */
    private Problems.Spec problem(Collection<Delivery> nights) {
        Clause held = KeptSales.held(nights).orElseThrow(() -> new IllegalArgumentException(
                "no sales by book have been added up, so there is nothing to start from"));
        return problems.get(TITLES).with("sales", held);
    }

    /**
     * Agrees to send the report, as {@code by}, on the morning of {@code day}: written down first, then published, with a
     * recipe the planner makes from what is held already. Agreeing again changes nothing.
     */
    void agree(String by, LocalDate day) {
        JsonNode file = file();
        String who = file.path("by").asText();
        Problems.Spec problem = problem(log.deliveries().stream().filter(d -> d.location().equals(Books.LOCATION)
                && d.environment().equals(Delivery.LIVE)).toList());
        if (agreed().isEmpty()) {
            approvals.on(day.toString()).byHand(by, SHARE, LOCATION, who + " may have each month's popular books.",
                    List.of("only these leave: " + String.join(", ", mayLeave(file)),
                            "from the shops that have agreed: " + String.join(", ", shops(file))), List.of(), null, true);
        }
        if (outcome().isEmpty()) {
            for (String schema : List.of("kept-sales-1.0.json", "popular-titles-1.0.json")) {
                Books.schema(env, records, schema);
            }
            Books.publish(published, file);
            Books.outcome(published, problem, INPUT, file.path("asks").asText(), file.path("outcome"));
        }
    }

    private static List<String> mayLeave(JsonNode file) {
        return Expectation.read(file.path("outcome").path("expectation")).mayLeave();
    }

    /** The day {@code month}'s report is expected by, unless it was first asked for later. */
    static Instant start(YearMonth month) {
        return month.plusMonths(1).atDay(BY).atStartOfDay(Deliveries.ZONE).toInstant();
    }

    private static String expectation(YearMonth month) {
        return OpenExpectations.id(Address.of("outcome", TITLES), month.toString());
    }

    private Optional<Delivery> made(YearMonth month) {
        return log.of(LOCATION, Delivery.LIVE, month.toString());
    }

    /**
     * Once a month is over, opens what is expected of its report and sends it: made and checked, kept, then posted, so
     * stopping anywhere on the way sends it once. Returns what can't be done, to be noticed.
     */
    List<String> send(LocalDate day) {
        YearMonth month = YearMonth.from(day).minusMonths(1);
        Map<LocalDate, Delivery> nights = kept.nights(month);
        if (outcome().isEmpty() || nights.isEmpty()) {
            return List.of();
        }
        Instant now = Expectations.lookedAt(day);
        Entry ours = outcome().get();
        JsonNode file = file();
        // By the 3rd; or the day after it was first asked for, where that is later.
        LocalDate by = month.plusMonths(1).atDay(BY);
        by = day.plusDays(1).isAfter(by) ? day.plusDays(1) : by;
        open.open(new Opening(expectation(month), ours.address().toString(), null, Vat.name(month) + "'s popular books",
                by.atStartOfDay(Deliveries.ZONE).toInstant(), Deliveries.ZONE.getId(),
                ours.aspects().get("expectation").body(), null), now);
        List<String> noticed = new ArrayList<>();
        if (made(month).isEmpty()) {
            List<String> missing = kept.missing(month);
            if (!missing.isEmpty()) {
                return day.getDayOfMonth() > 1 ? List.of() : List.of(Vat.name(month) + "'s popular books can't go to "
                        + file.path("by").asText() + ": the sales aren't added up for " + String.join(", ", missing));
            }
            make(month, nights, shops(file), now).ifPresent(why -> noticed.add(Vat.name(month)
                    + "'s popular books weren't sent: " + why));
        }
        made(month).ifPresent(d -> {
            outsiders.to(file.path("by").asText(), Expectations.day(d.at()) + "-" + TITLES + "-" + month + ".csv",
                    store.read(d.dataset().stored()).table().text());
            open.arrived(expectation(month), d.at(), d.dataset().stored(), d.quality(), "sent to " + file.path("by").asText());
        });
        return noticed;
    }

    /** Makes the month's report, and keeps it to be sent if it is all that is expected. Returns why it isn't. */
    private Optional<String> make(YearMonth month, Map<LocalDate, Delivery> nights, List<String> shops, Instant now) {
        if (!(Planner.plan(problem(nights.values()).over(published.current())) instanceof PlanResult.Found)) {
            return Optional.of("what we hold of its nights isn't enough to make them from");
        }
        // Who had agreed, and the titles as we know them now, are kept with it: neither changes what was sent.
        Set<String> selling = shops(nights.values());
        store.write(counted(month), Table.of(List.of("shop", "agreed"), selling.stream()
                .map(s -> List.of(s, shops.contains(s) ? "yes" : "no")).toList()));
        String books = TITLES + "/" + month + "/books.csv";
        store.write(books, Table.of(List.of("item", "title", "kind"), list.view(now).books().stream()
                .map(b -> List.of(b.item(), b.title(), b.kind())).toList()));
        ObjectNode body = Envelope.body().put("month", month.toString()).put("books", books);
        nights.values().forEach(d -> body.withArray("sales").add(d.dataset().stored()));
        shops.forEach(s -> body.withArray("shops").add(s));
        Run run = composer.run(OUTCOME, Envelope.request(new Aspect(INPUT, body)), null);
        if (run.failed()) {
            return Optional.of("step '" + run.failure().step() + "': " + run.failure().reason());
        }
        String stored = run.result().path("titles").asText();
        Table table = store.read(stored).table();
        Expectation expected = Expectation.read(outcome().orElseThrow().aspects().get("expectation").body());
        Quality found = run.quality().plus(List.of(expected.leaving(stored, table.columns()),
                namesNobody(stored, table, selling)));
        List<String> failures = expected.failures(found);
        if (!failures.isEmpty()) {
            String why = String.join("; ", failures);
            return open.arrived(expectation(month), now, stored, found, why) ? Optional.of(why) : Optional.empty();
        }
        log.append(new Delivery(LOCATION, Delivery.LIVE, month.toString(), new Dataset(Dataset.id(TITLES, month.toString(), 1),
                SCHEMA, stored, Dataset.hash(store.bytes(stored))), run.recipe().address(), run.request().id(), now, found));
        return Optional.empty();
    }

    /** Whether no value in what is about to leave is a shop or a customer, whatever its column is called. */
    private Quality.Fact namesNobody(String stored, Table table, Set<String> shops) {
        Set<String> names = new HashSet<>(shops);
        store.reference("customers.csv").rows().forEach(r -> names.add(r.get(0)));
        return naming(stored, table, names);
    }

    private static String counted(YearMonth month) {
        return TITLES + "/" + month + "/shops.csv";
    }

    static Quality.Fact naming(String stored, Table table, Set<String> names) {
        long found = table.rows().stream().flatMap(List::stream).filter(names::contains).count();
        return Quality.Fact.of(stored, "names-nobody", found == 0, Map.of("rows_checked", (long) table.size(),
                "names_found", found));
    }

    private Set<String> shops(Collection<Delivery> nights) {
        Set<String> out = new TreeSet<>();
        for (Delivery d : nights) {
            Table t = store.read(d.dataset().stored()).table();
            t.rows().forEach(r -> out.add(r.get(t.column("shop"))));
        }
        return out;
    }

    /** Tells the site, once, of each month that wasn't sent in time. */
    void tell(Instant now) {
        for (Standing s : open.all(now)) {
            if (Address.parse(s.opening().outcome()).name().equals(TITLES) && s.state() == Expectation.State.BREACHED && s.arrived() == null) {
                outsiders.to(file().path("by").asText(), Expectations.day(s.opening().giveUp()) + "-late-" + cycle(s.opening()) + ".txt",
                        Vat.name(cycle(s.opening())) + "'s popular books are late. We will send them once they are right.\n");
            }
        }
    }

    private static YearMonth cycle(Opening o) {
        return YearMonth.parse(o.expectation().replaceFirst(".*[?]id=", ""));
    }

    /** @param now the latest morning, or null before there has been one */
    View view(Instant now) {
        JsonNode file = file();
        String who = file.path("by").asText();
        String asks = file.path("asks").asText();
        Optional<Entry> ours = outcome();
        if (ours.isEmpty()) {
            return new View(who, asks, mayLeave(file), shops(file), null, null, null, null, null, List.of(), null, null,
                    List.of(), 0, 0, List.of());
        }
        List<String> mayLeave = Expectation.read(ours.get().aspects().get("expectation").body()).mayLeave();
        String by = agreed().orElse(null);
        Optional<Standing> latest = now == null ? Optional.empty() : open.all(now).stream()
                .filter(s -> s.opening().outcome().equals(ours.get().address().toString())).reduce((a, b) -> b);
        YearMonth month = latest.map(s -> cycle(s.opening())).orElse(null);
        Way way = way(month);
        if (month == null) {
            return new View(who, asks, mayLeave, shops(file), by, way, null, null, null, List.of(), null, null, List.of(), 0, 0,
                    List.of());
        }
        Optional<Delivery> made = made(month);
        List<Title> titles = new ArrayList<>();
        List<String> leftOut = new ArrayList<>();
        List<String> shops = shops(file);
        if (made.isPresent()) {
            Table t = store.read(made.get().dataset().stored()).table();
            t.rows().forEach(r -> titles.add(new Title(r.get(t.column("item")), r.get(t.column("title")),
                    Integer.parseInt(r.get(t.column("copies"))))));
            shops.clear();
            store.read(counted(month)).table().rows().forEach(r -> (r.get(1).equals("yes") ? shops : leftOut).add(r.get(0)));
        }
        return new View(who, asks, mayLeave, shops, by, way, month.toString(),
                Expectations.day(latest.get().opening().start()).toString(), latest.get().state().name().toLowerCase(Locale.ROOT),
                made.isPresent() ? List.of() : kept.missing(month),
                made.isPresent() ? null : latest.get().reasons().stream().filter(r -> r.startsWith("what came")).findFirst()
                        .map(r -> r.replaceFirst("^what came doesn't meet it: ", "")).orElse(null),
                made.map(d -> Expectations.day(d.at()).toString()).orElse(null), leftOut, titles.size(),
                titles.stream().mapToInt(Title::copies).sum(), titles.stream().limit(TOP).toList());
    }

    private Way way(YearMonth month) {
        Recipe recipe = composer.recipe(OUTCOME);
        Collection<Delivery> nights = month == null ? log.deliveries().stream()
                .filter(d -> d.location().equals(Books.LOCATION) && d.environment().equals(Delivery.LIVE)).toList()
                : kept.nights(month).values();
        Problems.Spec problem = problem(nights);
        long passes = Planner.plan(problem.over(published.current())) instanceof PlanResult.Found f
                ? f.plan().cost().get("passes") : 0;
        // The same question for one night, had nobody kept anything: from the shops' files.
        long fromFiles = Planner.plan(problems.get(Books.SALES).without("orders").over(published.current()))
                instanceof PlanResult.Found f ? f.plan().cost().get("passes") : 0;
        return new Way(recipe.address().toString(), recipe.plan().toString(),
                recipe.steps().stream().map(Recipe.Step::name).collect(Collectors.toList()),
                problem.have().get("sales").toString(), passes, fromFiles);
    }
}

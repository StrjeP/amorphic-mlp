package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.PlannedRecipes;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.steps.Work;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import dev.amorphic.records.JsonLines;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sales by book (act 2, slice 0). From February 2027 the shops' files say what was sold, and the Stock team adds up each
 * night's sales by shop and item. It reads the orders Intake staged for the report, so nothing is landed or checked
 * twice, and it never holds the report up: it runs once the report's run is over.
 *
 * <p>Nothing here happens until the books are started ({@link #start}): the team's step and outcome are published then,
 * the planner makes the recipe, and nights Intake has staged already are added up too.
 */
public final class Books {

    static final String STOCK = "stock";
    static final String SALES = "sales-by-book";
    static final Address OUTCOME = Address.parse("pkg:outcome/sales-by-book@1.*");
    static final Address LOCATION = Address.parse("pkg:location/sales-by-book");
    private static final Address SCHEMA = Address.parse("pkg:schema/sales-by-book@1.0");
    private static final Address ORDERS = Address.parse("pkg:schema/orders@1.0");
    private static final String INTAKE = "pkg:pipeline/intake-land-orders@";
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    private final Composer composer;
    private final FileCatalogue published;
    private final Problems problems;
    private final NightlyRuns runs;
    private final DeliveryLog log;
    private final DatasetStore store;
    private final Path env;
    private final Path records;
    private final Clock clock;
    private final JsonLines<Night> nights;

    public Books(Composer composer, FileCatalogue published, Problems problems, NightlyRuns runs, DeliveryLog log,
            DatasetStore store, Path env, Path records, Clock clock) {
        this.composer = composer;
        this.published = published;
        this.problems = problems;
        this.runs = runs;
        this.log = log;
        this.store = store;
        this.env = env;
        this.records = records;
        this.clock = clock;
        this.nights = new JsonLines<>(records.resolve("books.jsonl"), Night.class);
    }

    /**
     * One night's sales by book.
     *
     * @param sales   where they were written, or null if the run failed
     * @param dataset the delivered sales' inventory id, or null
     * @param items   how many different items sold
     * @param passes  whole reads of the night's orders
     * @param failure what stopped the run, or null
     */
    public record Night(String night, Instant at, String recipe, String plan, String sales, String dataset, int items,
            int sold, int returned, int passes, int copies, String failure) {}

    /**
     * @param already whether the books had been started before, so nothing was published now
     * @param changes the catalogue changes made
     * @param steps   the recipe's steps, in order
     * @param caughtUp the nights Intake had staged already, added up now
     */
    public record Started(boolean already, String recipe, String plan, List<String> steps, List<String> changes,
            List<Night> caughtUp) {}

    /** Publishes Stock's step and the outcome, unless they are there, and adds up the nights already staged. */
    public synchronized Started start() {
        boolean already = started();
        List<String> changes = already ? List.of() : publish();
        List<Night> caughtUp = new ArrayList<>();
        Set<String> done = new LinkedHashSet<>();
        nights.all().stream().filter(n -> n.failure() == null).forEach(n -> done.add(n.night()));
        for (NightlyRuns.RunRecord r : runs.runs()) {
            if (staged(r) != null && !done.contains(r.night()) && namesItems(staged(r))) {
                done.add(r.night());
                caughtUp.add(run(r));
            }
        }
        Recipe recipe = composer.recipe(OUTCOME);
        return new Started(already, recipe.address().toString(), recipe.plan().toString(),
                recipe.steps().stream().map(Recipe.Step::name).toList(), changes, caughtUp);
    }

    /**
     * Adds up the night a run of the report has just staged, once the books are started. The report is out by then, and
     * whatever goes wrong here is recorded against the books, never against it.
     */
    public synchronized void afterNight(NightlyRuns.RunRecord report) {
        String orders = staged(report);
        if (orders == null || !started()) {
            return;
        }
        try {
            if (namesItems(orders)) {
                run(report);
            }
        } catch (RuntimeException e) {
            nights.add(new Night(report.night(), clock.instant(), null, null, null, null, 0, 0, 0, 0, 0,
                    e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    /** Every night's run, oldest first. */
    public List<Night> nights() {
        return nights.all();
    }

    private boolean started() {
        return published.current().catalogue().outcomes().stream().anyMatch(r -> r.address().name().equals(SALES));
    }

    private List<String> publish() {
        Path file = env.resolve("books.yaml");
        JsonNode books;
        try {
            books = YAML.readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read " + file, e);
        }
        schema(env, records, SALES + "-1.0.json");
        List<String> changes = new ArrayList<>(publish(published, books));
        changes.add(outcome(published, problems.get(SALES), ORDERS,
                "The night's sales by shop and item, from the orders Intake staged for the report.", books.path("outcome")));
        return changes;
    }

    /** Copies a schema into the run's records, if they were made before there was one. */
    static void schema(Path env, Path records, String name) {
        Path schema = Path.of("schemas", name);
        try {
            if (!Files.exists(records.resolve(schema))) {
                Files.copy(env.resolve(schema), records.resolve(schema));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't copy " + schema, e);
        }
    }

    /**
     * Publishes the outcome {@code spec} is for, with the recipe the planner makes for it and the aspects of
     * {@code outcome}. Returns the change made.
     */
    static String outcome(FileCatalogue published, Problems.Spec spec, Address input, String description, JsonNode outcome) {
        Problem problem = spec.over(published.current());
        if (!(Planner.plan(problem) instanceof PlanResult.Found found)) {
            throw new IllegalStateException("the planner found no way to the " + spec.name().replace('-', ' '));
        }
        Recipe recipe = PlanRecipe.of(PlannedRecipes.next(Address.of("outcome", spec.name()), published.current().catalogue()),
                input, description, problem, found.plan());
        Map<String, JsonNode> aspects = PlannedRecipes.aspects(recipe, published.current().version());
        aspects.remove("visibility"); // there is no recipe it would replace, so nothing to try it beside
        outcome.properties().forEach(p -> aspects.put(p.getKey(), p.getValue()));
        return add(published, recipe.address(), aspects, "Made by the planner from " + recipe.plan() + ".");
    }

    /** Appends the {@code changes} of a file like {@code books.yaml}, leaving out entries that are there already. */
    static List<String> publish(FileCatalogue published, JsonNode file) {
        List<String> changes = new ArrayList<>();
        for (JsonNode change : file.path("changes")) {
            Address entry = Address.parse(change.path("entry").asText());
            if (published.current().entries().stream().anyMatch(e -> e.address().equals(entry))) {
                continue; // a start that stopped half way
            }
            Map<String, JsonNode> aspects = new LinkedHashMap<>();
            change.properties().stream().filter(p -> !Set.of("entry", "note").contains(p.getKey()))
                    .forEach(p -> aspects.put(p.getKey(), p.getValue()));
            changes.add(add(published, entry, aspects, change.path("note").asText(null)));
        }
        return changes;
    }

    private static String add(FileCatalogue published, Address entry, Map<String, JsonNode> aspects, String note) {
        return switch (published.append(STOCK, entry, aspects, note)) {
            case FileCatalogue.Added a -> "change " + a.position() + ": " + entry;
            case FileCatalogue.Refused r -> throw new IllegalStateException("the catalogue refused " + entry + ": "
                    + r.reason());
        };
    }

    /** Where Intake staged the orders in a run of the report, or null if it didn't. */
    private static String staged(NightlyRuns.RunRecord report) {
        return report.steps().stream().filter(s -> s.served().startsWith(INTAKE) && s.staged() != null)
                .map(NightlyRuns.StepRecord::staged).findFirst().orElse(null);
    }

    /** Whether the night's orders say what was sold: the shops' files don't before February 2027. */
    private boolean namesItems(String orders) {
        return store.columns(orders).contains("item");
    }

    private Night run(NightlyRuns.RunRecord report) {
        String night = report.night();
        String orders = staged(report);
        // What Intake found of these orders goes with them, so nobody has to find it again.
        Quality known = new Quality(report.quality().stream().filter(f -> f.dataset().equals(orders)).toList());
        Envelope request = known.on(Envelope.request(new Aspect(ORDERS, Envelope.body().put("orders", orders)
                .put("night", night))));
        Run run = composer.run(OUTCOME, request, null);
        int passes = 0;
        int copies = 0;
        for (Run.StepRun s : run.steps()) {
            Work w = Work.from(s.output());
            passes += w.passes();
            copies += w.copies();
        }
        String recipe = run.recipe().address().toString();
        String plan = run.recipe().plan() == null ? null : run.recipe().plan().toString();
        Night made;
        if (run.failed()) {
            made = new Night(night, clock.instant(), recipe, plan, null, null, 0, 0, 0, passes, copies,
                    "step '" + run.failure().step() + "': " + run.failure().reason());
        } else {
            JsonNode result = run.result();
            String sales = result.path("sales").asText();
            Set<Quality.Fact> facts = new LinkedHashSet<>(known.facts());
            facts.addAll(run.quality().facts());
            Dataset dataset = new Dataset(Dataset.id(SALES, night, log.count(SALES, night) + 1), SCHEMA, sales,
                    Dataset.hash(store.bytes(sales)));
            log.append(new Delivery(LOCATION, Delivery.LIVE, night, dataset, run.recipe().address(), run.request().id(),
                    Deliveries.runStarts(night, null).plusMillis(report.tookMs()).plus(run.took()),
                    new Quality(List.copyOf(facts))));
            made = new Night(night, clock.instant(), recipe, plan, sales, dataset.id().toString(),
                    result.path("items").asInt(), result.path("sold").asInt(), result.path("returned").asInt(), passes,
                    copies, null);
        }
        nights.add(made);
        return made;
    }
}

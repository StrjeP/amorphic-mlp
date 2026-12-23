package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.steps.Work;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Bundle;
import dev.amorphic.planner.Cost;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Runs the daily sales report for a night, and records what each run cost: the passes it made over the orders
 * and the copies it staged, step by step, with the team that owns each step. One JSON line per run, appended and
 * never changed.
 */
public final class NightlyRuns {

    public static final Address OUTCOME = Address.parse("pkg:outcome/daily-sales-report@1.*");
    static final Address NIGHT = Address.parse("pkg:schema/night@1.0");

    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final Composer composer;
    private final Function<Recipe, Composer> composerFor;
    private final Supplier<CatalogueCopy> catalogue;
    private final Path records;
    private final Clock clock;
    private final List<RunRecord> held = new ArrayList<>();
    private Deliveries deliveries;
    private Governance governance;
    private FallbackGate gate;
    private java.util.function.Consumer<RunRecord> after = r -> { };
    private java.util.function.Consumer<String> before = night -> { };
    private Function<String, Instant> filesIn = night -> null;

    /** @param records where each run is appended as a JSON line, or null to keep them in memory only */
    public NightlyRuns(Composer composer, Supplier<CatalogueCopy> catalogue, Path records, Clock clock) {
        this(composer, null, catalogue, records, clock);
    }

    /**
     * @param composerFor a composer that runs just the recipe given, on the same steps, for a recipe that isn't in
     *                    the catalogue (the planner's, before it is added); null if there is none
     */
    public NightlyRuns(Composer composer, Function<Recipe, Composer> composerFor, Supplier<CatalogueCopy> catalogue,
            Path records, Clock clock) {
        this.composer = composer;
        this.composerFor = composerFor;
        this.catalogue = catalogue;
        this.records = records;
        this.clock = clock;
        if (records != null && Files.exists(records)) {
            readBack();
        }
    }

    /**
     * Governs each night's run (slice 8): the fallback runs only on nights {@code governance} still holds it for, through
     * {@code gate}, the composer's recipes; after each delivered night, the governor ends a wait it was in. Returns this.
     */
    public NightlyRuns governed(Governance governance, FallbackGate gate) {
        this.governance = governance;
        this.gate = gate;
        return this;
    }

    /** Calls {@code after} with each night's run once it is over (act 2: others read what it staged). Returns this. */
    public NightlyRuns then(java.util.function.Consumer<RunRecord> after) {
        this.after = after;
        return this;
    }

    /**
     * Calls {@code before} with each night before it is run (act 3: that is when its files are owed), and takes its run
     * to start once {@code filesIn}, when the last of them came, if that is later than it would have; null if none was.
     * Returns this.
     */
    public NightlyRuns waitingFor(java.util.function.Consumer<String> before, Function<String, Instant> filesIn) {
        this.before = before;
        this.filesIn = filesIn;
        return this;
    }

    /** When night {@code night}'s run starts: at its time the morning after, or once its last file came. */
    Instant starts(String night, java.time.LocalTime starts) {
        Instant due = Deliveries.runStarts(night, starts);
        Instant in = filesIn.apply(night);
        return in == null || in.isBefore(due) ? due : in;
    }

    /** Delivers each night's reports through {@code deliveries} (slice 6). Returns this. */
    public NightlyRuns delivering(Deliveries deliveries) {
        this.deliveries = deliveries;
        return this;
    }

    /**
     * One step of a run: who owns it, what served it (canonical address text), what it cost, and what the catalogue
     * says it costs ({@code catalogued}: measure to amount, empty when the catalogue says nothing). A part of a bundle
     * names it ({@code bundle}); its catalogued cost is the bundle's ({@link BundleRecord}), so it has none of its own.
     */
    public record StepRecord(String step, String owner, String served, int passes, int copies, long rowsRead,
            long rowsWritten, long bytesRead, long bytesWritten, String staged, Map<String, Long> catalogued,
            String bundle) {

        public StepRecord {
            catalogued = catalogued == null ? Map.of() : Map.copyOf(catalogued);
        }

        /** Whether what the step did agrees with what the catalogue says it costs, measure by measure. */
        public boolean asCatalogued() {
            return catalogued.getOrDefault(PASSES, 0L) == passes && catalogued.getOrDefault(COPIES, 0L) == copies;
        }
    }

    /**
     * A bundle's parts as one pass in a run: its address, its parts, what they did together and what the catalogue
     * says they cost sharing a pass ({@link Bundle#cost}).
     */
    public record BundleRecord(String bundle, List<String> parts, int passes, int copies, Map<String, Long> catalogued) {

        public BundleRecord {
            parts = List.copyOf(parts);
            catalogued = catalogued == null ? Map.of() : Map.copyOf(catalogued);
        }

        public boolean asCatalogued() {
            return catalogued.getOrDefault(PASSES, 0L) == passes && catalogued.getOrDefault(COPIES, 0L) == copies;
        }
    }

    static final String PASSES = "passes";
    static final String COPIES = "copies";

    /**
     * One night's run.
     *
     * @param report  where the report was published, or null if the run failed
     * @param failure what stopped the run, or null
     * @param waves   the steps by wave: the steps of a wave ran side by side
     * @param bundles the steps that ran as one pass
     * @param quality the facts the report carries (slice 5): what each step measured on the data, and who measured
     *                it; on a failed run, the failing check's among them
     * @param environment where its report was delivered (slice 6): {@code live} for the published recipe, {@code shadow}
     *                for one on trial beside it, null if it wasn't delivered
     * @param dataset the delivered report's inventory id, or null
     * @param shadow  the run of the recipe on trial that ran beside this one, if any (in what a run returns; each is
     *                recorded on its own)
     */
    public record RunRecord(String night, String outcome, String plan, Instant at, long tookMs, String report,
            int regions, String failure, int passes, int copies, List<StepRecord> steps, List<List<String>> waves,
            List<BundleRecord> bundles, List<Quality.Fact> quality, String environment, String dataset,
            RunRecord shadow) {

        public RunRecord {
            waves = waves == null ? List.of() : waves.stream().map(List::copyOf).toList();
            bundles = bundles == null ? List.of() : List.copyOf(bundles);
            quality = quality == null ? List.of() : List.copyOf(quality);
        }

        RunRecord withShadow(RunRecord shadow) {
            return new RunRecord(night, outcome, plan, at, tookMs, report, regions, failure, passes, copies, steps,
                    waves, bundles, quality, environment, dataset, shadow);
        }
    }

    /**
     * Runs the report for {@code night} and records the run, whether it delivered or failed. Its report is delivered
     * to live, and a recipe on trial, run beside it, delivers to shadow.
     */
    public RunRecord run(String night) {
        return run(night, null);
    }

    /**
     * As {@link #run(String)}, with the recipe on trial's run taken to start at {@code shadowStarts} the morning after
     * (null: with the published one's, at 02:00): a late night, forced.
     */
    public RunRecord run(String night, java.time.LocalTime shadowStarts) {
        before.accept(night);
        RunRecord run = run(night, composer, OUTCOME, null, true, shadowStarts);
        if (governance != null) {
            governance.afterNight(night);
        }
        after.accept(run);
        return run;
    }

    /**
     * Runs {@code recipe}, one that isn't in the catalogue yet, for {@code night}, as {@code caller} (the recipe may be
     * private to them), and records the run like any other.
     */
    public RunRecord run(String night, Recipe recipe, String caller) {
        if (composerFor == null) {
            throw new IllegalStateException("this app can only run the catalogue's recipes");
        }
        return run(night, composerFor.apply(recipe), recipe.address(), caller, false, null);
    }

    private RunRecord run(String night, Composer composer, Address outcome, String caller, boolean deliver,
            java.time.LocalTime shadowStarts) {
        try {
            LocalDate.parse(night);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + night + "' isn't a night: give a date, such as 2026-12-10");
        }
        Instant at = clock.instant();
        Envelope request = Envelope.request(new Aspect(NIGHT, Envelope.body().put("night", night)));
        Run run = deliver && gate != null && governance != null
                ? gate.holding(governance.holdsFallback(night), () -> composer.run(outcome, request, caller))
                : composer.run(outcome, request, caller);
        CatalogueCopy copy = catalogue.get();
        boolean delivering = deliver && deliveries != null;
        RunRecord served = record(night, run, at, copy, delivering ? Delivery.LIVE : null,
                delivering ? starts(night, null) : null);
        record(served);
        if (!deliver) {
            return served;
        }
        Run.RecipeShadow beside;
        try {
            beside = run.completed().get(2, java.util.concurrent.TimeUnit.MINUTES).recipeShadow();
        } catch (java.util.concurrent.TimeoutException | java.util.concurrent.ExecutionException e) {
            return served;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return served;
        }
        if (beside == null) {
            return served;
        }
        RunRecord shadow = record(night, beside.run(), at, copy, delivering ? Delivery.SHADOW : null,
                delivering ? starts(night, shadowStarts) : null);
        record(shadow);
        return served.withShadow(shadow);
    }

    /**
     * What {@code run} did, as a record; with {@code environment} set, its report (if it made one) is delivered there,
     * landing when the run, taken to start at {@code starts}, finished.
     */
    private RunRecord record(String night, Run run, Instant at, CatalogueCopy copy, String environment,
            Instant starts) {
        List<StepRecord> steps = new ArrayList<>();
        for (Run.StepRun s : run.steps()) {
            Work w = Work.from(s.output());
            Address served = s.route().served().resolved();
            Address bundle = s.step().bundle();
            steps.add(new StepRecord(s.step().name(), owner(copy, served), served.toString(), w.passes(), w.copies(),
                    w.rowsRead(), w.rowsWritten(), w.bytesRead(), w.bytesWritten(), w.staged(),
                    bundle == null ? catalogued(copy, served).measures() : Map.of(),
                    bundle == null ? null : bundle.toString()));
        }
        List<BundleRecord> bundles = new ArrayList<>();
        run.recipe().bundles().forEach((bundle, parts) -> {
            List<StepRecord> ran = steps.stream().filter(s -> parts.contains(s.step())).toList();
            if (ran.size() == parts.size()) {
                List<Action> actions = ran.stream().map(s -> action(copy, Address.parse(s.served()))).toList();
                bundles.add(new BundleRecord(bundle.toString(), parts, ran.stream().mapToInt(StepRecord::passes).sum(),
                        ran.stream().mapToInt(StepRecord::copies).sum(), Bundle.cost(actions).measures()));
            }
        });
        JsonNode result = run.failed() ? null : run.result();
        String report = result == null ? null : result.path("report").asText(null);
        Delivery delivered = environment == null || report == null ? null
                : deliveries.deliver(night, environment, run.recipe().address(), run.request().id(), report,
                        starts.plus(run.took()), run.quality());
        return new RunRecord(night, run.recipe().address().toString(),
                run.recipe().plan() == null ? null : run.recipe().plan().toString(), at,
                run.took().toMillis(), result == null ? null : result.path("report").asText(null),
                result == null ? 0 : result.path("regions").asInt(),
                run.failure() == null ? null : "step '" + run.failure().step() + "': " + run.failure().reason(),
                steps.stream().mapToInt(StepRecord::passes).sum(), steps.stream().mapToInt(StepRecord::copies).sum(),
                List.copyOf(steps), run.recipe().waves(), bundles, run.quality().facts(),
                delivered == null ? null : environment,
                delivered == null ? null : delivered.dataset().id().toString(), null);
    }

    /**
     * Rebuilds night {@code night}'s report with the recipe serving now, delivering it to shadow (slice 9): a fix that
     * differs on purpose corrects past nights this way, each compared with what live showed, before any name moves.
     * The fallback doesn't run beside it.
     */
    public RunRecord replay(String night) {
        try {
            LocalDate.parse(night);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + night + "' isn't a night: give a date, such as 2027-01-04");
        }
        Instant at = clock.instant();
        Envelope request = Envelope.request(new Aspect(NIGHT, Envelope.body().put("night", night)));
        Run run = gate != null ? gate.holding(false, () -> composer.run(OUTCOME, request, null))
                : composer.run(OUTCOME, request, null);
        RunRecord replayed = record(night, run, at, catalogue.get(), deliveries == null ? null : Delivery.SHADOW,
                starts(night, null));
        record(replayed);
        return replayed;
    }

    /** Every run recorded, oldest first. */
    public synchronized List<RunRecord> runs() {
        return List.copyOf(held);
    }

    /** What the catalogue says one step of {@code served} costs. */
    static Cost catalogued(CatalogueCopy copy, Address served) {
        Action a = action(copy, served);
        return a == null ? Cost.NONE : a.cost();
    }

    private static Action action(CatalogueCopy copy, Address served) {
        return copy.catalogue().actions().stream().filter(a -> a.address().equals(served)).findFirst().orElse(null);
    }

    /** The owner the catalogue names for the capability {@code served} realises, or null if it names none. */
    static String owner(CatalogueCopy copy, Address served) {
        Address capability = Address.of(served.kind(), served.name());
        return copy.entries().stream().filter(e -> e.address().equals(capability)).findFirst()
                .map(Entry::aspects).map(a -> a.get("owner"))
                .map(a -> a.body().path("name").asText(null)).orElse(null);
    }

    private synchronized void record(RunRecord r) {
        held.add(r);
        if (records == null) {
            return;
        }
        try {
            Files.createDirectories(records.getParent());
            Files.writeString(records, JSON.writeValueAsString(r) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("can't record the run in " + records, e);
        }
    }

    private void readBack() {
        try {
            for (String line : Files.readAllLines(records, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    held.add(JSON.readValue(line, RunRecord.class));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the runs back from " + records, e);
        }
    }
}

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
     */
    public record RunRecord(String night, String outcome, String plan, Instant at, long tookMs, String report,
            int regions, String failure, int passes, int copies, List<StepRecord> steps, List<List<String>> waves,
            List<BundleRecord> bundles, List<Quality.Fact> quality) {

        public RunRecord {
            waves = waves == null ? List.of() : waves.stream().map(List::copyOf).toList();
            bundles = bundles == null ? List.of() : List.copyOf(bundles);
            quality = quality == null ? List.of() : List.copyOf(quality);
        }
    }

    /** Runs the report for {@code night} and records the run, whether it delivered or failed. */
    public RunRecord run(String night) {
        return run(night, composer, OUTCOME, null);
    }

    /**
     * Runs {@code recipe}, one that isn't in the catalogue yet, for {@code night}, as {@code caller} (the recipe may be
     * private to them), and records the run like any other.
     */
    public RunRecord run(String night, Recipe recipe, String caller) {
        if (composerFor == null) {
            throw new IllegalStateException("this app can only run the catalogue's recipes");
        }
        return run(night, composerFor.apply(recipe), recipe.address(), caller);
    }

    private RunRecord run(String night, Composer composer, Address outcome, String caller) {
        try {
            LocalDate.parse(night);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + night + "' isn't a night: give a date, such as 2026-12-10");
        }
        Instant at = clock.instant();
        Envelope request = Envelope.request(new Aspect(NIGHT, Envelope.body().put("night", night)));
        Run run = composer.run(outcome, request, caller);
        CatalogueCopy copy = catalogue.get();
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
        RunRecord r = new RunRecord(night, run.recipe().address().toString(),
                run.recipe().plan() == null ? null : run.recipe().plan().toString(), at,
                run.took().toMillis(), result == null ? null : result.path("report").asText(null),
                result == null ? 0 : result.path("regions").asInt(),
                run.failure() == null ? null : "step '" + run.failure().step() + "': " + run.failure().reason(),
                steps.stream().mapToInt(StepRecord::passes).sum(), steps.stream().mapToInt(StepRecord::copies).sum(),
                List.copyOf(steps), run.recipe().waves(), bundles, run.quality().facts());
        record(r);
        return r;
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

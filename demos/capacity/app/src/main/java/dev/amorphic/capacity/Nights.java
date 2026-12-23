package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.records.JsonLines;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The nights, one after another from {@link #FIRST}: each runs the report's recipe at 02:00 the morning after, delivers
 * the report if there is one, and is judged by the outcome's own expectation when its deadline has passed. A night
 * that fails is over: the next one runs all the same. Nights are simulated, so months take seconds; what a night reads
 * and writes is real.
 */
public final class Nights {

    static final LocalDate FIRST = LocalDate.of(2026, 10, 1);
    /** The last night a request may run to: the story ends with the summer, and the shops are only open so far. */
    static final LocalDate LAST = LocalDate.of(2027, 9, 30);

    private static final Address SALES = Address.parse("pkg:outcome/daily-sales-report@1.*");
    static final Address CUSTOMERS = Address.parse("pkg:outcome/customer-spend@1.*");
    private static final Address NIGHT = Address.parse("pkg:schema/night@1.0");
    private static final ZoneId ZONE = ZoneId.of("Europe/London");
    /** How long to wait for a version on trial, in minutes: longer than its program is given. */
    private static final int WAIT = 3;
    private static final LocalTime STARTS = LocalTime.of(2, 0);

    private final Composer composer;
    private final Supplier<CatalogueCopy> catalogue;
    private final Store store;
    private final DeliveryLog deliveries;
    private final JsonLines<Night> nights;
    private final Governor governor;
    private final Programs programs;
    private final Runnable afterwards;

    /** @param afterwards what is done once a night has been measured: what was approved in advance */
    Nights(Composer composer, Supplier<CatalogueCopy> catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Programs programs, Runnable afterwards, Path records) {
        this.composer = composer;
        this.catalogue = catalogue;
        this.store = store;
        this.deliveries = deliveries;
        this.governor = governor;
        this.programs = programs;
        this.afterwards = afterwards;
        this.nights = new JsonLines<>(records.resolve("nights.jsonl"), Night.class);
    }

    /**
     * One night, as it ended.
     *
     * @param verdict how it stood against the outcome's expectation once its deadline had passed: met or breached
     * @param why     what the verdict rests on, in words
     * @param report  where the report is, or null if there was none
     * @param dataset the delivered report's inventory id, or null
     * @param failure what stopped the run, or null
     * @param used    the bytes on the disk after it
     * @param customers how the customers' report went, or null before anyone asked for it
     */
    public record Night(LocalDate night, String verdict, List<String> why, String report, String dataset,
            String failure, long used, Customers customers) {

        public Night {
            why = List.copyOf(why);
        }

        public boolean met() {
            return Expectation.State.MET.name().equalsIgnoreCase(verdict);
        }

        /** Whether the disk refused a write. */
        boolean diskFull() {
            return failure != null && failure.contains(Disk.Full.SAYS);
        }
    }

    /**
     * The customers' report of one night, judged as the sales report is.
     *
     * @param recipe the version of the report that was in use
     * @param nights how many nights' orders it covers, up to 90, or null if there was none
     * @param held   the most memory its program held, in bytes, or null if that isn't known
     * @param trial  how the one on trial beside it went, or null if none is, or there was no report to compare with
     */
    public record Customers(String recipe, String verdict, List<String> why, String report, String dataset, String failure,
            Integer nights, Long held, Beside trial) {

        public Customers {
            why = List.copyOf(why);
        }

        public boolean met() {
            return Expectation.State.MET.name().equalsIgnoreCase(verdict);
        }

        boolean outOfMemory() {
            return failure != null && failure.contains(Job.OutOfMemory.SAYS);
        }
    }

    /**
     * The report that another version made beside it on the same night.
     *
     * @param same    whether the two reports are the same, or null if it made none
     * @param failure why it made none, or null
     */
    public record Beside(String recipe, Boolean same, String failure, Long held) {}

    /** Whether an outcome's runs have started: one that nobody has asked for yet is private. */
    static boolean started(Entry outcome) {
        return !outcome.aspects().containsKey("visibility")
                || "everyone".equals(outcome.aspects().get("visibility").body().path("stage").asText());
    }

    private boolean customersStarted() {
        return catalogue.get().entries().stream()
                .anyMatch(e -> CUSTOMERS.matches(e.address()) && started(e));
    }

    /** Every night so far, oldest first. */
    public List<Night> all() {
        return nights.all();
    }

    /** The night that runs next. */
    public LocalDate next() {
        List<Night> all = nights.all();
        return all.isEmpty() ? FIRST : all.get(all.size() - 1).night().plusDays(1);
    }

    /** Runs the next night. */
    public synchronized Night run() {
        LocalDate night = next();
        if (night.isAfter(LAST)) {
            throw new IllegalStateException("the story ends with the night of " + LAST);
        }
        Made sales = make(SALES, night);
        Made customers = customersStarted() ? make(CUSTOMERS, night) : null;
        Night done = new Night(night, sales.verdict(), sales.why(), sales.report(), sales.dataset(), sales.failure(),
                store.disk().usage().used(), customers == null ? null : new Customers(customers.recipe(), customers.verdict(), customers.why(),
                        customers.report(), customers.dataset(), customers.failure(), number(customers, "nights", JsonNode::asInt),
                        number(customers, "held", JsonNode::asLong), customers.beside()));
        nights.add(done);
        governor.after(done);
        if (customers != null) {
            programs.after(night, done.customers());
        }
        afterwards.run();
        return done;
    }

    /** One report of one night: made, delivered if there is one, and judged. */
    private record Made(String recipe, String verdict, List<String> why, String report, String dataset, String failure,
            JsonNode result, Beside beside) {}

    /** How the version on trial went beside {@code run}, once it has finished, if there is one. */
    private static Beside beside(Run run) {
        Run.RecipeShadow other;
        try {
            other = run.completed().get(WAIT, TimeUnit.MINUTES).recipeShadow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("stopped while the version on trial was running", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("the version on trial didn't finish", e);
        }
        if (other == null) {
            return null;
        }
        String recipe = other.recipe().address().toString();
        // A report's file is named by its hash, so the same name is the same report.
        return other.ok() ? new Beside(recipe, other.result().path("report").equals(run.result().path("report")), null,
                other.result().path("held").asLong()) : new Beside(recipe, null, other.error(), null);
    }

    private static <T> T number(Made made, String field, Function<JsonNode, T> as) {
        return made.result() == null || !made.result().has(field) ? null : as.apply(made.result().get(field));
    }

    private Made make(Address outcome, LocalDate night) {
        Run run = composer.run(outcome, Envelope.request(new Aspect(NIGHT,
                Envelope.body().put("night", night.toString()))));
        JsonNode result = run.failed() ? null : run.result();
        String report = result == null ? null : result.path("report").asText(null);
        Entries entries = entries(run);
        Delivery delivered = report == null ? null : deliver(night, run, report, entries.location());

        Expectation.Verdict verdict = entries.expectation().judge(night.plusDays(1).atStartOfDay(ZONE).toInstant(), ZONE,
                delivered == null ? null : new Expectation.Arrival(delivered.at(), delivered.quality()),
                night.plusDays(2).atStartOfDay(ZONE).toInstant());
        return new Made(run.recipe().address().toString(), verdict.state().name().toLowerCase(java.util.Locale.ROOT), verdict.reasons(), report,
                delivered == null ? null : delivered.dataset().id().toString(),
                run.failure() == null ? null : "step '" + run.failure().step() + "': " + run.failure().reason(), result, beside(run));
    }

    /** Runs every night up to and including {@code last}. */
    public synchronized List<Night> until(LocalDate last) {
        if (last.isBefore(next())) {
            throw new IllegalArgumentException("the night of " + last + " has been; the next is " + next());
        }
        if (last.isAfter(LAST)) {
            throw new IllegalArgumentException("the story ends with the night of " + LAST);
        }
        List<Night> ran = new ArrayList<>();
        while (!next().isAfter(last)) {
            ran.add(run());
        }
        return ran;
    }

    private Delivery deliver(LocalDate night, Run run, String report, Address location) {
        Instant landed = night.plusDays(1).atTime(STARTS).atZone(ZONE).toInstant().plus(run.took());
        String cycle = night.toString();
        String name = run.recipe().address().name();
        Dataset dataset = new Dataset(Dataset.id(name, cycle, deliveries.count(name, cycle) + 1),
                Address.parse("pkg:schema/" + name + "@1.0"),
                report, Dataset.hash(store.read(report).getBytes(StandardCharsets.UTF_8)));
        Delivery d = new Delivery(location, Delivery.LIVE, cycle, dataset, run.recipe().address(), run.request().id(),
                landed, run.quality());
        deliveries.append(d);
        return d;
    }

    private record Entries(Address location, Expectation expectation) {}

    /** Where the outcome the run made is delivered, and what is expected of it, from its catalogue entry. */
    private Entries entries(Run run) {
        return catalogue.get().entries().stream().filter(e -> e.address().equals(run.recipe().address())).findFirst()
                .map(e -> new Entries(Address.parse(e.aspects().get("delivers").body().path("location").asText()),
                        Expectation.read(e.aspects().get("expectation").body())))
                .orElseThrow(() -> new IllegalStateException(run.recipe().address() + " isn't in the catalogue"));
    }
}

package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Run;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.Expectation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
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

    private static final Address OUTCOME = Address.parse("pkg:outcome/daily-sales-report@1.*");
    private static final Address NIGHT = Address.parse("pkg:schema/night@1.0");
    private static final Address REPORT = Address.parse("pkg:schema/daily-sales-report@1.0");
    private static final String REPORT_NAME = "daily-sales-report";
    private static final ZoneId ZONE = ZoneId.of("Europe/London");
    private static final LocalTime STARTS = LocalTime.of(2, 0);

    private final Composer composer;
    private final Supplier<CatalogueCopy> catalogue;
    private final Store store;
    private final DeliveryLog deliveries;
    private final Lines<Night> nights;
    private final Governor governor;
    private final Runnable afterwards;

    /** @param afterwards what is done once a night has been measured: what was approved in advance */
    Nights(Composer composer, Supplier<CatalogueCopy> catalogue, Store store, DeliveryLog deliveries, Governor governor,
            Runnable afterwards, Path records) {
        this.composer = composer;
        this.catalogue = catalogue;
        this.store = store;
        this.deliveries = deliveries;
        this.governor = governor;
        this.afterwards = afterwards;
        this.nights = new Lines<>(records.resolve("nights.jsonl"), Night.class);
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
     */
    public record Night(LocalDate night, String verdict, List<String> why, String report, String dataset,
            String failure, long used) {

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
        Run run = composer.run(OUTCOME, Envelope.request(new Aspect(NIGHT,
                Envelope.body().put("night", night.toString()))));
        JsonNode result = run.failed() ? null : run.result();
        String report = result == null ? null : result.path("report").asText(null);
        Entries entries = entries(run);
        Delivery delivered = report == null ? null : deliver(night, run, report, entries.location());

        Expectation.Verdict verdict = entries.expectation().judge(night.plusDays(1).atStartOfDay(ZONE).toInstant(), ZONE,
                delivered == null ? null : new Expectation.Arrival(delivered.at(), delivered.quality()),
                night.plusDays(2).atStartOfDay(ZONE).toInstant());
        Night done = new Night(night, verdict.state().name().toLowerCase(java.util.Locale.ROOT), verdict.reasons(),
                report, delivered == null ? null : delivered.dataset().id().toString(),
                run.failure() == null ? null : "step '" + run.failure().step() + "': " + run.failure().reason(),
                store.disk().usage().used());
        nights.add(done);
        governor.after(done);
        afterwards.run();
        return done;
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
        Dataset dataset = new Dataset(Dataset.id(REPORT_NAME, cycle, deliveries.count(REPORT_NAME, cycle) + 1), REPORT,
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

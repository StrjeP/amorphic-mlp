package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.measure.Forecast;
import dev.amorphic.measure.Measurement;
import dev.amorphic.measure.MeasurementLog;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * The governor's eye on memory, as {@link Governor} is on the disk: what the customers' report's program held each
 * night, the line drawn forward, and the night less than the rules keep free will be left.
 *
 * <p>It names that night, and never the one the program will fail. Java can't use the last of its memory, so a program
 * fails somewhat before it is full, and a line can't say by how much.
 */
final class Memory {

    /** Where the program runs. What it may use is this location's {@code memory}. */
    static final Address PROGRAM = Address.parse("pkg:location/customer-spend-program");
    /** Where the same program runs with more memory, once somebody has approved it. */
    static final Address LARGE_PROGRAM = Address.parse("pkg:location/customer-spend-program-large");

    /** The report as it started, reading every order at once; made by reading one at a time; and with more memory. */
    static final Address FIRST = Address.parse("pkg:outcome/customer-spend@1.0");
    static final Address BY_ROW = Address.parse("pkg:outcome/customer-spend@1.1");
    static final Address LARGE = Address.parse("pkg:outcome/customer-spend@1.2");
    static final String HELD = "bytes-held";

    private static final int AHEAD = 60;
    private static final int WEEK = 7;

    private final Supplier<CatalogueCopy> catalogue;
    private final MeasurementLog measurements;
    private final Store store;
    private final Path rules;
    private final JsonLines<Outlook> outlooks;

    Memory(Supplier<CatalogueCopy> catalogue, MeasurementLog measurements, Store store, Path rules, Path records) {
        this.store = store;
        this.catalogue = catalogue;
        this.measurements = measurements;
        this.rules = rules;
        this.outlooks = new JsonLines<>(records.resolve("memory-outlooks.jsonl"), Outlook.class);
    }

    enum State {
        /** Too few nights measured to draw a line. */
        TOO_SOON,
        /** It isn't growing, or not soon enough to act on. */
        FINE,
        /** Too little will be free within the nights the rules act on. */
        TIGHTENING,
        /** Too little is free now. */
        TIGHT,
        /** The program ran out of memory. */
        OUT
    }

    /**
     * How things stood after one night.
     *
     * @param recipe   the version of the report that was in use
     * @param held     the most the program held that night, or the last time it was measured; null if it never was
     * @param limit    what it may use
     * @param keep     how much of that the rules keep free
     * @param most     what it would hold once all 90 nights are as busy as the last week's, or null if it was never measured
     * @param perNight how much more it holds each night by the line, or null with too few nights to tell
     * @param over     how many nights the line rests on
     * @param tightOn  the first night less than {@code keep} will be free, or null if it isn't heading there, or is there
     * @param nights   how many nights away that is, or null
     */
    record Outlook(LocalDate night, String recipe, State state, Long held, long limit, long keep, Long most, Long perNight, int over,
            LocalDate tightOn, Integer nights) {

        boolean speaksUp() {
            return state == State.TIGHTENING || state == State.TIGHT || state == State.OUT;
        }
    }

    /**
     * What the governor says of it now.
     *
     * @param since the night it first spoke up, if it has been saying so ever since
     * @param said  what night it named then, or null
     * @param outSince the night the program first ran out, if it has on every night since; null if it hasn't
     */
    record Says(Outlook now, LocalDate since, LocalDate said, LocalDate outSince, List<Governor.Point> measured, List<Governor.Point> ahead) {}

    Entry entry(Address address) {
        return catalogue.get().entries().stream().filter(e -> e.address().equals(address)).findFirst()
                .orElseThrow(() -> new IllegalStateException("the catalogue has no " + address));
    }

    /** What the catalogue says of the memory at {@code location}: the most a program there may use, and its price. */
    ObjectNode aspect(Address location) {
        Entry e = entry(location);
        if (!e.aspects().containsKey("memory")) {
            throw new IllegalStateException("the catalogue doesn't say how much memory " + location + " may use");
        }
        return (ObjectNode) e.aspects().get("memory").body();
    }

    /** What a program at {@code location} may use, in bytes. */
    long limitAt(Address location) {
        return aspect(location).path("limit").asLong();
    }

    /** Where the program that makes {@code recipe} runs. */
    Address program(Address recipe) {
        return recipe.equals(LARGE) ? LARGE_PROGRAM : PROGRAM;
    }

    /** What the program that makes {@code recipe} may use, in bytes. */
    long limit(Address recipe) {
        return limitAt(program(recipe));
    }

    /** How much of {@code limit} the rules keep free. */
    long keep(long limit) {
        return limit * keepFree() / 100;
    }

    int keepFree() {
        return Rules.read(rules).keepFree();
    }

    /** How far a version of the report has come: private, shadow or everyone. */
    String stage(Address recipe) {
        return entry(recipe).aspects().get("visibility").body().path("stage").asText();
    }

    /** The version of the report in use: the highest that is everyone's, as the composer chooses it. */
    Optional<Address> serving() {
        return Stream.of(LARGE, BY_ROW, FIRST).filter(r -> "everyone".equals(stage(r))).findFirst();
    }

    /**
     * What the program that makes {@code recipe} would hold once all 90 nights are as busy as the last week's: what it
     * held when last measured, for as much more as it would read. A line knows nothing of this, and would go on rising.
     */
    Optional<Long> most(Address recipe) {
        List<Measurement> all = measured(recipe);
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Measurement last = all.get(all.size() - 1);
        long read = orders(last.on(), Steps.COVERS);
        long soon = Math.max(read, orders(last.on(), WEEK) * Steps.COVERS / WEEK);
        return Optional.of(read == 0 ? last.amount() : Math.round((double) last.amount() * soon / read));
    }

    /** The size of the orders for the {@code nights} nights up to {@code last}, wherever they are kept. */
    private long orders(LocalDate last, int nights) {
        Address orders = Address.of("dataset", Steps.ORDERS);
        return Stream.iterate(last, d -> d.minusDays(1)).limit(nights)
                .flatMap(d -> store.item(orders, d.toString()).stream()).mapToLong(Disk.Item::bytes).sum();
    }

    /** Notes what the program that makes {@code recipe} held on {@code night}, if that is known. */
    void measured(Address recipe, LocalDate night, Long held) {
        if (held != null) {
            measurements.append(new Measurement(recipe, HELD, night, held));
        }
    }

    /** Notes what the program held on {@code night}, if it ran to the end, and works out where that is heading. */
    Outlook after(LocalDate night, Nights.Customers run) {
        Address recipe = Address.parse(run.recipe());
        measured(recipe, night, run.held());
        Outlook outlook = look(recipe, night, run.outOfMemory());
        outlooks.add(outlook);
        return outlook;
    }

    /** How things stand now: after the last night, or with the program that has taken over since. */
    Optional<Outlook> now() {
        List<Outlook> all = outlooks.all();
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Outlook last = all.get(all.size() - 1);
        Address serving = serving().orElseThrow();
        return Optional.of(last.recipe().equals(serving.toString()) ? last : look(serving, last.night(), false));
    }

    private Outlook look(Address recipe, LocalDate night, boolean out) {
        Rules r = Rules.read(rules);
        long limit = limit(recipe);
        long keep = keep(limit);
        List<Measurement> all = measured(recipe);
        Long held = all.isEmpty() ? null : all.get(all.size() - 1).amount();
        Optional<Forecast> line = line(recipe, r);
        boolean tight = held != null && held > limit - keep;
        Long most = most(recipe).orElse(null);
        boolean levelsOff = most != null && most <= limit - keep;
        LocalDate on = out || tight || levelsOff ? null : line.flatMap(f -> f.passes(limit - keep)).filter(d -> d.isAfter(night)).orElse(null);
        Integer away = on == null ? null : (int) ChronoUnit.DAYS.between(night, on);
        State state = out ? State.OUT : tight ? State.TIGHT : line.isEmpty() ? State.TOO_SOON
                : away != null && away <= r.actWithin() ? State.TIGHTENING : State.FINE;
        return new Outlook(night, recipe.toString(), state, held, limit, keep, most, line.map(f -> Math.round(f.perDay())).orElse(null),
                line.map(Forecast::over).orElse(0), on, away);
    }

    /** What it said after each night, oldest first. */
    List<Outlook> outlooks() {
        return outlooks.all();
    }

    /** What it says now, or nothing before the customers' report has run. */
    Optional<Says> says() {
        List<Outlook> all = outlooks.all();
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Outlook now = now().orElseThrow();
        Address recipe = Address.parse(now.recipe());
        Outlook first = null;
        for (int i = all.size() - 1; i >= 0 && all.get(i).recipe().equals(now.recipe()) && all.get(i).speaksUp(); i--) {
            first = all.get(i);
        }
        LocalDate outSince = null;
        for (int i = all.size() - 1; i >= 0 && all.get(i).recipe().equals(now.recipe()) && all.get(i).state() == State.OUT; i--) {
            outSince = all.get(i).night();
        }
        List<Governor.Point> ahead = new ArrayList<>();
        if (now.state() == State.FINE || now.state() == State.TIGHTENING) {
            Forecast line = line(recipe, Rules.read(rules)).orElseThrow();
            LocalDate last = now.tightOn() == null || now.nights() > AHEAD ? now.night().plusDays(AHEAD) : now.tightOn();
            for (LocalDate d = now.night().plusDays(1); !d.isAfter(last); d = d.plusDays(1)) {
                ahead.add(new Governor.Point(d, Math.min(line.on(d), now.most())));
            }
        }
        return Optional.of(new Says(now, first == null ? null : first.night(), first == null ? null : first.tightOn(), outSince,
                measured(recipe).stream().map(m -> new Governor.Point(m.on(), m.amount())).toList(), ahead));
    }

    private Optional<Forecast> line(Address recipe, Rules r) {
        return Forecast.of(measured(recipe), r.nights(), r.atLeast());
    }

    private List<Measurement> measured(Address recipe) {
        return measurements.of(recipe, HELD);
    }
}

package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.measure.Forecast;
import dev.amorphic.measure.Measurement;
import dev.amorphic.measure.MeasurementLog;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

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
    static final String HELD = "bytes-held";

    private static final int AHEAD = 60;

    private final Supplier<CatalogueCopy> catalogue;
    private final MeasurementLog measurements;
    private final Path rules;
    private final Lines<Outlook> outlooks;

    Memory(Supplier<CatalogueCopy> catalogue, MeasurementLog measurements, Path rules, Path records) {
        this.catalogue = catalogue;
        this.measurements = measurements;
        this.rules = rules;
        this.outlooks = new Lines<>(records.resolve("memory-outlooks.jsonl"), Outlook.class);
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
     * @param held     the most the program held that night, or the last time it was measured; null if it never was
     * @param limit    what it may use
     * @param keep     how much of that the rules keep free
     * @param perNight how much more it holds each night by the line, or null with too few nights to tell
     * @param over     how many nights the line rests on
     * @param tightOn  the first night less than {@code keep} will be free, or null if it isn't heading there, or is there
     * @param nights   how many nights away that is, or null
     */
    record Outlook(LocalDate night, State state, Long held, long limit, long keep, Long perNight, int over,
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

    /** What the program may use, in bytes, as the catalogue has it. */
    long limit() {
        return catalogue.get().entries().stream().filter(e -> e.address().equals(PROGRAM) && e.aspects().containsKey("memory"))
                .findFirst().map(e -> e.aspects().get("memory").body().path("limit").asLong())
                .orElseThrow(() -> new IllegalStateException("the catalogue doesn't say how much memory " + PROGRAM + " may use"));
    }

    /** Notes what the program held on {@code night}, if it ran to the end, and works out where that is heading. */
    Outlook after(LocalDate night, Nights.Customers run) {
        if (run.held() != null) {
            measurements.append(new Measurement(PROGRAM, HELD, night, run.held()));
        }
        Outlook outlook = look(night, run.outOfMemory());
        outlooks.add(outlook);
        return outlook;
    }

    private Outlook look(LocalDate night, boolean out) {
        Rules r = Rules.read(rules);
        long limit = limit();
        long keep = limit * r.keepFree() / 100;
        List<Measurement> all = measured();
        Long held = all.isEmpty() ? null : all.get(all.size() - 1).amount();
        Optional<Forecast> line = line(r);
        boolean tight = held != null && held > limit - keep;
        LocalDate on = out || tight ? null : line.flatMap(f -> f.passes(limit - keep)).filter(d -> d.isAfter(night)).orElse(null);
        Integer away = on == null ? null : (int) ChronoUnit.DAYS.between(night, on);
        State state = out ? State.OUT : tight ? State.TIGHT : line.isEmpty() ? State.TOO_SOON
                : away != null && away <= r.actWithin() ? State.TIGHTENING : State.FINE;
        return new Outlook(night, state, held, limit, keep, line.map(f -> Math.round(f.perDay())).orElse(null),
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
        Outlook now = all.get(all.size() - 1);
        Outlook first = null;
        for (int i = all.size() - 1; i >= 0 && all.get(i).speaksUp(); i--) {
            first = all.get(i);
        }
        LocalDate outSince = null;
        for (int i = all.size() - 1; i >= 0 && all.get(i).state() == State.OUT; i--) {
            outSince = all.get(i).night();
        }
        List<Governor.Point> ahead = new ArrayList<>();
        if (now.state() == State.FINE || now.state() == State.TIGHTENING) {
            Forecast line = line(Rules.read(rules)).orElseThrow();
            LocalDate last = now.tightOn() == null || now.nights() > AHEAD ? now.night().plusDays(AHEAD) : now.tightOn();
            for (LocalDate d = now.night().plusDays(1); !d.isAfter(last); d = d.plusDays(1)) {
                ahead.add(new Governor.Point(d, line.on(d)));
            }
        }
        return Optional.of(new Says(now, first == null ? null : first.night(), first == null ? null : first.tightOn(), outSince,
                measured().stream().map(m -> new Governor.Point(m.on(), m.amount())).toList(), ahead));
    }

    private Optional<Forecast> line(Rules r) {
        return Forecast.of(measured(), r.nights(), r.atLeast());
    }

    private List<Measurement> measured() {
        return measurements.of(PROGRAM, HELD);
    }
}

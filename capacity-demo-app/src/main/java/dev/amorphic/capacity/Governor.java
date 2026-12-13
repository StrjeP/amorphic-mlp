package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.measure.Forecast;
import dev.amorphic.measure.Measurement;
import dev.amorphic.measure.MeasurementLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Watches the disk. After each night it measures what is used, draws the line forward, and says whether the disk will
 * fill soon enough to matter, what that would hurt, and what the warning rests on. What it said each night is kept, so
 * a forecast can be held against what happened. It proposes nothing yet (slices 3 to 5).
 */
public final class Governor {

    static final Address DISK = Address.parse("pkg:location/disk");
    static final String USED = "bytes-used";

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    private static final int AHEAD = 60;

    private final Disk disk;
    private final MeasurementLog measurements;
    private final Supplier<CatalogueCopy> catalogue;
    private final Path rules;
    private final Lines<Outlook> outlooks;

    Governor(Disk disk, MeasurementLog measurements, Supplier<CatalogueCopy> catalogue, Path rules, Path records) {
        this.disk = disk;
        this.measurements = measurements;
        this.catalogue = catalogue;
        this.rules = rules;
        this.outlooks = new Lines<>(records.resolve("outlooks.jsonl"), Outlook.class);
        rules();
    }

    public enum State {
        /** Too few nights measured to draw a line. */
        TOO_SOON,
        /** It isn't filling, or not soon enough to act on. */
        FINE,
        /** It will be full within the nights the rules act on. */
        FILLING,
        /** A write has been refused: it is full now. */
        FULL
    }

    /** An outcome that is missed when the disk is full: what it is, and by when it is due each morning. */
    public record Hurt(String outcome, String description, String due) {}

    /**
     * How things stood after one night.
     *
     * @param perNight how much the disk takes on each night by the forecast, or null with too few nights to tell
     * @param over     how many nights the forecast rests on
     * @param fullOn   the first night that won't fit, or null if it isn't heading there
     * @param nights   how many nights away that is, or null
     */
    public record Outlook(LocalDate night, State state, long used, long size, Long perNight, int over,
            LocalDate fullOn, Integer nights, List<Hurt> hurts) {

        public Outlook {
            hurts = hurts == null ? List.of() : List.copyOf(hurts);
        }
    }

    /** One night's amount: measured, or ahead of us by the line. */
    public record Point(LocalDate night, long used) {}

    /**
     * What the governor says now.
     *
     * @param since    the night it first spoke up, if it has been saying so ever since; null when nothing is wrong
     * @param said     what night it named then, or null
     * @param measured every night so far
     * @param ahead    the line drawn on, up to the first night that won't fit, or two months if that is further
     */
    public record Says(Outlook now, LocalDate since, LocalDate said, List<Point> measured, List<Point> ahead) {}

    private record Rules(int actWithin, int nights, int atLeast) {}

    /** Measures the disk after {@code night}, and works out where it is heading. */
    Outlook after(Nights.Night night) {
        Disk.Usage usage = disk.usage();
        measurements.append(new Measurement(DISK, USED, night.night(), usage.used()));
        Rules rules = rules();
        Optional<Forecast> forecast = forecast(rules);
        LocalDate fullOn = night.diskFull() ? null : forecast.flatMap(f -> f.passes(usage.size())).orElse(null);
        Integer away = fullOn == null ? null : (int) ChronoUnit.DAYS.between(night.night(), fullOn);
        State state = night.diskFull() ? State.FULL
                : forecast.isEmpty() ? State.TOO_SOON
                : away != null && away <= rules.actWithin() ? State.FILLING : State.FINE;
        Outlook outlook = new Outlook(night.night(), state, usage.used(), usage.size(),
                forecast.map(f -> Math.round(f.perDay())).orElse(null), forecast.map(Forecast::over).orElse(0), fullOn,
                away, state == State.FILLING || state == State.FULL ? hurts() : List.of());
        outlooks.add(outlook);
        return outlook;
    }

    /** What the governor said after each night, oldest first. */
    List<Outlook> outlooks() {
        return outlooks.all();
    }

    /** What it says now, or nothing before the first night. */
    Optional<Says> says() {
        List<Outlook> all = outlooks.all();
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Outlook now = all.get(all.size() - 1);
        Outlook first = null;
        for (int i = all.size() - 1; i >= 0 && speaksUp(all.get(i)); i--) {
            first = all.get(i);
        }
        List<Point> ahead = new ArrayList<>();
        if (now.state() != State.FULL) {
            forecast(rules()).ifPresent(f -> {
                LocalDate last = now.fullOn() == null || now.nights() > AHEAD ? now.night().plusDays(AHEAD) : now.fullOn();
                for (LocalDate d = now.night().plusDays(1); !d.isAfter(last); d = d.plusDays(1)) {
                    ahead.add(new Point(d, f.on(d)));
                }
            });
        }
        return Optional.of(new Says(now, first == null ? null : first.night(), first == null ? null : first.fullOn(),
                measurements.of(DISK, USED).stream().map(m -> new Point(m.on(), m.amount())).toList(), ahead));
    }

    private static boolean speaksUp(Outlook o) {
        return o.state() == State.FILLING || o.state() == State.FULL;
    }

    private Optional<Forecast> forecast(Rules rules) {
        return Forecast.of(measurements.of(DISK, USED), rules.nights(), rules.atLeast());
    }

    /** The outcomes that are delivered, all of which are made on the one disk. */
    private List<Hurt> hurts() {
        return catalogue.get().entries().stream()
                .filter(e -> e.aspects().containsKey("delivers") && e.aspects().containsKey("expectation"))
                .map(e -> new Hurt(e.address().toString(), e.aspects().get("about").body().path("description").asText(),
                        Expectation.read(e.aspects().get("expectation").body()).deadline().giveUp().toString()))
                .toList();
    }

    private Rules rules() {
        try {
            JsonNode n = YAML.readTree(rules.toFile());
            return new Rules(number(n, "act-within"), number(n.path("forecast"), "nights"),
                    number(n.path("forecast"), "at-least"));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the governor's rules in " + rules, e);
        }
    }

    private static int number(JsonNode n, String field) {
        if (!n.path(field).isInt() || n.path(field).asInt() < 1) {
            throw new IllegalArgumentException("the governor's rules need '" + field + "', a number of nights");
        }
        return n.path(field).asInt();
    }
}

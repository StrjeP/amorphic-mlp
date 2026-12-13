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
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Watches the disk. After each night it measures what is used, draws the line forward, and says whether the disk will
 * fill soon enough to matter, what that would hurt, and what the warning rests on. What it said each night is kept, so
 * a forecast can be held against what happened. What it proposes is {@link Proposals}.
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
    private final Lines<Room> room;

    Governor(Disk disk, MeasurementLog measurements, Supplier<CatalogueCopy> catalogue, Path rules, Path records) {
        this.disk = disk;
        this.measurements = measurements;
        this.catalogue = catalogue;
        this.rules = rules;
        this.outlooks = new Lines<>(records.resolve("outlooks.jsonl"), Outlook.class);
        this.room = new Lines<>(records.resolve("room-made.jsonl"), Room.class);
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

    /** Room somebody made after {@code night}: {@code bytes} fewer on the disk than it measured then. */
    record Room(LocalDate night, long bytes) {}

    private record Rules(int actWithin, int keepFree, int nights, int atLeast) {}

    /** Measures the disk after {@code night}, and works out where it is heading. */
    Outlook after(Nights.Night night) {
        disk.recount();
        measurements.append(new Measurement(DISK, USED, night.night(), disk.usage().used()));
        Outlook outlook = look(night.night(), night.diskFull());
        outlooks.add(outlook);
        return outlook;
    }

    /** Notes the room made since the last night, or taken if it is below nothing, so the next forecast starts from what is there now. */
    void roomMade(long bytes) {
        room.add(new Room(last().orElseThrow().night(), bytes));
    }

    /** Where the disk is heading as it stands now, {@code full} if the last night's write was refused. */
    private Outlook look(LocalDate night, boolean full) {
        Disk.Usage usage = disk.usage();
        Rules rules = rules();
        Optional<Forecast> forecast = forecast(rules);
        LocalDate fullOn = full ? null : forecast.flatMap(f -> f.passes(usage.size())).orElse(null);
        Integer away = fullOn == null ? null : (int) ChronoUnit.DAYS.between(night, fullOn);
        State state = full ? State.FULL
                : forecast.isEmpty() ? State.TOO_SOON
                : away != null && away <= rules.actWithin() ? State.FILLING : State.FINE;
        return new Outlook(night, state, usage.used(), usage.size(),
                forecast.map(f -> Math.round(f.perDay())).orElse(null), forecast.map(Forecast::over).orElse(0), fullOn,
                away, state == State.FILLING || state == State.FULL ? hurts() : List.of());
    }

    private Optional<Outlook> last() {
        List<Outlook> all = outlooks.all();
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(all.size() - 1));
    }

    /** How things stand now: after the last night, and after any room made or storage bought since. */
    Optional<Outlook> now() {
        return last().map(l -> room.all().stream().noneMatch(r -> r.night().equals(l.night()))
                && l.size() == disk.usage().size() ? l : look(l.night(), false));
    }

    /** The line it draws from how things stand now, or nothing with too few nights to tell. */
    Optional<Forecast> line() {
        return forecast(rules());
    }

    /** How many nights ahead it speaks up. */
    int actWithin() {
        return rules().actWithin();
    }

    /** How much of the disk it keeps free, as a percentage. */
    int keepFree() {
        return rules().keepFree();
    }

    /** The first night that wouldn't fit if {@code bytes} of room were made now, if it would still be heading there. */
    Optional<LocalDate> fullOnIf(long bytes) {
        return forecast(rules()).flatMap(f -> f.passes(disk.usage().size() + bytes));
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
        Outlook now = now().orElseThrow();
        Outlook first = null;
        for (int i = all.size() - 1; speaksUp(now) && i >= 0 && speaksUp(all.get(i)); i--) {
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

    static boolean speaksUp(Outlook o) {
        return o.state() == State.FILLING || o.state() == State.FULL;
    }

    /**
     * The measurements, with the room made since each taken off it: what is left is what the nights themselves added,
     * so a deletion doesn't look like a disk that is emptying.
     */
    private List<Measurement> asItIsNow() {
        List<Room> made = room.all();
        return measurements.of(DISK, USED).stream().map(m -> new Measurement(m.of(), m.measure(), m.on(), m.amount()
                - made.stream().filter(r -> !r.night().isBefore(m.on())).mapToLong(Room::bytes).sum())).toList();
    }

    /**
     * The line through the latest nights in a row on which the disk took what it was given. Nights it refused say
     * nothing of how fast it fills, so they are left out, and the line goes on from how things stand now.
     */
    private Optional<Forecast> forecast(Rules rules) {
        List<Measurement> all = asItIsNow();
        if (all.isEmpty()) {
            return Optional.empty();
        }
        Set<LocalDate> full = outlooks.all().stream().filter(o -> o.state() == State.FULL).map(Outlook::night)
                .collect(Collectors.toSet());
        Optional<Forecast> latest = Optional.empty();
        List<Measurement> run = new ArrayList<>();
        for (Measurement m : all) {
            if (full.contains(m.on())) {
                run.clear();
            } else {
                run.add(m);
                Optional<Forecast> here = Forecast.of(run, rules.nights(), rules.atLeast());
                latest = here.isPresent() ? here : latest;
            }
        }
        return latest.map(f -> f.startingAt(all.get(all.size() - 1)));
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
            return new Rules(number(n, "act-within"), number(n, "keep-free"), number(n.path("forecast"), "nights"),
                    number(n.path("forecast"), "at-least"));
        } catch (IOException e) {
            throw new UncheckedIOException("can't read the governor's rules in " + rules, e);
        }
    }

    private static int number(JsonNode n, String field) {
        if (!n.path(field).isInt() || n.path(field).asInt() < 1) {
            throw new IllegalArgumentException("the governor's rules need '" + field + "', a whole number");
        }
        return n.path(field).asInt();
    }
}

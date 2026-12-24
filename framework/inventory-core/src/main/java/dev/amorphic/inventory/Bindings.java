package dev.amorphic.inventory;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.records.JsonLines;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Follows each version everywhere it is reached, through deployments and losses (spec 07, section 5).
 *
 * <p>What is kept is what happened, one line at a time and never changed: a deployment started, a version answered as
 * itself, nothing answered, or a version is being stopped on purpose. Where each {@link Binding} stands is read from
 * those lines at any moment asked about, and never stored, so the two can't disagree. Time running out needs no line.
 *
 * <p>Only what is seen confirms a binding. How it came to be seen (a look, a reply to a call, later an event) is kept
 * on the line and changes nothing, so one way can take over from another. Seeing the same thing again adds no line.
 *
 * <p>How long to wait is an {@link Expectation}, fixed on the line that opens it: a later change to the terms is for the
 * next deployment.
 *
 * <p>A version that is deployed again where it failed or was lost, with nothing else deployed there since, is being tried
 * again. The tries are counted until it answers as itself, and once its expectation's limit is reached a person has it.
 */
public final class Bindings {

    public static final String SCHEMA = "pkg:schema/binding-event@1.0";

    /** What can happen. */
    public static final String STARTED = "started";
    public static final String ANSWERED = "answered";
    public static final String SILENT = "silent";
    public static final String STOPPING = "stopping";

    /** What answering as itself shows: all that an expectation of a binding can ask. */
    private static final Set<String> SHOWN = Set.of("healthy", "right-version");

    /** How long a version may take, and what to do then: to start, and to come back once lost. */
    public record Terms(Expectation starting, Expectation comingBack) {

        public Terms {
            check("starting", starting);
            check("coming back", comingBack);
        }

        private static void check(String part, Expectation e) {
            Objects.requireNonNull(e, "there is no expectation for " + part);
            if (e.deadline() == null || !(e.deadline().chase() instanceof Expectation.After)
                    || !(e.deadline().giveUp() instanceof Expectation.After)) {
                throw new IllegalArgumentException("the time allowed for " + part
                        + " is a length of time, such as PT3M, not a time of day");
            }
            for (String condition : e.quality()) {
                if (!SHOWN.contains(condition)) {
                    throw new IllegalArgumentException("nothing shows whether a binding is '" + condition
                            + "'; what can be asked for " + part + " is healthy and right-version");
                }
            }
        }
    }

    /**
     * One thing that happened.
     *
     * @param where    where it happened: a web address, or the host a part runs inside
     * @param happened {@link #STARTED}, {@link #ANSWERED}, {@link #SILENT} or {@link #STOPPING}
     * @param version  the version it is about; on {@link #SILENT}, the one that was lost, or null if none was
     * @param instance who answered
     * @param how      how it came to be seen: {@code look}, {@code reply}
     * @param by       who started it, or is stopping it
     * @param why      in words: why nothing counts as answering, or why it is being stopped
     * @param terms    the expectation this opens: of starting, or of coming back
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Event(String schema, Instant at, String where, String happened, String version, String instance,
            String how, String by, String why, JsonNode terms) {}

    private final Path file;
    private JsonLines<Event> log;
    /** How long the file was when it was last read; -1 once something has been written, so that it is read again. */
    private long length;
    private final BiFunction<String, Address, Terms> terms;

    /**
     * @param terms the terms for a version where it is reached, read when a deployment starts and when one is lost; from the
     *              catalogue, {@link Templates}
     */
    public Bindings(Path file, BiFunction<String, Address, Terms> terms) {
        this.file = file;
        this.terms = terms;
        this.length = length();
        this.log = new JsonLines<>(file, Event.class);
    }

    /**
     * The record as it is now. The inventory may move from the app to a service and back, and each goes on from what the
     * other wrote. Only the one in use writes, so what is here and what is in the file differ only after a move.
     */
    private JsonLines<Event> log() {
        long now = length();
        if (now != length) {
            log = new JsonLines<>(file, Event.class);
            length = now;
        }
        return log;
    }

    /** The record to answer from: as it is now, or as last read if it can't be read. Nothing is written until it can. */
    private JsonLines<Event> readable() {
        try {
            return log();
        } catch (UncheckedIOException | IllegalStateException e) {
            return log;
        }
    }

    private void write(Event e) {
        JsonLines.append(file, e);
        length = -1;
    }

    private long length() {
        try {
            return Files.exists(file) ? Files.size(file) : 0;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    /** {@code version} is being deployed at {@code where}. It is expected until it answers as itself. */
    public synchronized void started(String where, Address version, String by, Instant at) {
        pinned(version);
        write(new Event(SCHEMA, at, where, STARTED, version.toString(), null, null, by, null,
                terms.apply(where, version).starting().json()));
    }

    /**
     * {@code version} is about to be stopped at {@code where}, on purpose, so its silence will be no loss. From now on
     * nobody is sent there, though it may answer for a while yet.
     */
    public synchronized void stopping(String where, Address version, String why, String by, Instant at) {
        pinned(version);
        write(new Event(SCHEMA, at, where, STOPPING, version.toString(), null, null, by, why, null));
    }

    /**
     * Something well answered at {@code where}, and said it is {@code version}.
     *
     * @return whether that was news, and so was recorded
     */
    public synchronized boolean answered(String where, Address version, String instance, String how, Instant at) {
        pinned(version);
        Event seen = new Event(SCHEMA, at, where, ANSWERED, version.toString(), instance, how, null, null, null);
        return news(seen) && add(seen);
    }

    /**
     * Nothing that counts answered at {@code where}: there was no answer, it wasn't well, or it couldn't say what it is.
     *
     * @return whether that was news, and so was recorded. Where nothing was ever known, it isn't
     */
    public synchronized boolean silent(String where, String why, String how, Instant at) {
        Reached there = reached(log(), at).get(where);
        if (there == null) {
            return false;
        }
        Address lost = there.confirmed();
        Event seen = new Event(SCHEMA, at, where, SILENT, lost == null ? null : lost.toString(), null, how, null, why,
                lost == null ? null : terms.apply(where, lost).comingBack().json());
        return news(seen) && add(seen);
    }

    /** Every binding there has been, as it stood at {@code now}. */
    public synchronized List<Binding> all(Instant now) {
        List<Binding> out = new ArrayList<>();
        reached(readable(), now).values().forEach(p -> p.versions.values().forEach(v -> out.add(p.standing(v, now))));
        return out;
    }

    /** {@code version} at {@code where}, as it stood at {@code now}; empty if it was never known there. */
    public Optional<Binding> binding(Address version, String where, Instant now) {
        return all(now).stream().filter(b -> b.version().equals(version) && b.where().equals(where)).findFirst();
    }

    private boolean add(Event e) {
        write(e);
        return true;
    }

    /** Whether it says more than the last thing that happened there, and isn't older than that. */
    private boolean news(Event seen) {
        List<Event> there = log().all().stream().filter(e -> e.where().equals(seen.where())).toList();
        if (there.isEmpty()) {
            return true;
        }
        Event last = there.getLast();
        return !seen.at().isBefore(last.at()) && !(last.happened().equals(seen.happened())
                && (seen.happened().equals(SILENT) || Objects.equals(last.version(), seen.version())
                        && Objects.equals(last.instance(), seen.instance())));
    }

    private Map<String, Reached> reached(JsonLines<Event> log, Instant now) {
        Map<String, Reached> reached = new LinkedHashMap<>();
        for (Event e : log.all()) {
            if (!e.at().isAfter(now)) {
                reached.computeIfAbsent(e.where(), Reached::new).happened(e);
            }
        }
        return reached;
    }

    private static void pinned(Address version) {
        if (!version.isPinned()) {
            throw new IllegalArgumentException("a binding is of exactly one version, and " + version + " isn't");
        }
    }

    /** One version where it is reached, by the last line that moved it. FAILED is never held: it is time running out. */
    private static final class Held {
        final Address version;
        Binding.State state;
        Instant since;
        String instance;
        String why;
        /** What is expected while it is expected or lost, and since when its time has run. */
        Expectation expects;
        Instant from;
        /** Told that it is being stopped, and it hasn't gone yet. */
        boolean leaving;
        /** How many times it has been tried again since it last answered. */
        int tried;

        Held(Address version) {
            this.version = version;
        }

        void move(Binding.State to, Instant at, String because) {
            state = to;
            since = at;
            why = because;
            expects = null;
            from = null;
            leaving = false;
        }

        void expect(Expectation e, Instant at) {
            expects = e;
            from = at;
        }
    }

    /** One web address, or one host that parts run inside, and every version there has been there. */
    private static final class Reached {
        final String where;
        final Map<Address, Held> versions = new LinkedHashMap<>();

        Reached(String where) {
            this.where = where;
        }

        Address confirmed() {
            return versions.values().stream().filter(v -> v.state == Binding.State.CONFIRMED).map(v -> v.version)
                    .findFirst().orElse(null);
        }

        void happened(Event e) {
            Held about = e.version() == null ? null
                    : versions.computeIfAbsent(Address.parse(e.version()), Held::new);
            switch (e.happened()) {
                case STARTED -> {
                    List<Held> given = others(about, Binding.State.EXPECTED);
                    boolean again = given.isEmpty()
                            && (about.state == Binding.State.EXPECTED || about.state == Binding.State.LOST);
                    about.tried = again ? about.tried + 1 : 0;
                    given.forEach(v -> v.move(Binding.State.ENDED, e.at(),
                            about.version + " was deployed there before it answered"));
                    about.move(Binding.State.EXPECTED, e.at(), "it is being deployed" + again(about.tried));
                    about.expect(Expectation.read(e.terms()), e.at());
                }
                case ANSWERED -> {
                    if (about.leaving) {
                        return;
                    }
                    // One that is still expected goes on being expected: what was there before may answer meanwhile.
                    others(about, Binding.State.CONFIRMED, Binding.State.LOST).forEach(v -> v.move(
                            Binding.State.ENDED, e.at(), about.version + " answers there now"));
                    if (about.state != Binding.State.CONFIRMED) {
                        about.move(Binding.State.CONFIRMED, e.at(), "it answers as itself" + again(about.tried));
                        about.tried = 0;
                    }
                    about.instance = e.instance();
                }
                case SILENT -> {
                    versions.values().forEach(v -> v.leaving = false);
                    if (about != null) {
                        about.move(Binding.State.LOST, e.at(), e.why());
                        about.expect(Expectation.read(e.terms()), e.at());
                    }
                }
                case STOPPING -> {
                    if (about.state == Binding.State.EXPECTED) {
                        // Nothing is taking the lost one's place any more, so it is missed from now on.
                        others(about, Binding.State.LOST).forEach(v -> v.from = e.at());
                    }
                    about.move(Binding.State.ENDED, e.at(), "stopped on purpose" + (e.why() == null ? "" : ": " + e.why()));
                    about.leaving = true;
                }
                default -> throw new IllegalStateException("a binding's record says '" + e.happened() + "' at "
                        + e.at() + ", which isn't something that can happen to one");
            }
        }

        private List<Held> others(Held about, Binding.State... in) {
            Set<Binding.State> states = Set.of(in);
            return versions.values().stream().filter(v -> v != about && states.contains(v.state)).toList();
        }

        Binding standing(Held v, Instant now) {
            if (v.expects == null) {
                return new Binding(v.version, where, v.state, v.since, v.instance, v.why, List.of());
            }
            boolean lost = v.state == Binding.State.LOST;
            Instant from = v.from;
            if (lost) {
                // While another is being deployed there, this one is being replaced: its time runs only if that fails.
                for (Held other : others(v, Binding.State.EXPECTED)) {
                    Instant over = other.expects.deadline().giveUp(other.from, ZoneOffset.UTC);
                    from = over.isAfter(from) ? over : from;
                }
            }
            if (now.isBefore(from)) {
                return new Binding(v.version, where, v.state, v.since, v.instance, v.why, List.of());
            }
            Expectation.Verdict verdict = v.expects.judge(from, ZoneOffset.UTC, null, now);
            if (!verdict.breached()) {
                return new Binding(v.version, where, v.state, v.since, v.instance, v.why, verdict.actions());
            }
            Instant giveUp = v.expects.deadline().giveUp(from, ZoneOffset.UTC);
            String within = words(Duration.between(from, giveUp));
            return new Binding(v.version, where, Binding.State.FAILED, giveUp, v.instance,
                    lost ? "it didn't come back within " + within + ": " + v.why
                            : "it didn't answer as itself within " + within + " of being deployed" + again(v.tried),
                    v.expects.unhappy(v.tried));
        }
    }

    /** How often it was tried again, in words to put after what is said of it. */
    private static String again(int tried) {
        return tried == 0 ? "" : ", tried again " + (tried == 1 ? "once" : tried + " times");
    }

    /** A length of time in words: "3 minutes", "1 minute 30 seconds". */
    private static String words(Duration d) {
        List<String> parts = new ArrayList<>();
        part(parts, d.toDays(), "day");
        part(parts, d.toHoursPart(), "hour");
        part(parts, d.toMinutesPart(), "minute");
        part(parts, d.toSecondsPart(), "second");
        return parts.isEmpty() ? "no time" : String.join(" ", parts);
    }

    private static void part(List<String> parts, long n, String unit) {
        if (n > 0) {
            parts.add(n + " " + unit + (n == 1 ? "" : "s"));
        }
    }
}

package dev.amorphic.inventory;

import dev.amorphic.catalogue.Places;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Follows what the platforms say, and keeps a record of it, so that something that has gone is still known.
 *
 * <p>A reader looks every so often, and mostly finds the same as before. A line is added only when something other than
 * what is being used has changed, so the record says what changed and when. The latest report is held as well, since it
 * says how lately anybody looked.
 */
public final class Platforms {

    private final Sources.Platforms source;
    private final SharedLines<PlatformReport> record;
    private final Duration fresh;

    /**
     * @param source the latest reports, read at each look
     * @param record the file they are kept in, which another inventory may take over
     * @param fresh  how old a report may be and still be taken for the present
     */
    public Platforms(Sources.Platforms source, Path record, Duration fresh) {
        this.source = source;
        this.record = new SharedLines<>(record, PlatformReport.class);
        this.fresh = fresh;
    }

    /** Reads the latest reports, and records what is news. One that can't be used isn't recorded. */
    synchronized Read read(Places places, Instant asked) {
        List<String> problems = new ArrayList<>();
        List<PlatformReport> latest = new ArrayList<>();
        Sources.Reports now;
        try {
            now = source.current();
        } catch (RuntimeException e) {
            now = new Sources.Reports(List.of(), List.of("cannot read what the platforms say: " + e.getMessage()));
        }
        problems.addAll(now.problems());
        for (PlatformReport r : now.reports()) {
            Optional<String> why = Whereabouts.unusable(r, places);
            if (why.isPresent()) {
                problems.add("what " + r.about() + " says can't be used: " + why.get());
                continue;
            }
            // If it were kept, every later report would look older than it.
            if (r.at().isAfter(asked.plus(fresh))) {
                problems.add("what " + r.about() + " says can't be used: it was asked at " + r.at()
                        + ", which hasn't come yet. Is that computer's clock right?");
                continue;
            }
            latest.add(r);
            try {
                PlatformReport last = record.all().stream().filter(r::continues).reduce((a, b) -> b).orElse(null);
                PlatformReport kept = r.lasting();
                if (last == null || r.at().isAfter(last.at()) && !kept.asOf(last.at()).equals(last)) {
                    record.write(kept);
                }
            } catch (IllegalStateException | UncheckedIOException e) {
                problems.add("what " + r.about() + " says can't be recorded: " + e.getMessage());
            }
        }
        return new Read(latest, problems);
    }

    /** One reading: the latest reports, and what went wrong. */
    record Read(List<PlatformReport> latest, List<String> problems) {}

    /** What those reports and the record come to. */
    synchronized Whereabouts join(Read read, Whereabouts.Known known, Instant now) {
        Map<List<String>, List<PlatformReport>> byPlace = new LinkedHashMap<>();
        record.readable().forEach(r -> byPlace.computeIfAbsent(place(r), p -> new ArrayList<>()).add(r));
        for (PlatformReport r : read.latest()) {
            List<PlatformReport> before = byPlace.computeIfAbsent(place(r), p -> new ArrayList<>());
            if (before.isEmpty() || !r.at().isBefore(before.getLast().at())) {
                before.add(r);
            }
        }
        Whereabouts w = Whereabouts.join(List.copyOf(byPlace.values()), known, now, fresh);
        List<String> problems = new ArrayList<>(read.problems());
        problems.addAll(w.problems());
        return new Whereabouts(w.looks(), w.things(), w.places(), problems);
    }

    private static List<String> place(PlatformReport r) {
        return List.of(r.platform(), r.covers(), r.identity());
    }
}

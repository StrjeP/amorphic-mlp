package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Aspects;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Action;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.pipeline.data.DatasetStore;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Where the daily sales report lands, and how each night stands against its expectation (slice 6). The outcome's
 * entry names its location ({@code delivers}); the published recipe delivers there in {@value Delivery#LIVE}, a
 * recipe widened to shadow in {@value Delivery#SHADOW}. Each delivered report is an inventory item: an id given here,
 * the hash of its bytes. The delivery log records every one; the names show the latest.
 *
 * <p>Nights are simulated: night {@code N}'s cycle starts at midnight after it, and its run is taken to start at
 * {@link #BATCH_STARTS} that morning, so a week of nights can be run in a minute and judged against an 06:00
 * deadline. Times are UTC.
 */
public final class Deliveries {

    static final String REPORT = "daily-sales-report";
    static final Address REALISES = Address.parse("pkg:schema/daily-sales-report@1.0");
    static final LocalTime BATCH_STARTS = LocalTime.of(2, 0);
    static final ZoneId ZONE = ZoneOffset.UTC;

    private final DeliveryLog log;
    private final DatasetStore store;
    private final Supplier<CatalogueCopy> published;
    private final Supplier<CatalogueCopy> workshop;

    public Deliveries(DeliveryLog log, DatasetStore store, Supplier<CatalogueCopy> published,
            Supplier<CatalogueCopy> workshop) {
        this.log = log;
        this.store = store;
        this.published = published;
        this.workshop = workshop;
    }

    /** When night {@code night}'s cycle starts: midnight after it. */
    static Instant cycleStart(String night) {
        return LocalDate.parse(night).plusDays(1).atStartOfDay(ZONE).toInstant();
    }

    /** When night {@code night}'s run starts, at {@code starts} the morning after (by default {@link #BATCH_STARTS}). */
    static Instant runStarts(String night, LocalTime starts) {
        return LocalDate.parse(night).plusDays(1).atTime(starts == null ? BATCH_STARTS : starts).atZone(ZONE).toInstant();
    }

    /** The location the outcome's entries name, or null if none does. */
    public Address location() {
        return entries().filter(e -> isReport(e.address()) && e.aspects().containsKey("delivers"))
                .max(Comparator.comparing(e -> e.address().version().orElseThrow()))
                .map(e -> Address.parse(e.aspects().get("delivers").body().path("location").asText()))
                .orElse(null);
    }

    /**
     * Records the report a run made at {@code report} as delivered to {@code environment} for {@code night}: an
     * inventory item with the next id for the night, and the hash of its bytes. Null if the outcome names no location.
     */
    public synchronized Delivery deliver(String night, String environment, Address recipe, String run, String report,
            Instant at, Quality quality) {
        Address location = location();
        if (location == null) {
            return null;
        }
        Dataset dataset = new Dataset(Dataset.id(REPORT, night, log.count(REPORT, night) + 1), REALISES, report,
                Dataset.hash(store.bytes(report)));
        Delivery d = new Delivery(location, environment, night, dataset, recipe, run, at, quality);
        log.append(d);
        return d;
    }

    /** One side of a night: what landed (or null), and how the night stands against that side's expectation. */
    public record Side(String recipe, String dataset, String hash, String stored, Instant at, String state,
            List<String> actions, List<String> reasons) {}

    /** How the shadow's report compares with live's: the same report (equal hashes), the rows that differ, and facts. */
    public record Match(boolean sameReport, int rowsOnlyLive, int rowsOnlyShadow, boolean factsMatch) {}

    public record Night(String night, Side live, Side shadow, Match match) {}

    /** The recipe on trial: how many nights in a row it met its expectation, and how many it needs. */
    public record Trial(String recipe, int metInARow, int needed, boolean ready, List<String> happy) {}

    /** What a location's name shows in an environment. */
    public record Shows(String environment, String night, String dataset, String hash, String stored) {}

    public record View(String location, Instant at, List<Night> nights, Trial trial, List<Shows> shows,
            String expectation) {}

    /** Every night delivered so far, each judged at {@code at} (null: now, or the latest delivery if that is later). */
    public View view(Instant at) {
        Address location = location();
        List<Delivery> all = log.deliveries();
        Instant now = at != null ? at
                : Stream.concat(Stream.of(Instant.now()), all.stream().map(Delivery::at)).max(Comparator.naturalOrder())
                        .orElseThrow();
        Set<String> nights = new TreeSet<>();
        all.forEach(d -> nights.add(d.cycle()));
        Address trialRecipe = trialRecipe();
        Expectation live = expectation(servingRecipe());
        Expectation trial = trialRecipe == null ? null : expectation(trialRecipe);
        List<Night> out = new ArrayList<>();
        for (String night : nights) {
            Optional<Delivery> l = location == null ? Optional.empty() : log.of(location, Delivery.LIVE, night);
            Optional<Delivery> s = location == null ? Optional.empty() : log.of(location, Delivery.SHADOW, night);
            Side liveSide = side(live, night, l.orElse(null), now, null);
            Match match = l.isPresent() && s.isPresent() && !s.get().at().isAfter(now) ? match(trial, l.get(), s.get())
                    : null;
            Side shadowSide = trial == null && s.isEmpty() ? null
                    : side(trial != null ? trial : live, night, s.orElse(null), now, match);
            out.add(new Night(night, liveSide, shadowSide, match));
        }
        List<Shows> shows = new ArrayList<>();
        if (location != null) {
            for (String env : List.of(Delivery.LIVE, Delivery.SHADOW)) {
                log.shows(location, env).filter(d -> !d.at().isAfter(now)).ifPresent(d -> shows.add(new Shows(env,
                        d.cycle(), d.dataset().id().toString(), d.dataset().hash(), d.dataset().stored())));
            }
        }
        return new View(location == null ? null : location.toString(), now, out, trial(trialRecipe, trial, out), shows,
                live == null ? null : live.json().toString());
    }

    private Side side(Expectation expectation, String night, Delivery d, Instant now, Match match) {
        Delivery arrived = d == null || d.at().isAfter(now) ? null : d;
        if (expectation == null) {
            return arrived == null ? null : new Side(arrived.recipe().toString(), arrived.dataset().id().toString(),
                    arrived.dataset().hash(), arrived.dataset().stored(), arrived.at(), "delivered", List.of(), List.of());
        }
        Expectation.Verdict v = expectation.judge(cycleStart(night), ZONE,
                arrived == null ? null : new Expectation.Arrival(arrived.at(), arrived.quality()), now);
        Expectation.State state = v.state();
        List<Action> actions = v.actions();
        List<String> reasons = new ArrayList<>(v.reasons());
        if (match != null && v.met()) {
            if (!match.sameReport()) {
                reasons.add("its report differs from live's: " + match.rowsOnlyShadow() + " row(s) only in the shadow, "
                        + match.rowsOnlyLive() + " only in live");
            }
            if (!match.factsMatch()) {
                reasons.add("its quality facts don't match live's");
            }
            if (!match.sameReport() || !match.factsMatch()) {
                state = Expectation.State.BREACHED;
                actions = expectation.unhappy();
                reasons.remove(0);
            }
        }
        return new Side(arrived == null ? null : arrived.recipe().toString(),
                arrived == null ? null : arrived.dataset().id().toString(),
                arrived == null ? null : arrived.dataset().hash(), arrived == null ? null : arrived.dataset().stored(),
                arrived == null ? null : arrived.at(), state.name().toLowerCase(java.util.Locale.ROOT),
                actions.stream().map(Action::word).toList(), reasons);
    }

    /** Same hash, same report; only a mismatch is compared row by row. */
    private Match match(Expectation expectation, Delivery live, Delivery shadow) {
        boolean facts = expectation == null || expectation.factsMatch(live.quality(), shadow.quality());
        if (live.dataset().sameContent(shadow.dataset())) {
            return new Match(true, 0, 0, facts);
        }
        Set<List<String>> l = new HashSet<>(store.read(live.dataset().stored()).table().rows());
        Set<List<String>> s = new HashSet<>(store.read(shadow.dataset().stored()).table().rows());
        int onlyLive = (int) l.stream().filter(r -> !s.contains(r)).count();
        int onlyShadow = (int) s.stream().filter(r -> !l.contains(r)).count();
        return new Match(false, onlyLive, onlyShadow, facts);
    }

    private static Trial trial(Address recipe, Expectation expectation, List<Night> nights) {
        if (recipe == null || expectation == null) {
            return null;
        }
        int inARow = 0;
        for (int i = nights.size() - 1; i >= 0; i--) {
            Side s = nights.get(i).shadow();
            if (s == null || "waiting".equals(s.state()) || "chasing".equals(s.state())) {
                if (inARow == 0) {
                    continue;
                }
                break;
            }
            if (!"met".equals(s.state())) {
                break;
            }
            inARow++;
        }
        int needed = expectation.match() == null ? 1 : expectation.match().runs();
        return new Trial(recipe.toString(), inARow, needed, inARow >= needed,
                expectation.happy().stream().map(Action::word).toList());
    }

    /** The recipe that serves the outcome: the highest version published to everyone. */
    Address servingRecipe() {
        return published.get().catalogue().outcomes().stream().filter(r -> isReport(r.address()))
                .filter(r -> r.visibility().stage() == dev.amorphic.addressing.Visibility.Stage.EVERYONE)
                .map(r -> r.address()).max(Comparator.comparing(a -> a.version().orElseThrow())).orElse(null);
    }

    /** The recipe on trial: the highest version of the outcome at stage shadow, in either catalogue. */
    Address trialRecipe() {
        return entries().filter(e -> isReport(e.address()))
                .filter(e -> e.aspects().containsKey(Aspects.VISIBILITY)
                        && "shadow".equals(e.aspects().get(Aspects.VISIBILITY).body().path("stage").asText()))
                .map(Entry::address).max(Comparator.comparing(a -> a.version().orElseThrow())).orElse(null);
    }

    /**
     * The expectation {@code recipe} is judged by: its own entry's, or else the one the outcome's published versions
     * carry (the expectation travels with the outcome). Null if none says.
     */
    Expectation expectation(Address recipe) {
        if (recipe == null) {
            return null;
        }
        Optional<JsonNode> own = entries().filter(e -> e.address().equals(recipe))
                .filter(e -> e.aspects().containsKey("expectation")).map(e -> e.aspects().get("expectation").body())
                .reduce((a, b) -> b);
        if (own.isPresent()) {
            return Expectation.read(own.get());
        }
        return published.get().entries().stream().filter(e -> isReport(e.address()))
                .filter(e -> e.aspects().containsKey("expectation"))
                .max(Comparator.comparing(e -> e.address().version().orElseThrow()))
                .map(e -> Expectation.read(e.aspects().get("expectation").body())).orElse(null);
    }

    private Stream<Entry> entries() {
        CatalogueCopy w = workshop.get();
        return Stream.concat(published.get().entries().stream(), w == null ? Stream.empty() : w.entries().stream());
    }

    private static boolean isReport(Address a) {
        return "outcome".equals(a.kind()) && REPORT.equals(a.name()) && a.version().isPresent();
    }
}

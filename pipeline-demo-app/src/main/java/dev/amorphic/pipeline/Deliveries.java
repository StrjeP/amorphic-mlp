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
import dev.amorphic.expectation.Differs;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.pipeline.data.Table;
import dev.amorphic.expectation.Fallback;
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

    /**
     * How the shadow's report compares with live's: the same report (equal hashes), the rows that differ, and facts.
     * Where the newer of the two recipes says where it is meant to differ ({@code differs}), each differing row is
     * sorted by it ({@code rows}, {@link Differs#classify}); otherwise {@code rows} is null. {@code summary} says it in
     * a line.
     */
    public record Match(boolean sameReport, int rowsOnlyLive, int rowsOnlyShadow, boolean factsMatch, String newer,
            List<Differs.Row> rows, String summary) {

        long count(Differs.Kind kind) {
            return rows == null ? 0 : rows.stream().filter(r -> r.kind() == kind).count();
        }

        /** Whether the reports differ only as the newer recipe declares: rows expected or signed off. */
        public boolean asDeclared() {
            return rows != null && count(Differs.Kind.TO_SIGN_OFF) == 0 && count(Differs.Kind.UNEXPLAINED) == 0;
        }
    }

    public record Night(String night, Side live, Side shadow, Match match) {}

    /**
     * The recipe in shadow: on trial (newer than the one serving) or the fallback (older); how many nights in a row it
     * met its expectation, and how many it needs.
     */
    public record Trial(String recipe, String role, int metInARow, int needed, boolean ready, List<String> happy) {}

    /** What a location's name shows in an environment. */
    public record Shows(String environment, String night, String dataset, String hash, String stored) {}

    public record View(String location, Instant at, List<Night> nights, Trial trial, List<Shows> shows,
            String expectation) {}

    /** Every night delivered so far, each judged at {@code at} (null: now, or the latest delivery if that is later). */
    public View view(Instant at) {
        Address location = location();
        // Only the report's: other outcomes deliver to locations of their own (act 2).
        List<Delivery> all = log.deliveries().stream().filter(d -> d.location().equals(location)).toList();
        Instant now = at != null ? at
                : Stream.concat(Stream.of(Instant.now()), all.stream().map(Delivery::at)).max(Comparator.naturalOrder())
                        .orElseThrow();
        Set<String> nights = new TreeSet<>();
        all.forEach(d -> nights.add(d.cycle()));
        Address trialRecipe = trialRecipe();
        Address serving = servingRecipe();
        Expectation live = expectation(serving);
        Expectation trial = trialRecipe == null ? null : expectation(trialRecipe);
        String firstTrialNight = trialRecipe == null ? null : all.stream()
                .filter(d -> d.environment().equals(Delivery.SHADOW) && trialRecipe.equals(d.recipe()))
                .map(Delivery::cycle).min(Comparator.naturalOrder()).orElse(null);
        List<Night> out = new ArrayList<>();
        for (String night : nights) {
            Optional<Delivery> l = location == null ? Optional.empty() : log.of(location, Delivery.LIVE, night);
            Optional<Delivery> s = location == null ? Optional.empty() : log.of(location, Delivery.SHADOW, night);
            Side liveSide = side(live, night, l.orElse(null), now, null);
            Match match = l.isPresent() && s.isPresent() && !s.get().at().isAfter(now) ? match(trial, l.get(), s.get())
                    : null;
            // A fallback that didn't run on a night it is no longer held for has nothing to be judged by.
            boolean fallback = trialRecipe != null && serving != null
                    && serving.version().orElseThrow().isNewerThan(trialRecipe.version().orElseThrow());
            // Nor does a recipe on trial on a night before its trial began.
            boolean beforeTrial = s.isEmpty() && (firstTrialNight == null || night.compareTo(firstTrialNight) < 0);
            Side shadowSide = (trial == null || fallback || beforeTrial) && s.isEmpty() ? null
                    : side(trial != null ? trial : live, night, s.orElse(null), now, match);
            out.add(new Night(night, liveSide, shadowSide, match));
        }
        List<Shows> shows = new ArrayList<>();
        if (location != null) {
            for (String env : List.of(Delivery.LIVE, Delivery.SHADOW)) {
                if (env.equals(Delivery.SHADOW) && trialRecipe == null) {
                    continue; // nothing is in shadow: its name is dropped
                }
                log.shows(location, env).filter(d -> !d.at().isAfter(now)).ifPresent(d -> shows.add(new Shows(env,
                        d.cycle(), d.dataset().id().toString(), d.dataset().hash(), d.dataset().stored())));
            }
        }
        return new View(location == null ? null : location.toString(), now, out,
                trial(trialRecipe, serving, trial, out), shows,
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
        if (match != null && v.met() && match.rows() != null) {
            if (match.count(Differs.Kind.UNEXPLAINED) > 0) {
                reasons.add(match.summary());
                state = Expectation.State.BREACHED;
                actions = expectation.unhappy();
                reasons.remove(0);
            } else if (match.count(Differs.Kind.TO_SIGN_OFF) > 0) {
                reasons.add(match.summary());
                reasons.remove(0);
                return new Side(arrived.recipe().toString(), arrived.dataset().id().toString(), arrived.dataset().hash(),
                        arrived.dataset().stored(), arrived.at(), HELD, List.of(), reasons);
            } else {
                reasons.add(match.summary());
            }
            if (!match.factsMatch()) {
                reasons.add("it didn't pass the same checks as the live report");
                state = Expectation.State.BREACHED;
                actions = expectation.unhappy();
            }
        } else if (match != null && v.met()) {
            if (!match.sameReport()) {
                reasons.add("its report differs from the live one: " + match.rowsOnlyShadow() + " row(s) only in the"
                        + " shadow, " + match.rowsOnlyLive() + " only in live");
            }
            if (!match.factsMatch()) {
                reasons.add("it didn't pass the same checks as the live report");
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

    /** A night held for a person: rows the newer recipe says may differ, which its rule doesn't account for. */
    static final String HELD = "held";

    /** The columns a report row is known by. */
    static final List<String> REPORT_KEY = List.of("day", "region");

    /**
     * Same hash, same report; only a mismatch is compared row by row, and sorted by the newer recipe's {@code differs}
     * where it has one.
     */
    private Match match(Expectation expectation, Delivery live, Delivery shadow) {
        boolean facts = expectation == null || expectation.factsMatch(live.quality(), shadow.quality());
        if (live.dataset().sameContent(shadow.dataset())) {
            return new Match(true, 0, 0, facts, null, null, "the same report");
        }
        Table liveTable = store.read(live.dataset().stored()).table();
        Table shadowTable = store.read(shadow.dataset().stored()).table();
        Set<List<String>> l = new HashSet<>(liveTable.rows());
        Set<List<String>> s = new HashSet<>(shadowTable.rows());
        int onlyLive = (int) l.stream().filter(r -> !s.contains(r)).count();
        int onlyShadow = (int) s.stream().filter(r -> !l.contains(r)).count();
        boolean liveNewer = live.recipe() != null && shadow.recipe() != null
                && live.recipe().version().orElseThrow().isNewerThan(shadow.recipe().version().orElseThrow());
        Address newer = liveNewer ? live.recipe() : shadow.recipe();
        Differs differs = newer == null ? null : differs(newer);
        if (differs == null) {
            return new Match(false, onlyLive, onlyShadow, facts, null, null,
                    (onlyLive + onlyShadow) + " rows differ");
        }
        Table older = liveNewer ? shadowTable : liveTable;
        Table newerTable = liveNewer ? liveTable : shadowTable;
        List<Differs.Row> rows = differs.classify(live.cycle(), REPORT_KEY, maps(older), maps(newerTable),
                accounted(live.cycle(), differs));
        List<String> parts = new ArrayList<>();
        for (Differs.Kind kind : Differs.Kind.values()) {
            long n = rows.stream().filter(r -> r.kind() == kind).count();
            if (n > 0) {
                parts.add(n + (n == 1 ? " row " : " rows ") + switch (kind) {
                    case EXPECTED -> "explained by " + differs.rule();
                    case SIGNED_OFF -> "signed off by a person";
                    case TO_SIGN_OFF -> "the rule doesn't explain, for a person to sign off";
                    case UNEXPLAINED -> "changed where " + newer.version().orElseThrow() + " doesn't say it would";
                });
            }
        }
        return new Match(false, onlyLive, onlyShadow, facts, newer.toString(), rows,
                (rows.stream().allMatch(r -> r.kind() == Differs.Kind.EXPECTED || r.kind() == Differs.Kind.SIGNED_OFF)
                        ? "differs only where it should: " : "differs: ") + String.join(", ", parts));
    }

    private static List<java.util.Map<String, String>> maps(Table t) {
        return t.rows().stream().map(r -> {
            java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
            for (int i = 0; i < t.columns().size(); i++) {
                m.put(t.columns().get(i), r.get(i));
            }
            return m;
        }).toList();
    }

    /**
     * What the rule's rows account for in the night's report, region by region: each order the rule selects, from the
     * night's orders as Intake staged them, once per order, was counted as a sale and is now subtracted, so it moves
     * its region's sales by twice its amount, down. This is the report's knowledge of how its rows make its figures.
     */
    private java.util.Map<String, java.util.Map<String, java.math.BigDecimal>> accounted(String night, Differs differs) {
        java.util.Map<String, java.util.Map<String, java.math.BigDecimal>> out = new java.util.HashMap<>();
        if (differs.rule() == null || !differs.columns().contains("sales")) {
            return out;
        }
        Table orders;
        try {
            orders = store.read("staging/intake/" + night + "/orders.csv").table();
        } catch (RuntimeException e) {
            return out;
        }
        Table customers = store.reference("customers.csv");
        java.util.Map<String, String> regions = new java.util.HashMap<>();
        customers.rows().forEach(r -> regions.put(r.get(customers.column("customer_id")),
                r.get(customers.column("region"))));
        Set<String> seen = new HashSet<>();
        for (java.util.Map<String, String> order : maps(orders)) {
            if (!seen.add(order.get("order_id")) || !differs.selects(order)) {
                continue;
            }
            String key = night + ", " + regions.getOrDefault(order.get("customer_id"), "Unknown");
            out.computeIfAbsent(key, k -> new java.util.HashMap<>()).merge("sales",
                    new java.math.BigDecimal(order.get("amount")).multiply(java.math.BigDecimal.valueOf(-2)),
                    java.math.BigDecimal::add);
        }
        return out;
    }

    /** Where {@code recipe} says it is meant to differ: its own entry's {@code differs}, the published one's last. */
    Differs differs(Address recipe) {
        return entries(true).filter(e -> e.address().equals(recipe)).filter(e -> e.aspects().containsKey("differs"))
                .map(e -> Differs.read(e.aspects().get("differs").body())).reduce((a, b) -> b).orElse(null);
    }

    /** The owner of the report's location: who signs off its rows, and who corrects its history. */
    String locationOwner() {
        Address location = location();
        return entries().filter(e -> e.address().equals(location)).filter(e -> e.aspects().containsKey("about"))
                .map(e -> e.aspects().get("about").body().path("owner").asText(null)).filter(o -> o != null)
                .findFirst().orElse(null);
    }

    private static Trial trial(Address recipe, Address serving, Expectation expectation, List<Night> nights) {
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
        String role = serving != null && recipe.version().orElseThrow().isNewerThan(serving.version().orElseThrow())
                ? "trial" : "fallback";
        return new Trial(recipe.toString(), role, inARow, needed, inARow >= needed,
                expectation.happy().stream().map(Action::word).toList());
    }

    /**
     * What a name holds: the dataset, its hash, the night and the recipe that made it, when it landed, the quality
     * conditions it carries (each held or failed, with how many facts said so), and how that night stands.
     */
    public record Holding(String environment, String dataset, String hash, String night, String recipe,
            Instant landed, List<String> facts, String state) {}

    /** A version of the outcome: which catalogue holds it, and its part now (serving, trial, fallback, withdrawn...). */
    public record RecipeState(String recipe, String catalogue, String role, String withdrawn) {}

    /**
     * A staging location: whose it is, which steps of a recipe still running stage there (none: nothing writes or reads
     * it), and why it was retired, if it was.
     */
    public record Staging(String location, String owner, List<String> stagedBy, String retired) {

        public boolean unused() {
            return retired == null && stagedBy.isEmpty();
        }
    }

    /**
     * The fallback held in shadow (slice 8): the recipe, the night the recipe replacing it was published, and where each
     * cycle stands ({@link Fallback#judge}); released once every cycle is let go.
     */
    public record Held(String recipe, String since, List<Fallback.Cycle> cycles, boolean released) {}

    /**
     * The inventory of the report's location: what each name holds, every recipe for it, the teams' staging locations,
     * and the fallback held, if one is.
     */
    public record Inventory(String location, Instant at, List<Holding> names, List<RecipeState> recipes,
            List<Staging> staging, Held fallback) {

        Inventory withFallback(Held fallback) {
            return new Inventory(location, at, names, recipes, staging, fallback);
        }
    }

    /** A report's quality facts, condition by condition: held or failed, and how many facts said so. */
    static List<String> facts(Quality quality) {
        java.util.Map<String, List<Boolean>> conditions = new java.util.TreeMap<>();
        quality.facts().forEach(f -> conditions.computeIfAbsent(f.condition(), k -> new ArrayList<>()).add(f.held()));
        return conditions.entrySet().stream().map(e -> e.getKey() + " ("
                + (e.getValue().stream().allMatch(b -> b) ? "" : "FAILED: ") + e.getValue().stream()
                        .filter(b -> b).count() + (e.getValue().stream().allMatch(b -> b) ? "" : " of " + e.getValue().size())
                + (e.getValue().size() == 1 ? " check passed)" : " checks passed)")).toList();
    }

    /** What the location's names hold now, and the recipes for the outcome, read from the delivery log and catalogues. */
    public Inventory inventory() {
        View view = view(null);
        Address location = location();
        List<Holding> names = new ArrayList<>();
        for (Shows s : view.shows()) {
            Delivery d = log.shows(location, s.environment()).orElseThrow();
            Night night = view.nights().stream().filter(n -> n.night().equals(d.cycle())).findFirst().orElse(null);
            Side side = night == null ? null : s.environment().equals(Delivery.LIVE) ? night.live() : night.shadow();
            List<String> facts = facts(d.quality());
            names.add(new Holding(s.environment(), s.dataset(), s.hash(), d.cycle(),
                    d.recipe() == null ? null : d.recipe().toString(), d.at(), facts,
                    side == null ? null : side.state()));
        }
        Address serving = servingRecipe();
        Address inShadow = trialRecipe();
        List<RecipeState> recipes = new ArrayList<>();
        java.util.Set<Address> seen = new java.util.HashSet<>();
        for (var pair : List.of(java.util.Map.entry("pkg:catalogue/pipeline", published.get()),
                java.util.Map.entry("pkg:catalogue/pipeline-workshop", workshop.get() == null ? published.get()
                        : workshop.get()))) {
            for (dev.amorphic.composer.Recipe r : pair.getValue().catalogue().outcomes()) {
                if (!isReport(r.address()) || !seen.add(r.address())) {
                    continue;
                }
                String role = r.isWithdrawn() ? (r.withdrawn().startsWith("Retired") ? "retired" : "withdrawn")
                        : r.address().equals(serving) ? "in use: makes the live report"
                        : r.address().equals(inShadow)
                                ? (serving != null && r.address().version().orElseThrow()
                                        .isNewerThan(serving.version().orElseThrow()) ? "on trial" : "the fallback")
                                        + ": its report goes to shadow"
                        : r.visibility().stage().name().toLowerCase(java.util.Locale.ROOT);
                recipes.add(new RecipeState(r.address().toString(), pair.getKey(), role, r.withdrawn()));
            }
        }
        recipes.sort(Comparator.comparing((RecipeState r) -> Address.parse(r.recipe()).version().orElseThrow()));
        return new Inventory(location == null ? null : location.toString(), view.at(), names, recipes, staging(),
                null);
    }

    /** The recipes still running for the report: the one serving, and the one in shadow, if any. */
    List<dev.amorphic.composer.Recipe> running() {
        Address serving = servingRecipe();
        Address inShadow = trialRecipe();
        return recipes().filter(r -> r.address().equals(serving) || r.address().equals(inShadow))
                .collect(java.util.stream.Collectors.toMap(r -> r.address(), r -> r, (a, b) -> a,
                        java.util.LinkedHashMap::new)).values().stream().toList();
    }

    /**
     * The teams' staging locations, and the steps of the recipes still running that stage there: a step stages when
     * the catalogue says its capability writes a copy, unless it runs inside a bundle, which stages nothing between its
     * parts.
     */
    public List<Staging> staging() {
        CatalogueCopy copy = published.get();
        List<dev.amorphic.composer.Recipe> running = running();
        List<Staging> out = new ArrayList<>();
        for (Entry e : copy.entries()) {
            if (e.kind() != Aspects.Kind.LOCATION || !e.address().name().startsWith("staging-")) {
                continue;
            }
            String owner = e.aspects().get("about").body().path("owner").asText(null);
            String retired = e.aspects().containsKey("lifecycle")
                    ? e.aspects().get("lifecycle").body().path("withdrawn").asText(null) : null;
            List<String> stagedBy = new ArrayList<>();
            for (dev.amorphic.composer.Recipe r : running) {
                for (dev.amorphic.composer.Recipe.Step step : r.steps()) {
                    if (step.bundle() == null && owner != null && owner.equals(owner(copy, step.capability()))
                            && stages(copy, step.capability())) {
                        stagedBy.add(r.address().version().orElseThrow() + "'s " + step.name());
                    }
                }
            }
            out.add(new Staging(e.address().toString(), owner, stagedBy, retired));
        }
        return out;
    }

    /** The owner the catalogue names for {@code capability}'s entry. */
    static String owner(CatalogueCopy copy, Address capability) {
        Address bare = Address.of(capability.kind(), capability.name());
        return copy.entries().stream().filter(e -> e.address().equals(bare)).findFirst()
                .map(e -> e.aspects().get("owner")).map(a -> a.body().path("name").asText(null)).orElse(null);
    }

    private static boolean stages(CatalogueCopy copy, Address capability) {
        return copy.catalogue().actions().stream()
                .filter(a -> a.address().kind().equals(capability.kind()) && a.address().name().equals(capability.name()))
                .anyMatch(a -> a.cost().measures().getOrDefault("copies", 0L) > 0);
    }

    /** The recipe that serves the outcome: the highest version published to everyone. */
    Address servingRecipe() {
        return published.get().catalogue().outcomes().stream().filter(r -> isReport(r.address()))
                .filter(r -> r.visibility().stage() == dev.amorphic.addressing.Visibility.Stage.EVERYONE)
                .filter(r -> !r.isWithdrawn()).map(r -> r.address()).max(Comparator.comparing(a -> a.version().orElseThrow())).orElse(null);
    }

    /**
     * The recipe in shadow: the highest version of the outcome at stage shadow, in either catalogue, that isn't the
     * one serving and isn't withdrawn. Newer than the one serving, it is on trial; older, it is the fallback.
     */
    Address trialRecipe() {
        Address serving = servingRecipe();
        return recipes().filter(r -> isReport(r.address()) && !r.isWithdrawn())
                .filter(r -> r.visibility().stage() == dev.amorphic.addressing.Visibility.Stage.SHADOW)
                .map(r -> r.address()).filter(a -> !a.equals(serving))
                .max(Comparator.comparing(a -> a.version().orElseThrow())).orElse(null);
    }

    private Stream<dev.amorphic.composer.Recipe> recipes() {
        CatalogueCopy w = workshop.get();
        return Stream.concat(published.get().catalogue().outcomes().stream(),
                w == null ? Stream.empty() : w.catalogue().outcomes().stream());
    }

    /**
     * The expectation {@code recipe} is judged by: its own entry's, or else the one the outcome's published versions
     * carry (the expectation travels with the outcome). Null if none says.
     */
    Expectation expectation(Address recipe) {
        if (recipe == null) {
            return null;
        }
        // The published entry's word is the last, after the workshop's.
        CatalogueCopy w = workshop.get();
        Stream<Entry> workshopFirst = Stream.concat(w == null ? Stream.empty() : w.entries().stream(),
                published.get().entries().stream());
        Optional<JsonNode> own = workshopFirst.filter(e -> e.address().equals(recipe))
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

    /** Every entry, the workshop's first when {@code workshopFirst}, so the published word comes last. */
    private Stream<Entry> entries(boolean workshopFirst) {
        if (!workshopFirst) {
            return entries();
        }
        CatalogueCopy w = workshop.get();
        return Stream.concat(w == null ? Stream.empty() : w.entries().stream(), published.get().entries().stream());
    }

    private static boolean isReport(Address a) {
        return "outcome".equals(a.kind()) && REPORT.equals(a.name()) && a.version().isPresent();
    }
}

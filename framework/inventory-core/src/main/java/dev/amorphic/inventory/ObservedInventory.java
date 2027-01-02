package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.catalogue.Catalogue;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Builds the inventory from what it sees: the live address table, the evidence counters, the catalogue, and who answers
 * at each web address a version can be reached (/health, then /meta). It looks wherever the table points, and wherever an
 * instance of a version is declared (or its catalogue entry says it can be reached, if none is), so a version that has left the table is still found while it runs.
 *
 * <p>Only what answers, is well and says which version it is counts as available. What was seen is kept in a record
 * ({@link Bindings}), so a version that is lost is still known. It looks each time it is asked, and in between if told
 * to ({@link #watch}). What runs inside the app isn't in that record: there is nobody separate to ask, so it is there
 * whenever the table says so.
 */
public final class ObservedInventory implements Inventory, AutoCloseable {

    /** How often it looks by itself, for whoever has no reason to choose otherwise. */
    public static final Duration EVERY = Duration.ofSeconds(5);

    private static final Duration MAX_PROBE = Duration.ofSeconds(2);
    /** How something came to be seen, as the record has it. */
    private static final String LOOK = "look";
    private static final System.Logger LOG = System.getLogger(ObservedInventory.class.getName());

    private final Sources.Routing routing;
    private final Sources.Evidence evidence;
    private final Sources.Health health;
    private final Sources.Meta meta;
    private final Sources.Catalogues catalogue;
    private final Supplier<Instances> declared;
    private final int minEvidence;
    private final Clock clock;
    private final Map<Address, String> knownPlacements;
    private final Bindings bindings;
    /** What the platforms say, or null if this inventory wasn't told of any. */
    private final Platforms platforms;
    private final Sources.Runs runs;
    private final ExecutorService probes = Executors.newVirtualThreadPerTaskExecutor();
    /** The catalogue as last read, for the terms of a version that is lost. */
    private volatile CatalogueView known;
    private ScheduledExecutorService watch;

    /**
     * @param meta            asks at each web address who is there ({@code /meta}, spec 03). What can't say is as good as not there,
     *                        and an instance of something other than the routed version is a problem
     * @param catalogue       the catalogue as the reader has it, with the state of its copy (spec 05): a stale copy makes
     *                        the inventory not ready, and an edit the catalogue refused is reported as a problem
     * @param knownPlacements where tooling is running when the address table doesn't route it, by address
     *                        (for example the inventory itself, in-process by default). Shown against its
     *                        catalogue entry only while it isn't routed.
     * @param record          the file what was seen is kept in. Another inventory may take it over, as long as only one
     *                        is in use at a time
     */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Meta meta, Sources.Catalogues catalogue, int minEvidence, Clock clock,
            Map<Address, String> knownPlacements, Path record) {
        this(routing, evidence, health, meta, catalogue, () -> Instances.NONE, minEvidence, clock, knownPlacements, record);
    }

    /** @param declared the instances that were declared, read at each look; each says where it is, by its handle */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Meta meta, Sources.Catalogues catalogue, Supplier<Instances> declared, int minEvidence, Clock clock,
            Map<Address, String> knownPlacements, Path record) {
        this(routing, evidence, health, meta, catalogue, declared, minEvidence, clock, knownPlacements, record, null);
    }

    /** @param platforms what the platforms say is running, and where ({@link Whereabouts}); null if nobody asks them */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Meta meta, Sources.Catalogues catalogue, Supplier<Instances> declared, int minEvidence, Clock clock,
            Map<Address, String> knownPlacements, Path record, Platforms platforms) {
        this(routing, evidence, health, meta, catalogue, declared, minEvidence, clock, knownPlacements, record, platforms,
                List::of);
    }

    /** @param runs how each running version did on the test cases it was sent ({@link TestCases}) */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Meta meta, Sources.Catalogues catalogue, Supplier<Instances> declared, int minEvidence, Clock clock,
            Map<Address, String> knownPlacements, Path record, Platforms platforms, Sources.Runs runs) {
        this.runs = runs;
        this.platforms = platforms;
        this.declared = declared;
        this.meta = meta;
        this.knownPlacements = Map.copyOf(knownPlacements);
        this.routing = routing;
        this.evidence = evidence;
        this.health = health;
        this.catalogue = catalogue;
        this.minEvidence = minEvidence;
        this.clock = clock;
        this.bindings = new Bindings(record, new Templates(() -> known.catalogue(), () -> known.recipes()));
    }

    /**
     * Also looks every so often, so that what happens between two questions is seen. For now: later it should be told by
     * events, and look only to catch what they missed.
     *
     * @param when asked before each look: whether this is the inventory in use
     */
    public synchronized void watch(Duration every, BooleanSupplier when) {
        if (watch != null) {
            throw new IllegalStateException("this inventory is already watching");
        }
        watch = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("inventory-watch").factory());
        AtomicReference<String> trouble = new AtomicReference<>();
        watch.scheduleWithFixedDelay(() -> {
            String now = null;
            try {
                if (when.getAsBoolean()) {
                    see(routing.current(), catalogue.current(), declared.get(), clock.instant().plus(EVERY));
                }
            } catch (Exception e) {
                now = message(e);
            }
            // Said once, not every few seconds for as long as it lasts.
            if (now != null && !now.equals(trouble.get())) {
                LOG.log(System.Logger.Level.WARNING, "the inventory couldn't look: " + now);
            }
            trouble.set(now);
        }, every.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void close() {
        if (watch != null) {
            watch.shutdownNow();
        }
        probes.shutdownNow();
    }

    @Override
    public Told tell(Notice notice, Duration timeout) {
        try {
            known = catalogue.current();
            Instant now = clock.instant();
            switch (notice.planned()) {
                case STARTING -> bindings.started(webAddress(notice.where()), notice.version(), notice.by(), now);
                case STOPPING -> bindings.stopping(webAddress(notice.where()), notice.version(), notice.why(), notice.by(), now);
            }
            return new Noted();
        } catch (Exception e) {
            return new NotNoted(message(e));
        }
    }

    @Override
    public Result observe(Duration timeout) {
        Instant deadline = clock.instant().plus(timeout);
        RoutingView table;
        CatalogueView view;
        Instances instances;
        try {
            table = routing.current();
        } catch (Exception e) {
            return new Unavailable("cannot read the live address table: " + message(e));
        }
        try {
            view = catalogue.current();
        } catch (Exception e) {
            return new Unavailable("cannot read the catalogue: " + message(e));
        }

        try {
            instances = declared.get();
        } catch (Exception e) {
            return new Unavailable("cannot read the declared instances: " + message(e));
        }

        Catalogue cat = view.catalogue();
        Seen seen = see(table, view, instances, deadline);

        EvidenceView ev;
        try {
            // Read after the table and probes, so a table switch during observation shows as a generation mismatch.
            ev = evidence.current();
        } catch (Exception e) {
            return new Unavailable("cannot read evidence: " + message(e));
        }

        List<InventorySnapshot.Placement> placements = new ArrayList<>();
        List<String> notReady = new ArrayList<>();
        List<String> problems = new ArrayList<>(seen.problems());
        for (RoutingView.Role r : table.roles()) {
            boolean local = "local".equals(r.bindingType());
            HealthCheck h = local ? HealthCheck.inProcess() : seen.at(r.url()).health();
            MetaCheck who = local ? MetaCheck.inProcess() : seen.at(r.url()).who();
            placements.add(new InventorySnapshot.Placement(r.capability(), r.role(), r.address(), r.bindingType(),
                    r.url(), r.weight(), h, who));
            if (!h.healthy()) {
                notReady.add(r.address() + " (" + r.role() + ", " + r.url() + ") isn't answering its health check: " + h.detail());
            }
            Address address;
            try {
                address = r.parsedAddress();
            } catch (AddressException e) {
                problems.add("the " + named(r.role()) + " of " + r.capability() + " has a bad address: " + e.getMessage());
                continue;
            }
            Address there = local ? address : seen.at(r.url()).version();
            if (h.healthy() && there == null) {
                notReady.add(r.address() + " (" + r.role() + ", " + r.url() + ") can't say what it is: " + who.detail());
            } else if (h.healthy() && !there.equals(address)) {
                notReady.add(r.address() + " (" + r.role() + ", " + r.url() + ") isn't there: " + there + " answers instead");
                problems.add("the " + named(r.role()) + " of " + r.capability() + " is routed to " + address + ", but "
                        + r.url() + " is " + who.identity() + ", which runs " + who.realises());
            }
            cat.find(r.capability(), address).ifPresentOrElse(v -> {
                if (v.isWithdrawn()) {
                    problems.add(r.address() + " is routed as " + r.role() + " but is withdrawn: " + v.withdrawn());
                }
                if (!v.allows(r.bindingType())) {
                    problems.add(r.address() + " is routed as " + r.bindingType() + " but the catalogue allows only "
                            + v.locations());
                }
            }, () -> problems.add(r.address() + " is routed as " + r.role() + " but is not in the catalogue"));
        }

        CatalogueView.State copy = view.state();
        if (copy != null && copy.stale()) {
            notReady.add("the catalogue (" + copy.where() + ") hasn't answered since " + copy.staleSince() + ": "
                    + copy.error() + ". Carrying on with the copy held, at change " + copy.shortChangeNumber());
        }
        if (copy != null && copy.problem() != null) {
            problems.add("the catalogue " + copy.problem());
        }

        if (ev.generation() != table.generation()) {
            notReady.add("the address table changed while the inventory was looking (the table is number " + table.generation()
                    + ", the evidence is for number " + ev.generation() + ")");
        } else if (ev.servedTotal() < minEvidence) {
            notReady.add("only " + ev.servedTotal() + " of the " + minEvidence + " calls needed have been answered since"
                    + " address table " + ev.generation() + " went live");
        }

        List<InventorySnapshot.Shown> shown = List.of();
        try {
            shown = TestCases.shown(cat, seen.standings(), placements, runs.current());
        } catch (Exception e) {
            // Nothing that runs depends on it, so the rest is still worth having.
            problems.add("can't read how the running versions did on their test cases: " + message(e));
        }
        shown.stream().filter(s -> !s.meets() && TestCases.builtFor(s)).map(TestCases::fault).distinct().forEach(problems::add);

        return new Observed(new InventorySnapshot(clock.instant(), table.generation(), table.source(),
                notReady.isEmpty(), notReady, minEvidence, placements, ev, catalogueEntries(cat, table, knownPlacements, view.from()),
                problems, copy, seen.standings(),
                instances.declared().stream().map(InventorySnapshot.Declared::of).toList(), whereabouts(seen, view, instances), shown));
    }

    private Whereabouts whereabouts(Seen seen, CatalogueView view, Instances instances) {
        return platforms == null ? null : platforms.join(seen.said(), new Whereabouts.Known(view.places(), instances,
                view.catalogue().acceptsUndeclared(), seen.standings()), clock.instant());
    }

    /**
     * What answered at one web address.
     *
     * @param version which version it is, or null if nothing answered that is well and can say
     */
    private record Answer(HealthCheck health, MetaCheck who, Address version) {}

    /**
     * One look: what answered at each web address, where every version stands after it, what couldn't be recorded, and what
     * the platforms say (null if nobody asks them).
     */
    private record Seen(Map<String, Answer> webAddresses, List<InventorySnapshot.Standing> standings, List<String> problems,
            Platforms.Read said) {

        Answer at(String url) {
            return webAddresses.get(webAddress(url));
        }
    }

    /** Asks at every web address a version may have, all at once, and records what is news. */
    private Seen see(RoutingView table, CatalogueView view, Instances instances, Instant deadline) {
        known = view;
        Instant asked = clock.instant();
        Set<String> webAddresses = webAddresses(table, view.catalogue(), instances, asked);
        Duration budget = min(MAX_PROBE, Duration.between(asked, deadline));
        Map<String, CompletableFuture<HealthCheck>> healthAsked = askAll(webAddresses, budget, health::check);
        Map<String, CompletableFuture<MetaCheck>> metaAsked = askAll(webAddresses, budget, meta::ask);
        Set<String> late = new HashSet<>();
        Map<String, HealthCheck> checks = collect(healthAsked, deadline, late, url -> new HealthCheck(
                HealthCheck.Status.DOWN, url + "/health", null, "no answer before the inventory's deadline"));
        Map<String, MetaCheck> answers = collect(metaAsked, deadline, late,
                url -> MetaCheck.noAnswer(url + "/meta: no answer before the inventory's deadline"));

        Map<String, Answer> found = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (String webAddress : webAddresses) {
            HealthCheck h = checks.get(webAddress);
            MetaCheck who = answers.get(webAddress);
            Address version = h.healthy() ? version(who) : null;
            found.put(webAddress, new Answer(h, who, version));
            try {
                if (version != null) {
                    bindings.answered(webAddress, version, who.identity(), LOOK, asked);
                } else if (budget.compareTo(MAX_PROBE) >= 0 && !late.contains(webAddress)) {
                    // A caller in a hurry shows nothing about who is there: only one given its time has gone silent.
                    bindings.silent(webAddress, h.healthy() ? who.detail() : h.detail(), LOOK, asked);
                }
            } catch (IllegalArgumentException | IllegalStateException | UncheckedIOException e) {
                String problem = "what was seen can't be recorded: " + message(e);
                if (!problems.contains(problem)) {
                    problems.add(problem);
                }
            }
        }
        List<InventorySnapshot.Standing> standings = bindings.all(clock.instant()).stream().map(b -> {
            Answer a = found.get(b.where());
            return InventorySnapshot.Standing.of(b, a != null && b.version().equals(a.version()));
        }).toList();
        return new Seen(found, standings, problems, platforms == null ? null : platforms.read(view.places(), asked));
    }

    /**
     * Where a version may be: wherever the table points, wherever one can be reached ({@link Instances#addresses}), and
     * wherever one was still being followed when last seen.
     */
    private Set<String> webAddresses(RoutingView table, Catalogue cat, Instances instances, Instant now) {
        Set<String> out = new LinkedHashSet<>();
        for (RoutingView.Role r : table.roles()) {
            if (!"local".equals(r.bindingType()) && r.url() != null) {
                out.add(webAddress(r.url()));
            }
        }
        cat.capabilities().keySet().forEach(c -> cat.versions(c).stream().filter(v -> !v.isPlanned())
                .forEach(v -> instances.addresses(v).forEach(url -> out.add(webAddress(url)))));
        bindings.all(now).stream()
                .filter(b -> b.state() != Binding.State.ENDED && b.state() != Binding.State.FAILED)
                .forEach(b -> out.add(b.where()));
        return out;
    }

    private static String webAddress(String url) {
        return Http.base(url);
    }

    private <T> Map<String, CompletableFuture<T>> askAll(Set<String> webAddresses, Duration budget,
            BiFunction<String, Duration, T> ask) {
        Map<String, CompletableFuture<T>> pending = new LinkedHashMap<>();
        webAddresses.forEach(p -> pending.put(p, CompletableFuture.supplyAsync(() -> ask.apply(p, budget), probes)));
        return pending;
    }

    /** Waits for each answer until the deadline; one that hasn't come by then is noted, and given as {@code instead}. */
    private <T> Map<String, T> collect(Map<String, CompletableFuture<T>> pending, Instant deadline, Set<String> late,
            Function<String, T> instead) {
        Map<String, T> results = new LinkedHashMap<>();
        pending.forEach((url, future) -> {
            long left = Math.max(1, Duration.between(clock.instant(), deadline).toMillis());
            try {
                results.put(url, future.get(left, TimeUnit.MILLISECONDS));
            } catch (Exception e) {
                future.cancel(true);
                late.add(url);
                results.put(url, instead.apply(url));
            }
        });
        return results;
    }

    /** The one version {@code who} says it is, or null if it doesn't say. */
    private static Address version(MetaCheck who) {
        if (!who.answered()) {
            return null;
        }
        try {
            Address a = Address.parse(who.realises());
            return a.isPinned() ? a : null;
        } catch (AddressException e) {
            return null;
        }
    }

    private static List<InventorySnapshot.CatalogueEntry> catalogueEntries(Catalogue cat, RoutingView table,
            Map<Address, String> known, Map<String, String> from) {
        List<InventorySnapshot.CatalogueEntry> entries = new ArrayList<>();
        cat.capabilities().forEach((capability, c) -> {
            for (Catalogue.Version v : cat.versions(capability)) {
                List<String> roles = table.roles().stream()
                        .filter(r -> r.capability().equals(capability) && sameAddress(r, v.address()))
                        .map(RoutingView.Role::role)
                        .toList();
                // Where it runs is only reported for tooling the table doesn't route; routed, the table says.
                entries.add(new InventorySnapshot.CatalogueEntry(capability, cat.kind(capability), v.address().toString(),
                        v.locations(), v.withdrawn(), v.planned(), roles, roles.isEmpty() ? known.get(v.address()) : null,
                        from.get(v.address().toString()), v.deprecated() == null ? null
                                : new InventorySnapshot.Deprecated(v.deprecated().why(), v.deprecated().use().toString())));
            }
        });
        return entries;
    }

    private static boolean sameAddress(RoutingView.Role r, Address address) {
        try {
            return r.parsedAddress().equals(address);
        } catch (AddressException e) {
            return false;
        }
    }

    private static Duration min(Duration a, Duration b) {
        Duration m = a.compareTo(b) <= 0 ? a : b;
        return m.isNegative() || m.isZero() ? Duration.ofMillis(1) : m;
    }

    private static String message(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    /** A role in words: the serve role is the serving version. */
    private static String named(String role) {
        return "serve".equals(role) ? "serving version" : role;
    }
}

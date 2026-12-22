package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.catalogue.Catalogue;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Builds the inventory from observation on every call: the live address table, a /health probe
 * of each remote address and who answers there (/meta), the evidence counters and the catalogue. Nothing is stored, so after
 * any move the next observation reflects the new shape.
 */
public final class ObservedInventory implements Inventory {

    private static final Duration MAX_PROBE = Duration.ofSeconds(2);

    private final Sources.Routing routing;
    private final Sources.Evidence evidence;
    private final Sources.Health health;
    private final Sources.Meta meta;
    private final Sources.Catalogues catalogue;
    private final int minEvidence;
    private final Clock clock;
    private final Map<Address, String> knownPlacements;
    private final ExecutorService probes = Executors.newVirtualThreadPerTaskExecutor();

    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Supplier<Catalogue> catalogue, int minEvidence, Clock clock) {
        this(routing, evidence, health, catalogue, minEvidence, clock, Map.of());
    }

    /**
     * @param knownPlacements where tooling is running when the address table doesn't route it, by address
     *                        (for example the inventory itself, in-process by default). Shown against its
     *                        catalogue entry only while it isn't routed.
     */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Supplier<Catalogue> catalogue, int minEvidence, Clock clock, Map<Address, String> knownPlacements) {
        this(routing, evidence, health, () -> CatalogueView.unknown(catalogue.get()), minEvidence, clock,
                knownPlacements);
    }

    /**
     * @param catalogue the catalogue as the reader has it, with the state of its copy (spec 05): a stale copy makes
     *                  the inventory not ready, and an edit the catalogue refused is reported as a problem
     */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Catalogues catalogue, int minEvidence, Clock clock, Map<Address, String> knownPlacements) {
        this(routing, evidence, health, (url, timeout) -> MetaCheck.notAsked(), catalogue, minEvidence, clock,
                knownPlacements);
    }

    /**
     * @param meta asks each remote binding who it is ({@code /meta}, spec 03): the placement shows who answered, and
     *             an instance that realises something other than the routed address is a problem. Not answering
     *             {@code /meta} is shown on the placement but doesn't make the inventory not ready.
     */
    public ObservedInventory(Sources.Routing routing, Sources.Evidence evidence, Sources.Health health,
            Sources.Meta meta, Sources.Catalogues catalogue, int minEvidence, Clock clock,
            Map<Address, String> knownPlacements) {
        this.meta = meta;
        this.knownPlacements = Map.copyOf(knownPlacements);
        this.routing = routing;
        this.evidence = evidence;
        this.health = health;
        this.catalogue = catalogue;
        this.minEvidence = minEvidence;
        this.clock = clock;
    }

    @Override
    public Result observe(Duration timeout) {
        Instant deadline = clock.instant().plus(timeout);
        RoutingView table;
        CatalogueView view;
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

        Catalogue cat = view.catalogue();
        Map<String, CompletableFuture<HealthCheck>> healthAsked = askAll(table, deadline, health::check);
        Map<String, CompletableFuture<MetaCheck>> metaAsked = askAll(table, deadline, meta::ask);
        Map<String, HealthCheck> checks = collect(healthAsked, deadline, url -> new HealthCheck(
                HealthCheck.Status.DOWN, url + "/health", null, "no answer before the inventory's deadline"));
        Map<String, MetaCheck> answers = collect(metaAsked, deadline,
                url -> MetaCheck.noAnswer(url + "/meta: no answer before the inventory's deadline"));

        EvidenceView ev;
        try {
            // Read after the table and probes, so a table switch during observation shows as a generation mismatch.
            ev = evidence.current();
        } catch (Exception e) {
            return new Unavailable("cannot read evidence: " + message(e));
        }

        List<InventorySnapshot.Placement> placements = new ArrayList<>();
        List<String> notReady = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (RoutingView.Role r : table.roles()) {
            boolean local = "local".equals(r.bindingType());
            HealthCheck h = local ? HealthCheck.inProcess() : checks.get(r.url());
            MetaCheck who = local ? MetaCheck.inProcess() : answers.get(r.url());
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
            if (who != null && who.answered() && !realises(who, address)) {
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

        return new Observed(new InventorySnapshot(clock.instant(), table.generation(), table.source(),
                notReady.isEmpty(), notReady, minEvidence, placements, ev, catalogueEntries(cat, table, knownPlacements, view.from()),
                problems, copy));
    }

    /** Asks each distinct remote URL in parallel, each within the overall deadline. */
    private <T> Map<String, CompletableFuture<T>> askAll(RoutingView table, Instant deadline,
            BiFunction<String, Duration, T> ask) {
        Map<String, CompletableFuture<T>> pending = new LinkedHashMap<>();
        for (RoutingView.Role r : table.roles()) {
            if (!"local".equals(r.bindingType()) && r.url() != null && !pending.containsKey(r.url())) {
                Duration budget = min(MAX_PROBE, Duration.between(clock.instant(), deadline));
                pending.put(r.url(), CompletableFuture.supplyAsync(() -> ask.apply(r.url(), budget), probes));
            }
        }
        return pending;
    }

    /** Waits for each answer until the deadline; one that hasn't come by then is {@code late}. */
    private <T> Map<String, T> collect(Map<String, CompletableFuture<T>> pending, Instant deadline,
            Function<String, T> late) {
        Map<String, T> results = new LinkedHashMap<>();
        pending.forEach((url, future) -> {
            long left = Math.max(1, Duration.between(clock.instant(), deadline).toMillis());
            try {
                results.put(url, future.get(left, TimeUnit.MILLISECONDS));
            } catch (Exception e) {
                future.cancel(true);
                results.put(url, late.apply(url));
            }
        });
        return results;
    }

    private static boolean realises(MetaCheck who, Address routed) {
        try {
            return Address.parse(who.realises()).equals(routed);
        } catch (AddressException e) {
            return false;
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
                        from.get(v.address().toString())));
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

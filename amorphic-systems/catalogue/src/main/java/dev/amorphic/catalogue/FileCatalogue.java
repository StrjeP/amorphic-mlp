package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.planner.Contract;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * The catalogue, served from its store (a file edited by hand), in-process or inside the catalogue service
 * (spec 05). It holds the whole content and answers lookups, the listing and the policy from it (pass 2). It checks
 * the store for changes ({@link #check()}, every second once {@link #start started}) and sends a change event,
 * naming the addresses that changed, to every subscriber whose lease is current.
 *
 * <p>The catalogue is append only: withdrawing a version is the logical delete. An edit that removes an address it
 * was serving, that changes or removes a version's contract, or that can't be read at all (including one whose
 * versions break an earlier version's contract) is refused: it keeps serving what it had, sends no event, and reports
 * the problem until the store is put right. It keeps no history, so it compares with what it has served since it
 * started.
 */
public final class FileCatalogue implements CatalogueSource, AutoCloseable {

    private static final System.Logger LOG = System.getLogger(FileCatalogue.class.getName());

    /** How long a subscription lasts without being renewed. */
    public static final Duration LEASE = Duration.ofSeconds(15);

    private record Lease(Subscriber subscriber, Instant expires) {}

    private final Path store;
    private final Address address;
    private final Clock clock;
    private final Executor events;
    private final Map<String, Lease> leases = new ConcurrentHashMap<>();
    private volatile CatalogueCopy current;
    private volatile String problem;
    private ScheduledExecutorService watcher;

    /** Reads the store now; a store that can't be read fails here. */
    public FileCatalogue(Path store, Address address, Clock clock, Executor events) {
        this.store = store;
        this.address = address;
        this.clock = clock;
        this.events = events;
        this.current = CatalogueCopy.of(address, Catalogue.tree(store));
    }

    public FileCatalogue(Path store, Address address) {
        this(store, address, Clock.systemUTC(), Executors.newVirtualThreadPerTaskExecutor());
    }

    /** Checks the store every {@code every} from now on. */
    public synchronized FileCatalogue start(Duration every) {
        if (watcher == null) {
            watcher = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "catalogue-watcher");
                t.setDaemon(true);
                return t;
            });
            watcher.scheduleWithFixedDelay(this::checkQuietly, every.toMillis(), every.toMillis(),
                    TimeUnit.MILLISECONDS);
        }
        return this;
    }

    @Override
    public synchronized void close() {
        if (watcher != null) {
            watcher.shutdownNow();
            watcher = null;
        }
    }

    @Override
    public Address address() {
        return address;
    }

    @Override
    public String describe() {
        return "in-process, from " + store.getFileName();
    }

    public Path store() {
        return store;
    }

    /** The whole content as of now: what this catalogue answers from. */
    public CatalogueCopy current() {
        return current;
    }

    @Override
    public Answer lookup(Lookup lookup) {
        return current.lookup(lookup);
    }

    @Override
    public CatalogueCopy listing() {
        return current.listing();
    }

    @Override
    public Policy policy() {
        return current.policy();
    }

    /** The current version and any problem being reported. */
    public Renewal health() {
        return new Renewal(current.version(), problem);
    }

    @Override
    public Renewal subscribe(Subscriber subscriber) {
        leases.put(subscriber.id(), new Lease(subscriber, clock.instant().plus(LEASE)));
        return health();
    }

    @Override
    public void unsubscribe(Subscriber subscriber) {
        leases.remove(subscriber.id());
    }

    /** The ids of the subscribers whose lease is current. */
    public Set<String> subscribers() {
        Instant now = clock.instant();
        leases.values().removeIf(l -> l.expires().isBefore(now));
        return Set.copyOf(leases.keySet());
    }

    /**
     * Reads the store and, if its content changed and only grew, serves it and sends a change event. Returns true if
     * the version changed.
     */
    public synchronized boolean check() {
        CatalogueCopy next;
        try {
            next = CatalogueCopy.of(address, Catalogue.tree(store));
        } catch (RuntimeException e) {
            report("refused an edit to " + store.getFileName() + ": it can't be read (" + e.getMessage()
                    + "). Still serving " + current.shortVersion() + ".");
            return false;
        }
        if (next.version().equals(current.version())) {
            report(null);
            return false;
        }
        Set<Address> missing = new LinkedHashSet<>(current.catalogue().addresses());
        missing.removeAll(next.catalogue().addresses());
        if (!missing.isEmpty()) {
            report("refused an edit to " + store.getFileName() + ": it removes "
                    + missing.stream().map(Address::toString).collect(Collectors.joining(", "))
                    + ". The catalogue is append only: withdraw a version instead of removing it. Still serving "
                    + current.shortVersion() + ".");
            return false;
        }
        List<String> changed = new ArrayList<>();
        Map<Address, Contract> after = next.catalogue().contracts();
        current.catalogue().contracts().forEach((address, contract) -> {
            if (!contract.equals(after.get(address))) {
                changed.add(address.toString());
            }
        });
        if (!changed.isEmpty()) {
            report("refused an edit to " + store.getFileName() + ": it changes or removes the contract of "
                    + String.join(", ", changed) + ". A contract is part of its version: publish a new version"
                    + " instead. Still serving " + current.shortVersion() + ".");
            return false;
        }
        String was = current.shortVersion();
        Set<Address> what = next.changedSince(current);
        current = next;
        report(null);
        LOG.log(System.Logger.Level.INFO, "catalogue changed: " + was + " -> " + next.shortVersion() + " ("
                + what.stream().map(Address::toString).collect(Collectors.joining(", ")) + "); telling "
                + subscribers().size() + " subscriber(s)");
        for (String id : subscribers()) {
            Lease l = leases.get(id);
            if (l != null) {
                events.execute(() -> {
                    try {
                        l.subscriber().changed(address, next.version(), what);
                    } catch (RuntimeException e) {
                        LOG.log(System.Logger.Level.WARNING, "couldn't tell " + id + " the catalogue changed: " + e.getMessage());
                    }
                });
            }
        }
        return true;
    }

    private void checkQuietly() {
        try {
            check();
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "checking the catalogue failed: " + e.getMessage());
        }
    }

    private void report(String p) {
        if (p != null && !p.equals(problem)) {
            LOG.log(System.Logger.Level.WARNING, p);
        } else if (p == null && problem != null) {
            LOG.log(System.Logger.Level.INFO, "catalogue store is readable again and only grows; the problem is cleared");
        }
        problem = p;
    }
}

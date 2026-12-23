package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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
 * The catalogue, served from its store (a log of changes edited by hand, {@link CatalogueLog}), in-process or inside
 * the catalogue service (spec 05). It holds the whole content and answers lookups, the listing and the policy from it.
 * It checks the store for changes ({@link #check()}, every second once {@link #start started}) and sends a change
 * event, naming the addresses that changed, to every subscriber whose lease is current.
 *
 * <p>The log is append only (section 17). An edit to the store that alters or removes an earlier change, that sets
 * again differently an aspect fixed once given (a contract, a schema's content), that edits a schema's file in place,
 * or that can't be read at all (including one whose versions break an earlier version's contract) is refused: it keeps
 * serving what it had, sends no event, and reports the problem until the store is put right.
 *
 * <p>A catalogue may also accept appends from named {@link #writers writers} (spec 05, section 37): a change written
 * at the end of the store, checked by the same rules first, and announced like any edit. None are named unless set.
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
    private volatile CatalogueLog log;
    private volatile CatalogueCopy current;
    private volatile String problem;
    private ScheduledExecutorService watcher;
    private volatile Set<String> writers = Set.of();

    /** Reads the store now; a store that can't be read fails here. */
    public FileCatalogue(Path store, Address address, Clock clock, Executor events) {
        this.store = store;
        this.address = address;
        this.clock = clock;
        this.events = events;
        this.log = CatalogueLog.read(store);
        this.current = log.fold(address);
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

    /** The current change number and any problem being reported. */
    public Renewal health() {
        return new Renewal(current.changeNumber(), problem);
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
     * Reads the store and, if changes were appended and the log's rules hold, serves the result and sends a change
     * event. Returns true if the catalogue changed.
     */
    public synchronized boolean check() {
        String file = store.getFileName().toString();
        String still = " Still serving change " + current.shortChangeNumber() + ".";
        CatalogueLog nextLog;
        CatalogueCopy next;
        try {
            nextLog = CatalogueLog.read(store);
        } catch (RuntimeException e) {
            report("refused an edit to " + file + ": it can't be read (" + e.getMessage() + ")." + still);
            return false;
        }
        List<CatalogueLog.Change> was = log.changes();
        List<CatalogueLog.Change> now = nextLog.changes();
        for (int i = 0; i < was.size(); i++) {
            if (i >= now.size()) {
                report("refused an edit to " + file + ": it removes " + (i + 1 == was.size() ? "change " + was.size()
                        : "changes " + (i + 1) + " to " + was.size()) + ". The catalogue is append only: add a change"
                        + " at the end instead." + still);
                return false;
            }
            if (!was.get(i).raw().equals(now.get(i).raw())) {
                report("refused an edit to " + file + ": change " + (i + 1) + " is not as it was. The catalogue is"
                        + " append only: add a change at the end instead of editing an earlier one." + still);
                return false;
            }
        }
        try {
            next = nextLog.fold(address);
        } catch (RuntimeException e) {
            report("refused an edit: " + e.getMessage() + "." + still);
            return false;
        }
        List<String> edited = new ArrayList<>();
        for (Catalogue.Schema s : current.catalogue().schemas()) {
            next.catalogue().schemas().stream().filter(n -> n.address().equals(s.address())).findFirst()
                    .filter(n -> !n.content().equals(s.content()))
                    .ifPresent(n -> edited.add(s.address() + " (" + s.file() + ")"));
        }
        if (!edited.isEmpty()) {
            report("refused an edit to " + file + ": the file of schema " + String.join(", ", edited) + " was changed"
                    + " in place. A schema's content is part of its version: publish a new version instead." + still);
            return false;
        }
        report(null);
        if (now.size() == was.size()) {
            return false;
        }
        String before = current.shortChangeNumber();
        Set<Address> what = nextLog.changedAfter(was.size(), next);
        log = nextLog;
        current = next;
        LOG.log(System.Logger.Level.INFO, "catalogue changed: change " + before + " -> " + next.shortChangeNumber() + " ("
                + what.stream().map(Address::toString).collect(Collectors.joining(", ")) + "); telling "
                + subscribers().size() + " subscriber(s)");
        for (String id : subscribers()) {
            Lease l = leases.get(id);
            if (l != null) {
                events.execute(() -> {
                    try {
                        l.subscriber().changed(address, next.changeNumber(), what);
                    } catch (RuntimeException e) {
                        LOG.log(System.Logger.Level.WARNING, "couldn't tell " + id + " the catalogue changed: " + e.getMessage());
                    }
                });
            }
        }
        return true;
    }

    /** Who may {@link #append append} to this catalogue. Returns this. */
    public FileCatalogue writers(Set<String> names) {
        this.writers = Set.copyOf(names);
        return this;
    }

    public Set<String> writers() {
        return writers;
    }

    /** What an {@link #append} did: added as change {@code position}, giving {@code changeNumber}, or refused, saying why. */
    public sealed interface Appended permits Added, Refused {}

    public record Added(int position, String changeNumber) implements Appended {}

    public record Refused(String reason) implements Appended {}

    private static final com.fasterxml.jackson.databind.ObjectMapper YAML_OUT = new com.fasterxml.jackson.databind.ObjectMapper(
            com.fasterxml.jackson.dataformat.yaml.YAMLFactory.builder()
                    .disable(com.fasterxml.jackson.dataformat.yaml.YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                    .enable(com.fasterxml.jackson.dataformat.yaml.YAMLGenerator.Feature.MINIMIZE_QUOTES)
                    .disable(com.fasterxml.jackson.dataformat.yaml.YAMLGenerator.Feature.SPLIT_LINES)
                    // Text that looks like a number ("2", "1.0") stays text when read back.
                    .enable(com.fasterxml.jackson.dataformat.yaml.YAMLGenerator.Feature.ALWAYS_QUOTE_NUMBERS_AS_STRINGS)
                    .build());

    /**
     * Appends a change setting {@code aspects} of {@code entry}, with an optional {@code note}, for {@code writer}:
     * written at the end of the store if the log's rules hold for it, then served and announced. Nothing is written
     * when it is refused: a writer not named, a store that is already reporting a problem, or a change the rules
     * refuse (its definition, its schemas, a contract changed).
     */
    @Override
    public synchronized Appended append(String writer, Address entry, Map<String, com.fasterxml.jackson.databind.JsonNode> aspects,
            String note) {
        if (!writers.contains(writer)) {
            return new Refused(address + " doesn't take changes from " + writer
                    + (writers.isEmpty() ? " (it takes none: it is edited by hand)" : "; only from " + new java.util.TreeSet<>(writers)));
        }
        check();
        if (problem != null) {
            return new Refused(address + " is already reporting a problem, so nothing is added until it is put right: "
                    + problem);
        }
        var change = YAML_OUT.createObjectNode().put("entry", entry.toString());
        if (note != null) {
            change.put("note", note);
        }
        aspects.forEach(change::set);
        String text;
        String item;
        try {
            text = java.nio.file.Files.readString(store);
            item = YAML_OUT.writeValueAsString(YAML_OUT.createArrayNode().add(change)).lines()
                    .map(l -> "  " + l).collect(Collectors.joining("\n", "\n", "\n"));
        } catch (java.io.IOException e) {
            return new Refused("cannot read " + store.getFileName() + ": " + e.getMessage());
        }
        String join = text.endsWith("\n") ? "" : "\n";
        try {
            CatalogueLog.parse(text + join + item, store.toAbsolutePath().getParent(), store.toString()).fold(address);
        } catch (RuntimeException e) {
            return new Refused("the change is refused: " + e.getMessage());
        }
        try {
            java.nio.file.Files.writeString(store, join + item, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            return new Refused("cannot write " + store.getFileName() + ": " + e.getMessage());
        }
        check();
        return new Added(log.changes().size(), current.changeNumber());
    }

    /** The log as of now. */
    public CatalogueLog log() {
        return log;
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
            LOG.log(System.Logger.Level.INFO, "catalogue store is readable again and only appended to; the problem is cleared");
        }
        problem = p;
    }
}

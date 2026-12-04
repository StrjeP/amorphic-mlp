package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * A reader's copy of the catalogue (spec 05, section 6). It reads the catalogue when it starts and keeps the copy,
 * so asking for the catalogue never goes over the network. It reads again only when:
 *
 * <ul>
 *   <li>a change event names a version it doesn't have ({@link #changed}), or
 *   <li>renewing its lease ({@link #renew}, every few seconds once {@link #startRenewing started}) shows a new
 *       version, which puts right a lost event or a catalogue that restarted and forgot its subscribers.
 * </ul>
 *
 * <p>If the catalogue can't be reached, it carries on with its copy and marks it stale. A read either replaces the
 * whole copy or leaves it as it was.
 *
 * <p>Where the catalogue is can change ({@link #prepare} then {@link #commit}): a new place is read first, so a
 * routing table that names a catalogue that doesn't answer can be refused before anything changes.
 */
public final class CatalogueCache implements Subscriber, AutoCloseable {

    private static final System.Logger LOG = System.getLogger(CatalogueCache.class.getName());

    /** How often the lease is renewed. Well inside {@link FileCatalogue#LEASE}. */
    public static final Duration RENEW_EVERY = Duration.ofSeconds(5);

    /**
     * What a reader can say about its copy. {@code confirmed} is when the catalogue last confirmed the version;
     * {@code staleSince} is set while it can't be reached, with {@code error} saying why. {@code problem} is what the
     * catalogue itself is reporting (a refused edit), or null.
     */
    public record Status(Address address, String version, String where, boolean stale, Instant confirmed,
            Instant staleSince, String problem, String error) {

        public String shortVersion() {
            return CatalogueCopy.shorten(version);
        }
    }

    /** A place read but not yet in use: the copy it gave, to check a routing table against. */
    public record Prepared(CatalogueSource source, CatalogueCopy copy) {
        public Catalogue catalogue() {
            return copy.catalogue();
        }
    }

    private record State(CatalogueSource source, CatalogueCopy copy, Instant confirmed, Instant staleSince,
            String problem, String error) {}

    private final String id;
    private final Clock clock;
    private volatile State state;
    private ScheduledExecutorService renewer;

    /**
     * Reads {@code source} now (a catalogue that can't be read fails here) and subscribes.
     *
     * @param id this reader's subscriber id: for a remote catalogue, the URL change events are posted to
     */
    public CatalogueCache(String id, CatalogueSource source, Clock clock) {
        this.id = id;
        this.clock = clock;
        CatalogueCopy copy = source.read();
        this.state = new State(source, copy, clock.instant(), null, null, null);
        renew();
    }

    @Override
    public String id() {
        return id;
    }

    /** The catalogue as this reader has it. Never goes over the network. */
    public Catalogue catalogue() {
        return state.copy().catalogue();
    }

    public CatalogueCopy copy() {
        return state.copy();
    }

    public CatalogueSource source() {
        return state.source();
    }

    public Status status() {
        State s = state;
        return new Status(s.copy().address(), s.copy().version(), s.source().describe(), s.staleSince() != null,
                s.confirmed(), s.staleSince(), s.problem(), s.error());
    }

    /**
     * Reads the catalogue from {@code source}, without using it yet. If it is where the catalogue already is, the
     * current source is kept, so a change event isn't missed.
     *
     * @throws CatalogueUnavailableException if it can't be read
     */
    public Prepared prepare(CatalogueSource source) {
        CatalogueSource current = state.source();
        CatalogueSource use = same(current, source) ? current : source;
        return new Prepared(use, use.read());
    }

    /** Uses a prepared place: its copy becomes this reader's, and the subscription moves there if it moved. */
    public synchronized void commit(Prepared p) {
        CatalogueSource was = state.source();
        state = new State(p.source(), p.copy(), clock.instant(), null, null, null);
        if (was != p.source()) {
            was.unsubscribe(this);
            LOG.log(System.Logger.Level.INFO, "catalogue now " + p.source().describe() + ", at "
                    + p.copy().shortVersion());
        }
        renew();
    }

    @Override
    public void changed(Address catalogue, String version) {
        State s = state;
        if (catalogue.equals(s.copy().address()) && !version.equals(s.copy().version())) {
            refresh();
        }
    }

    /** Renews the lease; reads again if the catalogue's version isn't the one this reader has. */
    public synchronized void renew() {
        State s = state;
        try {
            Renewal r = s.source().subscribe(this);
            CatalogueCopy copy = r.version().equals(s.copy().version()) ? s.copy() : s.source().read();
            if (copy != s.copy()) {
                LOG.log(System.Logger.Level.INFO, "catalogue copy brought up to date on renewal: "
                        + s.copy().shortVersion() + " -> " + copy.shortVersion());
            }
            state = new State(s.source(), copy, clock.instant(), null, r.problem(), null);
        } catch (RuntimeException e) {
            stale(s, e);
        }
    }

    /** Reads the catalogue again, now. */
    public synchronized void refresh() {
        State s = state;
        try {
            CatalogueCopy copy = s.source().read();
            if (!copy.version().equals(s.copy().version())) {
                LOG.log(System.Logger.Level.INFO, "catalogue copy updated on a change event: "
                        + s.copy().shortVersion() + " -> " + copy.shortVersion());
            }
            state = new State(s.source(), copy, clock.instant(), null, s.problem(), null);
        } catch (RuntimeException e) {
            stale(s, e);
        }
    }

    /** Renews every {@code every} from now on. */
    public synchronized CatalogueCache startRenewing(Duration every) {
        if (renewer == null) {
            renewer = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "catalogue-renewer");
                t.setDaemon(true);
                return t;
            });
            renewer.scheduleWithFixedDelay(this::renew, every.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS);
        }
        return this;
    }

    @Override
    public synchronized void close() {
        if (renewer != null) {
            renewer.shutdownNow();
            renewer = null;
        }
        state.source().unsubscribe(this);
    }

    private void stale(State s, RuntimeException e) {
        if (s.staleSince() == null) {
            LOG.log(System.Logger.Level.WARNING, "catalogue can't be reached (" + e.getMessage()
                    + "); carrying on with " + s.copy().shortVersion());
        }
        state = new State(s.source(), s.copy(), s.confirmed(), s.staleSince() == null ? clock.instant()
                : s.staleSince(), s.problem(), e.getMessage());
    }

    private static boolean same(CatalogueSource a, CatalogueSource b) {
        return a == b || (a.address().equals(b.address()) && a.describe().equals(b.describe()));
    }
}

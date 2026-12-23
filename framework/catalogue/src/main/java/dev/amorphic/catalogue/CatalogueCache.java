package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * A reader's cache of the catalogue's answers (spec 05, section 12). It keeps the answers it was given, keyed by what
 * it asked, plus the listing and the policy, and asks the catalogue only for what it doesn't hold or no longer holds
 * as current:
 *
 * <ul>
 *   <li>a change event marks every answer whose request matches an address the event names (and the listing and the
 *       policy), so they are asked again the next time they are wanted ({@link #changed});
 *   <li>renewing its lease ({@link #renew}, every few seconds once {@link #startRenewing started}) says the catalogue's
 *       change number; if it isn't the last one heard of, the cache doesn't know what changed, so it marks everything.
 * </ul>
 *
 * <p>If the catalogue can't be reached, an answer the cache holds is served as it was and the cache is stale; a lookup
 * it has never been given fails. Each answer is whole and stamped with the change number of the catalogue it came from.
 *
 * <p>Where the catalogue is can change ({@link #prepare} then {@link #commit}): a new place is asked for its policy and
 * listing first, so a routing table that names a catalogue that doesn't answer can be refused before anything changes.
 *
 * <p>An answer may refer the reader to other catalogues (spec 05, pass 5). The cache follows: it finds each by name
 * ({@link Catalogues}), asks it the same thing, follows its referrals in turn (never asking a catalogue twice), and keeps
 * the joined answer. It subscribes to every catalogue it has read from, and an event from any of them marks the
 * answers it touches. A referred catalogue it can't find or reach leaves the answer as the others gave it, with a
 * warning.
 */
public final class CatalogueCache implements Subscriber, Lookups, AutoCloseable {

    private static final System.Logger LOG = System.getLogger(CatalogueCache.class.getName());

    /** How often the lease is renewed. Well inside {@link FileCatalogue#LEASE}. */
    public static final Duration RENEW_EVERY = Duration.ofSeconds(5);

    /**
     * What a reader can say about its cache. {@code changeNumber} is the latest it has heard of;
     * {@code confirmed} is when the catalogue last answered; {@code staleSince} is set while it can't be reached, with
     * {@code error} saying why. {@code problem} is what the catalogue itself is reporting (a refused edit), or null.
     * {@code answers} is how many answers the cache holds. {@code others} are the catalogues it has been referred to.
     */
    public record Status(Address address, String changeNumber, String where, boolean stale, Instant confirmed,
            Instant staleSince, String problem, String error, int answers, List<Other> others) {

        public Status {
            others = others == null ? List.of() : List.copyOf(others);
        }

        public String shortChangeNumber() {
            return CatalogueCopy.shorten(changeNumber);
        }
    }

    /**
     * A place asked but not yet in use: its policy and listing, and lookups that go to it directly, to check a routing
     * table against.
     */
    public record Prepared(CatalogueSource source, Policy policy, CatalogueCopy listing) implements Lookups {
        @Override
        public Answer lookup(Lookup lookup) {
            return source.lookup(lookup);
        }
    }

    /** A catalogue the cache was referred to: its name, the latest change number heard of, where it is, and whether it can be reached. */
    public record Other(Address address, String changeNumber, String where, boolean stale) {}

    private record Followed(CatalogueSource source, String changeNumber, String error) {}

    private static final String LISTING = "listing";
    private static final String POLICY = "policy";

    /** An answer held, and whether it is still current. */
    private record Held(Object answer, boolean current) {}

    private record State(CatalogueSource source, String changeNumber, Instant confirmed, Instant staleSince,
            String problem, String error) {}

    private final String id;
    private final Clock clock;
    private final Catalogues catalogues;
    private final Map<Address, Followed> others = new ConcurrentHashMap<>();
    private final Map<Object, Held> held = new ConcurrentHashMap<>();
    private volatile State state;
    private ScheduledExecutorService renewer;

    /**
     * Asks {@code source} for its policy and listing now (a catalogue that doesn't answer fails here) and subscribes.
     *
     * @param id this reader's subscriber id: for a remote catalogue, the URL change events are posted to
     */
    public CatalogueCache(String id, CatalogueSource source, Clock clock) {
        this(id, source, Catalogues.none(), clock);
    }

    /** As {@link #CatalogueCache(String, CatalogueSource, Clock)}, finding referred catalogues in {@code catalogues}. */
    public CatalogueCache(String id, CatalogueSource source, Catalogues catalogues, Clock clock) {
        this.id = id;
        this.clock = clock;
        this.catalogues = catalogues;
        Prepared p = ask(source);
        this.state = new State(source, p.listing().changeNumber(), clock.instant(), null, null, null);
        keep(p);
        renew();
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Answer lookup(Lookup lookup) {
        return get(lookup, () -> follow(state.source().lookup(lookup)), Answer::changeNumber);
    }

    @Override
    public CatalogueCopy listing() {
        return get(LISTING, () -> follow(state.source().listing()), CatalogueCopy::changeNumber);
    }

    @Override
    public Policy policy() {
        return get(POLICY, () -> state.source().policy(), Policy::changeNumber);
    }

    public CatalogueSource source() {
        return state.source();
    }

    public Status status() {
        State s = state;
        List<Other> o = new ArrayList<>();
        others.forEach((name, f) -> o.add(new Other(name, f.changeNumber(), f.source().describe(), f.error() != null)));
        return new Status(s.source().address(), s.changeNumber(), s.source().describe(), s.staleSince() != null,
                s.confirmed(), s.staleSince(), s.problem(), s.error(), held.size(), o);
    }

    /**
     * Asks {@code source} for its policy and listing, without using it yet. If it is where the catalogue already is,
     * the current source is kept, so a change event isn't missed.
     *
     * @throws CatalogueUnavailableException if it doesn't answer
     */
    public Prepared prepare(CatalogueSource source) {
        CatalogueSource current = state.source();
        return ask(same(current, source) ? current : source);
    }

    /**
     * Uses a prepared place: the cache forgets every answer from the old place, keeps the new place's policy and
     * listing, asks it again each lookup it held (so what was working keeps working if the new place later can't be
     * reached), and subscribes.
     */
    public synchronized void commit(Prepared p) {
        CatalogueSource was = state.source();
        java.util.List<Lookup> asked = held.keySet().stream().filter(Lookup.class::isInstance).map(Lookup.class::cast)
                .toList();
        state = new State(p.source(), p.listing().changeNumber(), clock.instant(), null, null, null);
        held.clear();
        keep(p);
        for (Lookup l : asked) {
            try {
                held.put(l, new Held(follow(p.source().lookup(l)), true));
            } catch (CatalogueUnavailableException e) {
                // Asked again when next wanted.
            }
        }
        if (was != p.source()) {
            was.unsubscribe(this);
            LOG.log(System.Logger.Level.INFO, "catalogue now " + p.source().describe() + ", at "
                    + p.listing().shortChangeNumber());
        }
        renew();
    }

    @Override
    public synchronized void changed(Address catalogue, String changeNumber, Set<Address> changed) {
        State s = state;
        Followed other = others.get(catalogue);
        if (!catalogue.equals(s.source().address()) && other != null) {
            if (!changeNumber.equals(other.changeNumber())) {
                int marked = mark(changed);
                others.put(catalogue, new Followed(other.source(), changeNumber, other.error()));
                LOG.log(System.Logger.Level.INFO, catalogue + " changed: " + other.changeNumber() + " -> " + changeNumber + "; "
                        + marked + " answer(s) to ask again");
            }
            return;
        }
        if (!catalogue.equals(s.source().address()) || changeNumber.equals(s.changeNumber())) {
            return;
        }
        int marked = mark(changed);
        state = new State(s.source(), changeNumber, s.confirmed(), s.staleSince(), s.problem(), s.error());
        LOG.log(System.Logger.Level.INFO, "catalogue changed: " + CatalogueCopy.shorten(s.changeNumber()) + " -> "
                + CatalogueCopy.shorten(changeNumber) + "; " + marked + " answer(s) to ask again");
    }

    /** Renews the lease; if the catalogue's change number isn't the last one heard of, marks every answer. */
    public synchronized void renew() {
        State s = state;
        try {
            Renewal r = s.source().subscribe(this);
            if (!r.changeNumber().equals(s.changeNumber())) {
                int marked = mark(null);
                LOG.log(System.Logger.Level.INFO, "the catalogue on renewal is at change " + CatalogueCopy.shorten(r.changeNumber())
                        + ", not " + CatalogueCopy.shorten(s.changeNumber()) + "; " + marked + " answer(s) to ask again");
            }
            state = new State(s.source(), r.changeNumber(), clock.instant(), null, r.problem(), null);
        } catch (RuntimeException e) {
            stale(e);
        }
        others.forEach((name, f) -> {
            try {
                Renewal r = f.source().subscribe(this);
                heard(name, f.source(), r.changeNumber());
            } catch (RuntimeException e) {
                others.put(name, new Followed(f.source(), f.changeNumber(), e.getMessage()));
            }
        });
    }

    /** Marks every answer, so each is asked again the next time it is wanted. */
    public synchronized void refresh() {
        mark(null);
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
        others.values().forEach(f -> f.source().unsubscribe(this));
    }

    private static Prepared ask(CatalogueSource source) {
        return new Prepared(source, source.policy(), source.listing());
    }

    private void keep(Prepared p) {
        held.put(LISTING, new Held(follow(p.listing()), true));
        held.put(POLICY, new Held(p.policy(), true));
    }

    /**
     * The answer held for {@code key} if it is current; otherwise asks, keeps and returns the answer. If the catalogue
     * can't be reached, an answer held is returned as it was and the cache is stale.
     */
    @SuppressWarnings("unchecked")
    private <T> T get(Object key, Supplier<T> ask, java.util.function.Function<T, String> changeNumber) {
        Held h = held.get(key);
        if (h != null && h.current()) {
            return (T) h.answer();
        }
        T answer;
        try {
            answer = ask.get();
        } catch (CatalogueUnavailableException e) {
            stale(e);
            if (h != null) {
                return (T) h.answer();
            }
            throw e;
        }
        answered(key, answer, changeNumber.apply(answer));
        return answer;
    }

    /**
     * Keeps a new answer. One at a change number not yet heard of means the catalogue changed without this cache being
     * told: everything else held is marked, since the cache doesn't know what changed.
     */
    private synchronized void answered(Object key, Object answer, String changeNumber) {
        State s = state;
        if (!changeNumber.equals(s.changeNumber())) {
            mark(null);
            LOG.log(System.Logger.Level.INFO, "an answer came at catalogue change " + CatalogueCopy.shorten(changeNumber)
                    + ", not " + CatalogueCopy.shorten(s.changeNumber()) + "; everything else held is to be asked again");
        }
        held.put(key, new Held(answer, true));
        state = new State(s.source(), changeNumber, clock.instant(), null, s.problem(), null);
    }

    /** Marks the answers {@code changed} touches (every answer, when it is null); returns how many. */
    private int mark(Set<Address> changed) {
        int marked = 0;
        for (Map.Entry<Object, Held> e : held.entrySet()) {
            if (e.getValue().current() && touches(e.getKey(), changed)) {
                e.setValue(new Held(e.getValue().answer(), false));
                marked++;
            }
        }
        return marked;
    }

    private static boolean touches(Object key, Set<Address> changed) {
        if (changed == null || !(key instanceof Lookup l)) {
            return true;
        }
        return changed.stream().anyMatch(a -> l.address().matches(a));
    }

    /** {@code first} joined with the answers of the catalogues it refers to, and theirs in turn. */
    private Answer follow(Answer first) {
        if (first.referrals().isEmpty()) {
            return first;
        }
        List<Answer> got = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        walk(first.catalogue(), first.referrals(), source -> {
            Answer a = source.lookup(first.asked());
            got.add(a);
            return new Step(a.changeNumber(), a.referrals());
        }, missing);
        return first.joined(got, missing);
    }

    /** {@code first} joined with copies of the catalogues it refers to, and theirs in turn. */
    private CatalogueCopy follow(CatalogueCopy first) {
        if (first.referrals().isEmpty()) {
            return first;
        }
        List<CatalogueCopy> got = new ArrayList<>();
        walk(first.address(), first.referrals(), source -> {
            CatalogueCopy c = source.listing();
            got.add(c);
            return new Step(c.changeNumber(), c.referrals());
        }, new ArrayList<>());
        return first.joined(got);
    }

    private record Step(String changeNumber, List<Address> referrals) {}

    /** Asks each catalogue referred to, once, following their referrals; notes in {@code missing} what can't be asked. */
    private void walk(Address from, List<Address> referrals, java.util.function.Function<CatalogueSource, Step> ask,
            List<String> missing) {
        Set<Address> seen = new HashSet<>(List.of(from, state.source().address()));
        Deque<Address> todo = new ArrayDeque<>(referrals);
        while (!todo.isEmpty()) {
            Address name = todo.poll();
            if (!seen.add(name)) {
                continue;
            }
            Optional<CatalogueSource> source = find(name);
            if (source.isEmpty()) {
                missing.add("referred to " + name + ", which this reader doesn't know how to reach; answered without it");
                continue;
            }
            try {
                Step step = ask.apply(source.get());
                heard(name, source.get(), step.changeNumber());
                todo.addAll(step.referrals());
            } catch (CatalogueUnavailableException e) {
                Followed f = others.get(name);
                others.put(name, new Followed(source.get(), f == null ? null : f.changeNumber(), e.getMessage()));
                missing.add("referred to " + name + ", which can't be reached (" + e.getMessage()
                        + "); answered without it");
            }
        }
    }

    /** The catalogue named {@code name}: one already followed, or one the reader knows of, subscribed to now. */
    private Optional<CatalogueSource> find(Address name) {
        Followed f = others.get(name);
        if (f != null) {
            return Optional.of(f.source());
        }
        Optional<CatalogueSource> found = catalogues.find(name);
        found.ifPresent(source -> {
            String changeNumber = null;
            String error = null;
            try {
                changeNumber = source.subscribe(this).changeNumber();
            } catch (RuntimeException e) {
                error = e.getMessage();
            }
            others.putIfAbsent(name, new Followed(source, changeNumber, error));
        });
        return found;
    }

    /** Notes {@code changeNumber} of a referred catalogue; one not heard of before means it changed unannounced. */
    private synchronized void heard(Address name, CatalogueSource source, String changeNumber) {
        Followed f = others.get(name);
        if (f != null && f.changeNumber() != null && !f.changeNumber().equals(changeNumber)) {
            int marked = mark(null);
            LOG.log(System.Logger.Level.INFO, name + " is at change " + changeNumber + ", not " + f.changeNumber() + "; "
                    + marked + " answer(s) to ask again");
        }
        others.put(name, new Followed(source, changeNumber, null));
    }

    private synchronized void stale(RuntimeException e) {
        State s = state;
        if (s.staleSince() == null) {
            LOG.log(System.Logger.Level.WARNING, "catalogue can't be reached (" + e.getMessage()
                    + "); carrying on with the answers held, at " + CatalogueCopy.shorten(s.changeNumber()));
        }
        state = new State(s.source(), s.changeNumber(), s.confirmed(), s.staleSince() == null ? clock.instant()
                : s.staleSince(), s.problem(), e.getMessage());
    }

    private static boolean same(CatalogueSource a, CatalogueSource b) {
        return a == b || (a.address().equals(b.address()) && a.describe().equals(b.describe()));
    }
}

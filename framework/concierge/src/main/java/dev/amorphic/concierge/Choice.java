package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.Places;
import dev.amorphic.catalogue.RecipesOfParts;
import dev.amorphic.concierge.Answer.Reason;
import dev.amorphic.concierge.Answer.RuledOut;
import dev.amorphic.inventory.Http;
import dev.amorphic.inventory.InventorySnapshot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * One choice (spec 07, section 4): every version by that name either is left, with where it would be used, or is
 * ruled out for the first reason that applies. Of those left, the one serving now is the best, and otherwise the highest.
 * Only then is it chosen which instance of that version, if it has several.
 */
final class Choice {

    private static final String SERVE = "serve";

    /**
     * One way a version is reached, and the parts it plays there in the address table. {@code where} is its web address, or
     * null inside the program. {@code another} is for one that plays no part there, and was declared as another instance of a
     * version that does its work elsewhere.
     */
    private record Reached(String where, String instance, Set<String> roles, Another another) {
        /** Whether the table names it there. */
        boolean named() {
            return roles.contains(SERVE);
        }

        /** Whether it is the version serving now, there or at another instance. */
        boolean serves() {
            return named() || another == Another.OF_ONE_SERVING;
        }
    }

    private enum Another { NO, OF_ONE_SERVING, OF_ONE_THAT_SERVED }

    /** {@code serves} is for the version, wherever the caller is sent. */
    private record Left(Catalogue.Version version, Reached at, boolean serves) {}

    private static final Comparator<Left> BEST_FIRST = Comparator.comparing((Left l) -> !l.serves())
            .thenComparing(l -> l.version().isWithdrawn())
            .thenComparing(l -> l.version().address().version().orElseThrow(), Comparator.reverseOrder())
            .thenComparing(l -> l.version().address().toString());

    private final Request request;
    private final Catalogue known;
    private final RecipesOfParts recipes;
    private final InventorySnapshot running;
    private final History history;
    private final Nearby nearby;
    /** Where the caller is; empty if it didn't say, or if nobody knows. */
    private Set<Address> caller = Set.of();

    Choice(Request request, Catalogue known, Places places, RecipesOfParts recipes, InventorySnapshot running,
            History history) {
        this.request = request;
        this.known = known;
        this.recipes = recipes;
        this.running = running;
        this.history = history;
        this.nearby = new Nearby(places, running.whereabouts());
    }

    Answer make() {
        if (request.only() != null) {
            Optional<String> unheardOf = nearby.unheardOf(request.only());
            if (unheardOf.isPresent()) {
                return new Answer.NoMatch(request, unheardOf.get(), List.of(), running.observedAt(), List.of());
            }
        }
        List<String> warnings = new ArrayList<>();
        if (request.near() != null) {
            Optional<String> why = whereTheCallerIs();
            why.ifPresent(w -> warnings.add("nobody can say which is the nearest: " + w));
        }
        List<Left> left = new ArrayList<>();
        List<Left> behindAFront = new ArrayList<>();
        List<RuledOut> out = new ArrayList<>();
        for (Catalogue.Version v : known.versions(request.wanted().name())) {
            if (!v.address().kind().equals(request.wanted().kind())) {
                continue;
            }
            List<Reached> reached = reached(v.address());
            Optional<RuledOut> no = ruledOut(v, reached);
            if (no.isPresent()) {
                out.add(no.get());
                continue;
            }
            List<Reached> usable = reached.stream().filter(p -> trusted(v.address(), p))
                    .sorted(Comparator.comparing((Reached p) -> !p.named()).thenComparing(p -> p.where() == null ? "" : p.where()))
                    .toList();
            if (request.only() != null) {
                List<Reached> there = usable.stream().filter(p -> nearby.of(p.instance()).contains(request.only())).toList();
                if (there.isEmpty()) {
                    out.add(somewhereElse(v, usable));
                    continue;
                }
                usable = there;
            }
            List<Reached> asWanted = usable.stream().filter(p -> suits(v, p)).toList();
            if (!asWanted.isEmpty()) {
                left.add(new Left(v, nearest(asWanted), asWanted.stream().anyMatch(Reached::serves)));
                continue;
            }
            out.add(askedAnotherWay(v, usable));
            // Nobody should build something new on a version that was withdrawn, or that nobody knows how to call.
            usable.stream().filter(p -> !v.isWithdrawn() && (p.where() == null || v.access() != null)).findFirst()
                    .ifPresent(p -> behindAFront.add(new Left(v, p, p.serves())));
        }
        if (left.isEmpty()) {
            return new Answer.NoMatch(request, out.isEmpty() ? "the catalogue has nothing called " + name()
                    : "nothing that can be used now meets " + request.inWords(), out,
                    behindAFront.stream().sorted(BEST_FIRST).flatMap(l -> suggestions(l).stream()).toList(), running.observedAt(), warnings);
        }
        left.sort(BEST_FIRST);
        Left best = left.getFirst();
        String better = best.serves() ? "is the one serving now" : "was preferred";
        left.stream().skip(1).forEach(l -> out.add(new RuledOut(l.version().address(), Reason.ANOTHER_IS_BETTER, List.of(),
                "would do too, but " + best.version().address() + " " + better)));
        if (best.version().isWithdrawn()) {
            warnings.add(best.version().address() + " was withdrawn: " + best.version().withdrawn());
        }
        return new Answer.Directions(request, best.version().address(), best.at().instance(), best.at().where(),
                access(best.version()), best.at().where() == null ? List.of() : best.version().everyWay(),
                why(best, left.size()) + howNear(best.at()), out, running.observedAt(), warnings);
    }

    private static String why(Left best, int left) {
        if (best.serves()) {
            return "it is the one serving now";
        }
        return left == 1 ? "it is the only one running that meets the request"
                : "it is the highest version running that meets the request";
    }

    /** Finds out where the caller is, or says why nobody can. */
    private Optional<String> whereTheCallerIs() {
        Address near = request.near();
        if (!Instance.KIND.equals(near.kind())) {
            Optional<String> unheardOf = nearby.unheardOf(near);
            if (unheardOf.isPresent()) {
                return unheardOf;
            }
        }
        caller = nearby.around(near);
        return caller.isEmpty() ? Optional.of("nobody knows where " + near + " is") : Optional.empty();
    }

    /**
     * The nearest of {@code all}, which are in the order they would be chosen without it. One is nearer than another if it
     * shares every place that the other shares with the caller, and more. If neither is, the order decides.
     */
    private Reached nearest(List<Reached> all) {
        List<Set<Address>> shared = all.stream().map(p -> nearby.shared(nearby.of(p.instance()), caller)).toList();
        for (int i = 0; i < all.size(); i++) {
            Set<Address> mine = shared.get(i);
            if (shared.stream().noneMatch(s -> s.size() > mine.size() && s.containsAll(mine))) {
                return all.get(i);
            }
        }
        throw new IllegalStateException("one of them is always the nearest");
    }

    /** How near the chosen one is, in words, to put after why; empty if the caller didn't ask, or can't be told. */
    private String howNear(Reached at) {
        if (caller.isEmpty()) {
            return "";
        }
        Set<Address> there = nearby.of(at.instance());
        return nearby.smallest(nearby.shared(there, caller)).map(p -> ", and it is near, in " + p)
                .orElse(there.isEmpty() ? ", though nobody knows where it is" : ", though it isn't near");
    }

    private RuledOut somewhereElse(Catalogue.Version v, List<Reached> usable) {
        boolean maybe = usable.stream().anyMatch(p -> nearby.mayBeIn(p.instance(), request.only()));
        return new RuledOut(v.address(), Reason.SOMEWHERE_ELSE, List.of(request.only().toString()),
                (usable.stream().anyMatch(Reached::serves) ? "is the one serving now, but " : "would do, but ")
                        + (maybe ? "nobody knows whether it is in " : "isn't in ") + request.only());
    }

    /** Whether the caller can ask for {@code v} there in the way it said. Nobody can ask across the network for one inside. */
    private boolean suits(Catalogue.Version v, Reached at) {
        return request.speaks() == null || at.where() != null
                && v.everyWay().stream().anyMatch(w -> w.speaks().equals(request.speaks()));
    }

    /** How the caller is to call {@code v}: the way it said, or the usual one. */
    private Catalogue.Access access(Catalogue.Version v) {
        return request.speaks() == null ? v.access()
                : v.everyWay().stream().filter(w -> w.speaks().equals(request.speaks())).findFirst().orElseThrow();
    }

    private RuledOut askedAnotherWay(Catalogue.Version v, List<Reached> usable) {
        String how = usable.stream().allMatch(p -> p.where() == null) ? "runs only inside the program"
                : v.access() == null ? "the catalogue doesn't say how to call it"
                : "can only be asked " + Request.asked(v.access().speaks());
        return new RuledOut(v.address(), Reason.ASKED_ANOTHER_WAY, List.of(request.speaks()),
                (usable.stream().anyMatch(Reached::serves) ? "is the one serving now, but " : "would do, but ") + how);
    }

    /** What could be put together with {@code l}: by each recipe there is for it, or else what somebody would have to write. */
    private List<Answer.Suggestion> suggestions(Left l) {
        Address worker = l.version().address();
        // A recipe has an instance of its own inside, so it doesn't matter where this one is.
        List<Answer.Suggestion> made = recipes.inFrontOf(worker, request.speaks(), request.caller()).stream()
                .map(r -> new Answer.Suggestion(worker, null, request.speaks(), null, r.recipe(), r.ready())).toList();
        return !made.isEmpty() ? made : List.of(new Answer.Suggestion(worker, l.at().where(), request.speaks(),
                l.at().where() == null ? null : l.version().access().speaks()));
    }

    private String name() {
        return "pkg:" + request.wanted().kind() + "/" + request.wanted().name();
    }

    /** The first reason not to use {@code v}, or empty if it may be used. */
    private Optional<RuledOut> ruledOut(Catalogue.Version v, List<Reached> reached) {
        Address a = v.address();
        if (!request.wanted().matches(a)) {
            return Optional.of(somethingElse(a, reached.stream().anyMatch(Reached::serves)));
        }
        if (!v.visibility().allows(request.caller(), Visibility.Use.SERVE)) {
            return no(a, Reason.NOT_FOR_THIS_CALLER, "is marked '" + v.visibility() + "', and "
                    + (request.caller() == null ? "the caller didn't say who they are"
                            : request.caller() + " is asking"));
        }
        if (v.isPlanned()) {
            return no(a, Reason.PLANNED, "isn't built yet: " + v.planned());
        }
        if (v.isWithdrawn() && !request.wanted().isPinned()) {
            return no(a, Reason.WITHDRAWN, "was withdrawn: " + v.withdrawn());
        }
        if (reached.isEmpty()) {
            return no(a, Reason.NOT_RUNNING, notRunning(a));
        }
        if (reached.stream().noneMatch(p -> trusted(a, p))) {
            List<String> roles = reached.stream().flatMap(p -> p.roles().stream()).distinct().sorted().toList();
            return no(a, Reason.NEVER_SERVED, roles.isEmpty() ? "is running, but has never been put into use"
                    : "is on trial, as the " + String.join(" and the ", roles));
        }
        return Optional.empty();
    }

    private static Optional<RuledOut> no(Address a, Reason reason, String why) {
        return Optional.of(new RuledOut(a, reason, List.of(), why));
    }

    /** Which parts of the request {@code a} doesn't meet: all of them, so it can be seen what is missing. */
    private RuledOut somethingElse(Address a, boolean serves) {
        List<String> failed = new ArrayList<>();
        List<String> words = new ArrayList<>();
        Address wanted = request.wanted();
        wanted.version().filter(w -> !a.version().equals(Optional.of(w))).ifPresent(w -> {
            failed.add("@" + w);
            words.add("isn't version " + w);
        });
        wanted.range().filter(r -> a.version().filter(r::contains).isEmpty()).ifPresent(r -> {
            failed.add("@" + r);
            words.add("isn't one of " + r);
        });
        wanted.qualifiers().forEach((key, value) -> {
            String has = a.qualifiers().get(key);
            if (!value.equals(has)) {
                failed.add(key + "=" + value);
                words.add(has == null ? "doesn't say what its " + key + " is" : "has " + key + "=" + has + ", not " + value);
            }
        });
        return new RuledOut(a, Reason.ASKED_FOR_SOMETHING_ELSE, failed,
                (serves ? "is the one serving now, but " : "") + String.join(", and ", words));
    }

    /** Whether it may be used there: it serves there now, or it has before. */
    private boolean trusted(Address version, Reached at) {
        return at.serves() || at.another() == Another.OF_ONE_THAT_SERVED || history.served(version, at.where());
    }

    /** Everywhere {@code version} can be used now: where it answers as itself, and inside the program. */
    private List<Reached> reached(Address version) {
        List<Reached> reached = new ArrayList<>();
        for (InventorySnapshot.Standing s : running.standings()) {
            if (s.usable() && is(s.version(), version)) {
                Set<String> roles = roles(version, s.where());
                reached.add(new Reached(s.where(), s.instance(), roles, roles.isEmpty() ? another(version, s) : Another.NO));
            }
        }
        Set<String> inside = roles(version, null);
        // What the program always holds needs no line in the table.
        if (running.catalogue().stream().anyMatch(e -> e.runningAs() != null && is(e.address(), version))) {
            inside.add(SERVE);
        }
        if (!inside.isEmpty()) {
            reached.add(new Reached(null, null, inside, Another.NO));
        }
        return reached;
    }

    /**
     * Whether what answers at {@code s} is another instance of a version that is reached elsewhere across the network, where
     * it serves or has served. It was the version that was approved, and an instance of it was declared here on purpose. One
     * that nobody declared doesn't count, and nor does one that has a part to play here, such as on trial.
     */
    private Another another(Address version, InventorySnapshot.Standing s) {
        if (running.declared().stream().noneMatch(d -> d.where() != null && is(d.version(), version)
                && Http.base(d.where()).equals(s.where()) && same(d.instance(), s.instance()))) {
            return Another.NO;
        }
        if (running.placements().stream().anyMatch(p -> SERVE.equals(p.role()) && p.url() != null
                && !"local".equals(p.bindingType()) && is(p.address(), version))) {
            return Another.OF_ONE_SERVING;
        }
        return java.util.stream.Stream.concat(running.standings().stream().filter(o -> is(o.version(), version))
                        .map(InventorySnapshot.Standing::where), running.declared().stream()
                        .filter(d -> d.where() != null && is(d.version(), version)).map(d -> Http.base(d.where())))
                .anyMatch(where -> history.served(version, where)) ? Another.OF_ONE_THAT_SERVED : Another.NO;
    }

    /** Whether {@code said}, which is whatever a service called itself, is {@code declared}. */
    private static boolean same(String declared, String said) {
        try {
            return Instance.same(declared, said);
        } catch (AddressException e) {
            return false;
        }
    }

    private Set<String> roles(Address version, String where) {
        Set<String> roles = new LinkedHashSet<>();
        for (InventorySnapshot.Placement p : running.placements()) {
            String at = "local".equals(p.bindingType()) || p.url() == null ? null : Http.base(p.url());
            if (is(p.address(), version) && Objects.equals(at, where)) {
                roles.add(p.role());
            }
        }
        return roles;
    }

    private static boolean is(String written, Address version) {
        try {
            return Address.parse(written).equals(version);
        } catch (AddressException e) {
            // The inventory has already reported a bad address in the table.
            return false;
        }
    }

    /** Why it isn't there, as far as the inventory knows. */
    private String notRunning(Address version) {
        return running.standings().stream().filter(s -> is(s.version(), version))
                .max(Comparator.comparing(InventorySnapshot.Standing::since))
                .map(s -> "isn't running: " + switch (s.state()) {
                    case EXPECTED -> "it is still being deployed";
                    case CONFIRMED -> "it didn't answer just now";
                    case LOST -> "it has stopped answering";
                    case FAILED, ENDED -> s.why();
                }).orElse("isn't running");
    }
}

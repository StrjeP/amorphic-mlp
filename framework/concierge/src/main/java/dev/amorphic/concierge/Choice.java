package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.Catalogue;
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
 */
final class Choice {

    private static final String SERVE = "serve";

    /**
     * One way a version is reached, and the parts it plays there in the address table. {@code where} is its web address, or
     * null inside the program.
     */
    private record Reached(String where, String instance, Set<String> roles) {
        boolean serves() {
            return roles.contains(SERVE);
        }
    }

    private record Left(Catalogue.Version version, Reached at) {}

    private static final Comparator<Left> BEST_FIRST = Comparator.comparing((Left l) -> !l.at().serves())
            .thenComparing(l -> l.version().isWithdrawn())
            .thenComparing(l -> l.version().address().version().orElseThrow(), Comparator.reverseOrder())
            .thenComparing(l -> l.version().address().toString());

    private final Request request;
    private final Catalogue known;
    private final InventorySnapshot running;
    private final History history;

    Choice(Request request, Catalogue known, InventorySnapshot running, History history) {
        this.request = request;
        this.known = known;
        this.running = running;
        this.history = history;
    }

    Answer make() {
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
                    .sorted(Comparator.comparing((Reached p) -> !p.serves()).thenComparing(p -> p.where() == null ? "" : p.where()))
                    .toList();
            Optional<Reached> asWanted = usable.stream().filter(p -> suits(v, p)).findFirst();
            if (asWanted.isPresent()) {
                left.add(new Left(v, asWanted.get()));
                continue;
            }
            out.add(askedAnotherWay(v, usable));
            // Nobody should build something new on a version that was withdrawn, or that nobody knows how to call.
            usable.stream().filter(p -> !v.isWithdrawn() && (p.where() == null || v.access() != null)).findFirst()
                    .ifPresent(p -> behindAFront.add(new Left(v, p)));
        }
        if (left.isEmpty()) {
            return new Answer.NoMatch(request, out.isEmpty() ? "the catalogue has nothing called " + name()
                    : "nothing that can be used now meets " + request.inWords(), out,
                    behindAFront.stream().sorted(BEST_FIRST).map(this::suggestion).toList(), running.observedAt(), List.of());
        }
        left.sort(BEST_FIRST);
        Left best = left.getFirst();
        String better = best.at().serves() ? "is the one serving now" : "was preferred";
        left.stream().skip(1).forEach(l -> out.add(new RuledOut(l.version().address(), Reason.ANOTHER_IS_BETTER, List.of(),
                "would do too, but " + best.version().address() + " " + better)));
        return new Answer.Directions(request, best.version().address(), best.at().instance(), best.at().where(),
                access(best.version()), best.at().where() == null ? List.of() : best.version().everyWay(),
                why(best, left.size()), out, running.observedAt(),
                best.version().isWithdrawn() ? List.of(best.version().address() + " was withdrawn: "
                        + best.version().withdrawn()) : List.of());
    }

    private static String why(Left best, int left) {
        if (best.at().serves()) {
            return "it is the one serving now";
        }
        return left == 1 ? "it is the only one running that meets the request"
                : "it is the highest version running that meets the request";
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

    private Answer.Suggestion suggestion(Left l) {
        return new Answer.Suggestion(l.version().address(), l.at().where(), request.speaks(),
                l.at().where() == null ? null : l.version().access().speaks());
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
        return at.serves() || history.served(version, at.where());
    }

    /** Everywhere {@code version} can be used now: where it answers as itself, and inside the program. */
    private List<Reached> reached(Address version) {
        List<Reached> reached = new ArrayList<>();
        for (InventorySnapshot.Standing s : running.standings()) {
            if (s.usable() && is(s.version(), version)) {
                reached.add(new Reached(s.where(), s.instance(), roles(version, s.where())));
            }
        }
        Set<String> inside = roles(version, null);
        // What the program always holds needs no line in the table.
        if (running.catalogue().stream().anyMatch(e -> e.runningAs() != null && is(e.address(), version))) {
            inside.add(SERVE);
        }
        if (!inside.isEmpty()) {
            reached.add(new Reached(null, null, inside));
        }
        return reached;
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

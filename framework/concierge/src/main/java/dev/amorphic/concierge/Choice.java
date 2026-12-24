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
 * One choice (spec 07, section 4): every version by that name either is left, with the place it would be used at, or is
 * ruled out for the first reason that applies. Of those left, the one serving now is the best, and otherwise the highest.
 */
final class Choice {

    private static final String SERVE = "serve";

    /** One place a version runs, and the parts it plays there in the address table. {@code where} is null inside. */
    private record Place(String where, String instance, Set<String> roles) {
        boolean serves() {
            return roles.contains(SERVE);
        }
    }

    private record Left(Catalogue.Version version, Place place) {}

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
        List<RuledOut> out = new ArrayList<>();
        for (Catalogue.Version v : known.versions(request.wanted().name())) {
            if (!v.address().kind().equals(request.wanted().kind())) {
                continue;
            }
            List<Place> places = places(v.address());
            Optional<RuledOut> no = ruledOut(v, places);
            if (no.isPresent()) {
                out.add(no.get());
            } else {
                places.stream().filter(p -> trusted(v.address(), p))
                        .min(Comparator.comparing((Place p) -> !p.serves()).thenComparing(p -> p.where() == null ? "" : p.where()))
                        .ifPresent(p -> left.add(new Left(v, p)));
            }
        }
        if (left.isEmpty()) {
            return new Answer.NoMatch(request, out.isEmpty() ? "the catalogue has nothing called " + name()
                    : "nothing that can be used now meets " + request.wanted(), out, running.observedAt(), List.of());
        }
        left.sort(Comparator.comparing((Left l) -> !l.place().serves())
                .thenComparing(l -> l.version().isWithdrawn())
                .thenComparing(l -> l.version().address().version().orElseThrow(), Comparator.reverseOrder())
                .thenComparing(l -> l.version().address().toString()));
        Left best = left.getFirst();
        String better = best.place().serves() ? "is the one serving now" : "was preferred";
        left.stream().skip(1).forEach(l -> out.add(new RuledOut(l.version().address(), Reason.ANOTHER_IS_BETTER, List.of(),
                "would do too, but " + best.version().address() + " " + better)));
        return new Answer.Directions(request, best.version().address(), best.place().instance(), best.place().where(),
                best.version().access(), best.place().where() == null ? List.of() : best.version().everyWay(), why(best, left.size()), out, running.observedAt(),
                best.version().isWithdrawn() ? List.of(best.version().address() + " was withdrawn: "
                        + best.version().withdrawn()) : List.of());
    }

    private static String why(Left best, int left) {
        if (best.place().serves()) {
            return "it is the one serving now";
        }
        return left == 1 ? "it is the only one running that meets the request"
                : "it is the highest version running that meets the request";
    }

    private String name() {
        return "pkg:" + request.wanted().kind() + "/" + request.wanted().name();
    }

    /** The first reason not to use {@code v}, or empty if it may be used. */
    private Optional<RuledOut> ruledOut(Catalogue.Version v, List<Place> places) {
        Address a = v.address();
        if (!request.wanted().matches(a)) {
            return Optional.of(somethingElse(a, places.stream().anyMatch(Place::serves)));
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
        if (places.isEmpty()) {
            return no(a, Reason.NOT_RUNNING, notRunning(a));
        }
        if (places.stream().noneMatch(p -> trusted(a, p))) {
            List<String> roles = places.stream().flatMap(p -> p.roles().stream()).distinct().sorted().toList();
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
    private boolean trusted(Address version, Place place) {
        return place.serves() || history.served(version, place.where());
    }

    /** Every place {@code version} can be used at now: where it answers as itself, and inside the program. */
    private List<Place> places(Address version) {
        List<Place> places = new ArrayList<>();
        for (InventorySnapshot.Standing s : running.standings()) {
            if (s.usable() && is(s.version(), version)) {
                places.add(new Place(s.where(), s.instance(), roles(version, s.where())));
            }
        }
        Set<String> inside = roles(version, null);
        // What the program always holds needs no line in the table.
        if (running.catalogue().stream().anyMatch(e -> e.runningAs() != null && is(e.address(), version))) {
            inside.add(SERVE);
        }
        if (!inside.isEmpty()) {
            places.add(new Place(null, null, inside));
        }
        return places;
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

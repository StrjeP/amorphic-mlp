package dev.amorphic.catalogue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * The places a catalogue specifies, and what is inside what (spec 10, section 8). A place is an entry such as
 * {@code pkg:place.kubernetes.namespace/pricing?cluster=main&region=paris}, and its kind is described by another
 * ({@link PlaceKind}).
 *
 * <p>What a place is inside is said in two ways. Its address names the places that identify it. Its entry may name more,
 * in {@code inside}, so that Paris is said to be in France once, by Paris. The kinds aren't a ladder: a cluster may be
 * inside several zones.
 *
 * <p>A place needs no entry to be asked about. One that was found, and that nobody specified, is read by its address.
 */
public final class Places {

    private final Map<String, PlaceKind> kinds;
    private final Map<Address, Entry> specified;

    Places(Map<String, PlaceKind> kinds, Map<Address, Entry> specified) {
        this.kinds = Collections.unmodifiableMap(new LinkedHashMap<>(kinds));
        this.specified = Collections.unmodifiableMap(new LinkedHashMap<>(specified));
    }

    /** No places yet, and only the root's kinds. */
    public static Places none() {
        return of(CatalogueLog.ROOT.values());
    }

    /** The places in {@code entries}, and the kinds of place described there. */
    public static Places of(Collection<Entry> entries) {
        Map<String, PlaceKind> kinds = new LinkedHashMap<>();
        Map<Address, Entry> specified = new LinkedHashMap<>();
        for (Entry e : entries) {
            if (e.kind() == Aspects.Kind.PLACE) {
                specified.put(e.address(), e);
            } else if (e.kind() == Aspects.Kind.DEFINITION && PlaceKind.isFor(e.address())) {
                use(PlaceKind.of(e), kinds);
            }
        }
        return new Places(kinds, specified);
    }

    /** Puts {@code kind} in force, unless a later version of it already is. */
    static void use(PlaceKind kind, Map<String, PlaceKind> kinds) {
        PlaceKind now = kinds.get(kind.kind());
        if (now == null || kind.definition().version().orElseThrow()
                .isNewerThan(now.definition().version().orElseThrow())) {
            kinds.put(kind.kind(), kind);
        }
    }

    /** Every place that is specified. */
    public List<Entry> specified() {
        return List.copyOf(specified.values());
    }

    /** What {@code kind} means, such as {@code place.region}, if anybody has said. */
    public Optional<PlaceKind> kind(String kind) {
        return Optional.ofNullable(kinds.get(kind));
    }

    /** The kind of {@code place}, or why that isn't the address of one place. */
    public PlaceKind check(Address place) {
        if (Aspects.Kind.of(place) != Aspects.Kind.PLACE) {
            throw new IllegalArgumentException(place + " isn't a place");
        }
        PlaceKind kind = defined(place.kind());
        kind.check(place);
        return kind;
    }

    private PlaceKind defined(String kind) {
        return kind(kind).orElseThrow(() -> new IllegalArgumentException("nobody has said what a " + kind
                + " is: it needs pkg:definition/" + kind + "@1.0 first"));
    }

    /**
     * Every place that {@code place} is inside, however far out, and never itself: those its address names, those its
     * entry names, and those that they are inside.
     */
    public Set<Address> around(Address place) {
        check(place);
        Set<Address> around = reach(place);
        around.remove(place);
        return around;
    }

    /** As {@link #around}, but with {@code place} in it if it is said to be inside itself. */
    Set<Address> reach(Address place) {
        Set<Address> found = new LinkedHashSet<>();
        Deque<Address> next = new ArrayDeque<>(directlyAround(place));
        while (!next.isEmpty()) {
            Address one = next.removeFirst();
            if (found.add(one)) {
                next.addAll(directlyAround(one));
            }
        }
        return found;
    }

    private List<Address> directlyAround(Address place) {
        List<Address> out = new ArrayList<>();
        check(place).inside().forEach((qualifier, kind) -> {
            Address one = Address.of(kind, place.qualifiers().get(qualifier));
            for (String of : defined(kind).inside().keySet()) {
                one = one.with(of, place.qualifiers().get(of));
            }
            out.add(one);
        });
        out.addAll(said(specified.get(place)));
        return out;
    }

    /**
     * Which places something is surely in, given all those it is said to be in and those that they are inside. A cluster may
     * be inside two zones. What runs in that cluster is in one of them, and this doesn't say in which, so it has neither;
     * but it does have the region, if both zones are in it. A place that can't be read is left out.
     */
    public Set<Address> sure(Collection<Address> in) {
        List<Address> named = in.stream().filter(this::readable).toList();
        Set<Address> outer = new LinkedHashSet<>();
        named.forEach(p -> outer.addAll(around(p)));
        Set<Address> sure = new LinkedHashSet<>();
        named.stream().filter(p -> !outer.contains(p)).forEach(p -> sure.addAll(surely(p, Set.of())));
        return sure;
    }

    /** {@code place}, and what anything in it is surely in. {@code within} are those already followed to get here. */
    private Set<Address> surely(Address place, Set<Address> within) {
        Set<Address> sure = new LinkedHashSet<>();
        if (within.contains(place)) {
            return sure;
        }
        Set<Address> followed = new LinkedHashSet<>(within);
        followed.add(place);
        sure.add(place);
        Map<String, List<Address>> byKind = new LinkedHashMap<>();
        directlyAround(place).forEach(p -> byKind.computeIfAbsent(p.kind(), k -> new ArrayList<>()).add(p));
        for (List<Address> ofOneKind : byKind.values()) {
            // Paris and Europe may both be regions. That isn't a choice between them, since one is inside the other.
            List<Address> either = ofOneKind.stream().distinct()
                    .filter(p -> ofOneKind.stream().noneMatch(q -> around(q).contains(p))).toList();
            Set<Address> common = null;
            for (Address one : either) {
                Set<Address> through = surely(one, followed);
                if (common == null) {
                    common = through;
                } else {
                    common.retainAll(through);
                }
            }
            if (common != null) {
                sure.addAll(common);
            }
        }
        return sure;
    }

    private boolean readable(Address place) {
        try {
            check(place);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** The places an entry says that it is inside. */
    static List<Address> said(Entry entry) {
        Aspect inside = entry == null ? null : entry.aspects().get(Aspects.INSIDE);
        List<Address> out = new ArrayList<>();
        if (inside != null) {
            for (JsonNode one : inside.body().path("places")) {
                out.add(Address.parse(one.asText()));
            }
        }
        return out;
    }

    /** Every specified place inside {@code place}, of any kind and however far in. */
    public List<Entry> in(Address place) {
        check(place);
        return specified.values().stream().filter(e -> around(e.address()).contains(place)).toList();
    }

    /**
     * Every specified place that fits {@code search}, an address with parts left out:
     * <ul>
     * <li>{@code pkg:place.kubernetes.namespace/pricing}: every namespace of that name, in any cluster;
     * <li>{@code pkg:place.kubernetes/*}: everything of Kubernetes's kinds;
     * <li>{@code pkg:place/*?region=paris}: everything in Paris, whether its own address says so or not.
     * </ul>
     * A word that no kind of place uses is refused. Finding nothing would look like an answer.
     */
    public List<Entry> matching(Address search) {
        if (!within(search.kind(), "place") || search.version().isPresent() || search.range().isPresent()) {
            throw new IllegalArgumentException(search + " isn't a search for places: write pkg:place/*, a kind such as"
                    + " pkg:place.region/*, or a name");
        }
        if (kinds.keySet().stream().noneMatch(k -> within(k, search.kind()))) {
            throw new IllegalArgumentException("nobody has said what a " + search.kind() + " is; the kinds of place are "
                    + String.join(", ", new TreeSet<>(kinds.keySet())));
        }
        Map<String, Set<String>> named = new LinkedHashMap<>();
        kinds.values().forEach(k -> k.inside().forEach((qualifier, kind) ->
                named.computeIfAbsent(qualifier, q -> new LinkedHashSet<>()).add(kind)));
        for (String qualifier : search.qualifiers().keySet()) {
            if (!named.containsKey(qualifier)) {
                throw new IllegalArgumentException("no kind of place is known by its " + qualifier + "; they are known by "
                        + String.join(", ", new TreeSet<>(named.keySet())));
            }
        }
        return specified.values().stream()
                .filter(e -> within(e.address().kind(), search.kind()))
                .filter(e -> search.name().equals("*") || search.name().equals(e.address().name()))
                .filter(e -> {
                    Set<Address> around = around(e.address());
                    return search.qualifiers().entrySet().stream().allMatch(q -> around.stream().anyMatch(a ->
                            a.name().equals(q.getValue()) && named.get(q.getKey()).contains(a.kind())));
                }).toList();
    }

    /** Whether {@code kind} is {@code part}, or starts with it and a dot. */
    private static boolean within(String kind, String part) {
        return kind.equals(part) || kind.startsWith(part + ".");
    }
}

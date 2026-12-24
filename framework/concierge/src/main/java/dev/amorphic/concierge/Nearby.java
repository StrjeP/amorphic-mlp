package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.AddressException;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.PlaceKind;
import dev.amorphic.catalogue.Places;
import dev.amorphic.inventory.Whereabouts;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Where things are, and which of them are near each other (spec 07, section 4). Two are near if they share a place of a
 * kind that means being close, and the smaller that place, the nearer they are. Nobody measures a distance.
 */
final class Nearby {

    private final Places places;
    /** Null if no platform says where anything is. */
    private final Whereabouts seen;

    Nearby(Places places, Whereabouts seen) {
        this.places = places;
        this.seen = seen;
    }

    /** Every place that the instance of this name is surely in now; empty if nobody knows, or if it is null. */
    Set<Address> of(String instance) {
        if (seen == null || instance == null) {
            return Set.of();
        }
        Address name;
        try {
            name = Instance.name(instance);
        } catch (AddressException e) {
            return Set.of();
        }
        Set<Address> found = in(name);
        // A part is wherever its host is.
        return found.isEmpty() && name.qualifier(Instance.HOST).isPresent()
                ? in(Address.of(Instance.KIND, name.qualifier(Instance.HOST).orElseThrow())) : found;
    }

    /** Whether the instance of this name may be in {@code place}, as far as anybody knows. */
    boolean mayBeIn(String instance, Address place) {
        return of(instance).isEmpty() || seen.things().stream().anyMatch(t -> t.state() == Whereabouts.State.THERE
                && t.running() && t.who() != null && Instance.same(t.who(), instance) && t.places().contains(place.toString()));
    }

    /** If several say that they are it, only what is true of them all. */
    private Set<Address> in(Address instance) {
        Set<Address> all = null;
        for (Whereabouts.Thing t : seen.of(instance)) {
            if (t.state() == Whereabouts.State.THERE && t.running()) {
                Set<Address> one = places.sure(t.places().stream().map(Address::parse).toList());
                if (all == null) {
                    all = new LinkedHashSet<>(one);
                } else {
                    all.retainAll(one);
                }
            }
        }
        return all == null ? Set.of() : all;
    }

    /** Every place that the caller is in, given a place or an instance. */
    Set<Address> around(Address caller) {
        return Instance.KIND.equals(caller.kind()) ? of(caller.toString()) : places.sure(List.of(caller));
    }

    /**
     * Why {@code place} can't be used, if so. One that nobody has heard of is most likely a mistake, and to say that
     * nothing is there would look like an answer.
     */
    Optional<String> unheardOf(Address place) {
        try {
            places.check(place);
        } catch (IllegalArgumentException e) {
            return Optional.of(e.getMessage());
        }
        boolean heardOf = places.specified().stream()
                .anyMatch(e -> e.address().equals(place) || places.around(e.address()).contains(place))
                || seen != null && (seen.places().stream().anyMatch(s -> s.address().equals(place.toString()))
                        || seen.things().stream().anyMatch(t -> t.places().contains(place.toString())));
        return heardOf ? Optional.empty() : Optional.of("nobody has heard of " + place);
    }

    /** The places in both that mean being close. Of two things, one that shares all that another does, and more, is nearer. */
    Set<Address> shared(Set<Address> one, Set<Address> other) {
        return one.stream().filter(other::contains).filter(p -> places.kind(p.kind()).filter(PlaceKind::close).isPresent())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** The smallest of {@code shared}: one that has none of the others inside it. */
    Optional<Address> smallest(Set<Address> shared) {
        return shared.stream().filter(p -> shared.stream().noneMatch(q -> places.around(q).contains(p)))
                .min(java.util.Comparator.comparing(Address::toString));
    }
}

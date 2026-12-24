package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * One kind of place, such as a region or a cluster (spec 10, section 8), and how the address of one is read. It comes
 * from an entry, {@code pkg:definition/place.region@1.0}, so a catalogue can add kinds without a change to the code.
 *
 * @param kind   the kind as an address has it: {@code place.region}
 * @param inside the qualifiers that identify one, each with the kind of place it names. An address has all of them and no
 *               others, so that one place has one address
 * @param close  whether two things in the same one are close to each other. Those in one region are; those in one
 *               namespace may not be
 */
public record PlaceKind(Address definition, String kind, String description, Map<String, String> inside, boolean close) {

    static final Pattern NAME = Pattern.compile("place(\\.[a-z][a-z0-9-]*)+");

    public PlaceKind {
        inside = Collections.unmodifiableMap(new TreeMap<>(inside));
    }

    /** Whether {@code definition} is for a kind of place, and not for a kind of entry. */
    static boolean isFor(Address definition) {
        return definition.name().startsWith("place.");
    }

    /** The kind of place {@code entry} describes, or why it can't be one. */
    static PlaceKind of(Entry entry) {
        Address definition = entry.address();
        if (!NAME.matcher(definition.name()).matches()) {
            throw new IllegalArgumentException("'" + definition.name() + "' can't be a kind of place: it is lower case words"
                    + " joined by dots, such as place.region");
        }
        Aspect place = entry.aspects().get(Aspects.PLACE);
        if (place == null || entry.aspects().containsKey(Aspects.ASPECTS)) {
            throw new IllegalArgumentException(definition + " is for a kind of place, so it has the aspect '" + Aspects.PLACE
                    + "' and no '" + Aspects.ASPECTS + "' (those are the same for every place)");
        }
        Map<String, String> inside = new TreeMap<>();
        place.body().path("inside").properties().forEach(q -> inside.put(q.getKey(), q.getValue().asText()));
        return new PlaceKind(definition, definition.name(), place.body().path("description").asText(), inside,
                place.body().path("close").asBoolean());
    }

    /** Refuses an address that isn't exactly one place of this kind. */
    void check(Address place) {
        if (place.name().equals("*")) {
            throw new IllegalArgumentException(place + " is a search for places, and not one of them");
        }
        Set<String> missing = new TreeSet<>(inside.keySet());
        missing.removeAll(place.qualifiers().keySet());
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException(place + " could be more than one place: it doesn't say its "
                    + String.join(" or ", missing));
        }
        Set<String> extra = new TreeSet<>(place.qualifiers().keySet());
        extra.removeAll(inside.keySet());
        if (!extra.isEmpty()) {
            throw new IllegalArgumentException(place + " says its " + String.join(" and ", extra) + ", which isn't part of the"
                    + " address of a " + kind + " (its definition, " + definition + ", names "
                    + (inside.isEmpty() ? "nothing" : String.join(", ", inside.keySet())) + "). Say it in the entry's '"
                    + Aspects.INSIDE + "' instead");
        }
    }
}

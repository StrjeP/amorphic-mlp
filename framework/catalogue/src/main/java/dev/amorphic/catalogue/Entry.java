package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * An entry in the catalogue (spec 05, section 16): an address and its named aspects. What kind of entry it is follows
 * from the address ({@link Aspects.Kind#of}), except that a version's entry may be its specification.
 */
public record Entry(Address address, Map<String, Aspect> aspects) {

    public Entry {
        Objects.requireNonNull(address, "an entry has an address");
        aspects = Collections.unmodifiableMap(new LinkedHashMap<>(aspects));
    }

    public Aspects.Kind kind() {
        return Aspects.Kind.of(address, aspects.keySet());
    }

    /**
     * This entry with only the aspects named; all of them when {@code names} is empty. A specification always says that it
     * is one, or whoever reads what is left would take it for something that runs.
     */
    public Entry only(Set<String> names) {
        if (names.isEmpty()) {
            return this;
        }
        Map<String, Aspect> kept = new LinkedHashMap<>();
        aspects.forEach((name, a) -> {
            if (names.contains(name) || name.equals(Aspects.SPEC)) {
                kept.put(name, a);
            }
        });
        return new Entry(address, kept);
    }

    /** This entry with {@code set} replacing the aspects of the same names. */
    Entry with(Map<String, Aspect> set) {
        Map<String, Aspect> next = new LinkedHashMap<>(aspects);
        next.putAll(set);
        return new Entry(address, next);
    }
}

package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import java.util.Objects;
import java.util.Set;

/**
 * A question for the catalogue (spec 05, section 10): an address at any rung, and the context it is asked in. Either a
 * caller (or nobody in particular) asking for a use, which sees only what that caller may have for that use, or the
 * system's own tooling, which sees every entry whatever its visibility.
 *
 * @param caller  who is asking, or null for nobody in particular; null for tooling
 * @param use     what it is wanted for; null for tooling
 * @param aspects the aspects wanted of each entry (section 18); empty for all of them
 */
public record Lookup(Address address, String caller, Visibility.Use use, boolean tooling, Set<String> aspects) {

    public Lookup {
        Objects.requireNonNull(address, "a lookup needs an address");
        aspects = aspects == null ? Set.of() : Aspects.check(aspects);
        if (tooling && (caller != null || use != null)) {
            throw new IllegalArgumentException("a tooling lookup sees everything: it has no caller or use");
        }
        if (!tooling && use == null) {
            throw new IllegalArgumentException("a lookup says what it is for (serve, canary or shadow), or is tooling's");
        }
    }

    public Lookup(Address address, String caller, Visibility.Use use, boolean tooling) {
        this(address, caller, use, tooling, Set.of());
    }

    /** {@code caller} (or null) asking for {@code address} to {@code use}. */
    public static Lookup of(Address address, String caller, Visibility.Use use) {
        return new Lookup(address, caller, use, false);
    }

    /** Nobody in particular asking for {@code address} to serve. */
    public static Lookup of(Address address) {
        return of(address, null, Visibility.Use.SERVE);
    }

    /** The system's own tooling reading {@code address}: every entry, whatever its visibility, and nothing chosen. */
    public static Lookup tooling(Address address) {
        return new Lookup(address, null, null, true);
    }

    /** The system's own tooling reading only the {@code aspects} named of {@code address}. */
    public static Lookup tooling(Address address, String... aspects) {
        return new Lookup(address, null, null, true, Set.of(aspects));
    }

    /** This lookup, asking only for the {@code aspects} named. */
    public Lookup only(String... aspects) {
        return new Lookup(address, caller, use, tooling, Set.of(aspects));
    }

    @Override
    public String toString() {
        return address + (tooling ? " (tooling)" : " for " + (caller == null ? "anyone" : caller) + " to "
                + use.name().toLowerCase()) + (aspects.isEmpty() ? "" : ", its " + String.join(", ",
                        new java.util.TreeSet<>(aspects)));
    }
}

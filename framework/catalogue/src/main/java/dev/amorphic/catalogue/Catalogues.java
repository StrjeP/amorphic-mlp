package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Map;
import java.util.Optional;

/**
 * Where a reader finds a catalogue by its name, {@code pkg:catalogue/<name>} (spec 05, section 30), to follow a
 * referral. A link in a catalogue says only which catalogue to ask; where that catalogue runs is the reader's to know.
 */
@FunctionalInterface
public interface Catalogues {

    /** The catalogue named {@code name}, if this reader knows where it is. */
    Optional<CatalogueSource> find(Address name);

    /** A reader that knows no other catalogue: referrals are noted in warnings and not followed. */
    static Catalogues none() {
        return name -> Optional.empty();
    }

    /** The catalogues in {@code known}, by name. */
    static Catalogues of(Map<Address, ? extends CatalogueSource> known) {
        Map<Address, CatalogueSource> copy = Map.copyOf(known);
        return name -> Optional.ofNullable(copy.get(name));
    }
}

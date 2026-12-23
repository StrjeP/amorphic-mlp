package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;
import java.util.Set;

/**
 * Who is sent change events (spec 05, sections 6 and 13). {@code id} names the subscriber: for a remote catalogue it
 * is the URL events are posted to, so subscribing again with the same id renews the same lease.
 */
public interface Subscriber {

    String id();

    /**
     * The catalogue at {@code catalogue} is now at {@code changeNumber}; {@code changed} names the addresses whose
     * entries were added or altered, or is null when that isn't known (anything may have changed).
     */
    void changed(Address catalogue, String changeNumber, Set<Address> changed);
}

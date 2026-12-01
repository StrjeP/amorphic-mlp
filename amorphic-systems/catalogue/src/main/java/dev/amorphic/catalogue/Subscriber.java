package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;

/**
 * Who is sent change events (spec 05, section 6). {@code id} names the subscriber: for a remote catalogue it is the
 * URL events are posted to, so subscribing again with the same id renews the same lease.
 */
public interface Subscriber {

    String id();

    /** The catalogue at {@code catalogue} now has content at {@code version}. */
    void changed(Address catalogue, String version);
}

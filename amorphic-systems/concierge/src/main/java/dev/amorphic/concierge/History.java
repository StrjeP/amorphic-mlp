package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;

/**
 * What has been trusted before. A version that has once served isn't on trial, even if it is now only there to check
 * the one that took its place.
 */
@FunctionalInterface
public interface History {

    /**
     * Whether {@code version} has been the serving one at {@code where}: a URL, or null for inside the program. The same
     * version somewhere else is a different thing, which may not have been tried there yet.
     */
    boolean served(Address version, String where);
}

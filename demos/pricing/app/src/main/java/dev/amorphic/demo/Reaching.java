package dev.amorphic.demo;

import dev.amorphic.addressing.Address;
import dev.amorphic.demo.pricing.Bound;

/**
 * Reaches a version where it is known to run, past the address table, with the same bindings and the same check of who is
 * there as a table uses. Nothing sent this way is a customer's request, and nothing is counted as evidence.
 */
@FunctionalInterface
interface Reaching {

    /** @param where its web address, or null if it runs inside this app */
    Bound reach(Address version, String where);
}

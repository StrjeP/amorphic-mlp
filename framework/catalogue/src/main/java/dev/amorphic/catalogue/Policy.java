package dev.amorphic.catalogue;

import dev.amorphic.addressing.Address;

/**
 * The rules the catalogue holds about itself (spec 05, section 11), with the catalogue's change number when it answered.
 *
 * @param acceptUndeclared whether an instance may answer without being declared first (spec 03)
 */
public record Policy(Address catalogue, String changeNumber, boolean acceptUndeclared) {}

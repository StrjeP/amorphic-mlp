package dev.amorphic.builds;

import dev.amorphic.addressing.Address;
import java.util.List;

/**
 * One jar of a build.
 *
 * @param address  what it is, e.g. {@code pkg:library/phrasebook@1.0}
 * @param supplier who supplies it; empty for our own code
 * @param hash     the SHA-256 of its bytes
 * @param uses     the libraries it needs itself
 */
public record Part(Address address, String supplier, String hash, List<Address> uses) {

    public Part {
        uses = List.copyOf(uses);
    }
}

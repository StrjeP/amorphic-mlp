package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import java.util.Objects;

/**
 * What a caller needs (spec 07, section 3). Its constraints are in the address: a version, a range, or qualifiers such
 * as the language. An address with none of them asks for whatever is best.
 *
 * @param caller who is asking, or null for one who doesn't say; it may then have only what everyone may
 */
public record Request(Address wanted, String caller) {

    public Request {
        Objects.requireNonNull(wanted, "a request says what is wanted");
    }
}

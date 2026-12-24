package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue.Access;
import java.util.Objects;

/**
 * What a caller needs (spec 07, section 3). Its constraints on what does the work are in the address: a version, a
 * range, or qualifiers such as the language. An address with none of them asks for whatever is best.
 *
 * <p>How it will be asked is kept apart from that (spec 09, section 3). "Over REST, in Java" doesn't say what has to be
 * Java; here it is always whatever does the work, and never what might stand in front of it.
 *
 * @param caller who is asking, or null for one who doesn't say; it may then have only what everyone may
 * @param speaks how the caller will ask, across the network: {@link Access#REST} or {@link Access#ENVELOPE}; null for one
 *               that doesn't say, which is told how to call whatever is best
 */
public record Request(Address wanted, String caller, String speaks) {

    public Request {
        Objects.requireNonNull(wanted, "a request says what is wanted");
        if (speaks != null && !speaks.equals(Access.REST) && !speaks.equals(Access.ENVELOPE)) {
            throw new IllegalArgumentException("a caller asks with " + Access.REST + " or " + Access.ENVELOPE + ", not '"
                    + speaks + "'");
        }
    }

    /** From a caller that doesn't say how it will ask. */
    public Request(Address wanted, String caller) {
        this(wanted, caller, null);
    }

    /** What is wanted, in words: the address, and how it will be asked if the caller said. */
    String inWords() {
        return speaks == null ? wanted.toString() : wanted + ", asked " + asked(speaks);
    }

    /** {@code speaks} in words, to put after "asked". */
    static String asked(String speaks) {
        return Access.REST.equals(speaks) ? "over REST" : "with an envelope";
    }
}

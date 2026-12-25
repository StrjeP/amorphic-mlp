package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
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
 * @param near   where the caller is: a place, or the instance that is asking, if the inventory knows where that is. It is a
 *               preference: of the instances of the best version, the nearest is chosen. Null for one that doesn't mind
 * @param only   a place that the answer has to be in, of any kind and size. It is a rule: somewhere else won't do, and nor
 *               will one that nobody knows the place of. Null for one that doesn't mind
 * @param accept how far the system may go to find an answer; {@link Accept#RUNNING} for one that doesn't say
 * @param limits the most the caller will allow for something that has to be started or made; {@link Limits#NONE} for one that
 *               doesn't say. The Concierge only sends callers to what runs, so it keeps these for whoever goes further
 */
public record Request(Address wanted, String caller, String speaks, Address near, Address only, Accept accept, Limits limits) {

    public Request {
        Objects.requireNonNull(wanted, "a request says what is wanted");
        if (speaks != null && !speaks.equals(Access.REST) && !speaks.equals(Access.ENVELOPE)) {
            throw new IllegalArgumentException("a caller asks with " + Access.REST + " or " + Access.ENVELOPE + ", not '"
                    + speaks + "'");
        }
        if (near != null && !isPlace(near) && !Instance.KIND.equals(near.kind())) {
            throw new IllegalArgumentException("a caller is near a place, or is an instance, and " + near + " is neither");
        }
        if (only != null && !isPlace(only)) {
            throw new IllegalArgumentException(only + " isn't a place, so nothing can be in it");
        }
        accept = accept == null ? Accept.RUNNING : accept;
        limits = limits == null ? Limits.NONE : limits;
    }

    private static boolean isPlace(Address address) {
        return address.kind().startsWith("place.");
    }

    /** From a caller that doesn't say how far the system may go. */
    public Request(Address wanted, String caller, String speaks, Address near, Address only) {
        this(wanted, caller, speaks, near, only, null, null);
    }

    /** The same, from a caller that will let the system go as far as {@code accept}. */
    public Request accepting(Accept accept) {
        return new Request(wanted, caller, speaks, near, only, accept, limits);
    }

    /** The same, from a caller that will allow no more than {@code limits}. */
    public Request within(Limits limits) {
        return new Request(wanted, caller, speaks, near, only, accept, limits);
    }

    /** From a caller that doesn't mind where it is. */
    public Request(Address wanted, String caller, String speaks) {
        this(wanted, caller, speaks, null, null);
    }

    /** From a caller that doesn't say how it will ask. */
    public Request(Address wanted, String caller) {
        this(wanted, caller, null);
    }

    /** Every rule in it, in words: the address, how it will be asked and where it has to be, if the caller said. */
    String inWords() {
        return wanted + (speaks == null ? "" : ", asked " + asked(speaks)) + (only == null ? "" : ", in " + only);
    }

    /** {@code speaks} in words, to put after "asked". */
    static String asked(String speaks) {
        return Access.REST.equals(speaks) ? "over REST" : "with an envelope";
    }
}

package dev.amorphic.addressing;

import java.util.Optional;

/** Something the {@link Resolver} can choose: a catalogued version, for example. */
public interface Candidate {

    /** Its address. The resolver only chooses candidates with a version. */
    Address address();

    /** Withdrawn by a human: skipped by a floating request, resolved with a warning by a pinned one. */
    default boolean isWithdrawn() {
        return false;
    }

    /**
     * What to know if what it was built for is deprecated, to put after its address; empty if it isn't. It is chosen only
     * when nothing else will do, and then with this as a warning.
     */
    default Optional<String> deprecation() {
        return Optional.empty();
    }

    /** Not built yet: never resolved. */
    default boolean isPlanned() {
        return false;
    }

    /** Who may have it, and for what. Everyone, unless it says otherwise. */
    default Visibility visibility() {
        return Visibility.EVERYONE;
    }
}

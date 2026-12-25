package dev.amorphic.concierge;

import java.util.Optional;

/**
 * Who may be sent to something that was made from a recipe of parts (spec 09, section 9). It belongs to whoever asked for it,
 * and another team's calls need their agreement.
 */
public interface Sharing {

    /**
     * Why {@code caller} may not be sent to {@code instance}, in words to put after its name; empty if they may.
     *
     * @param instance what it calls itself
     * @param caller   who is asking, or null if they didn't say
     */
    Optional<String> kept(String instance, String caller);

    /** Whether {@code instance} is {@code caller}'s own. They are sent there rather than to one that is shared with them. */
    boolean owns(String instance, String caller);

    /** What whoever is sent to {@code instance} should know, such as that it won't be there for long. */
    Optional<String> notice(String instance);

    /** Where nobody has said whose anything is, so everybody may use it. */
    static Sharing withEverybody() {
        return new Sharing() {
            @Override
            public Optional<String> kept(String instance, String caller) {
                return Optional.empty();
            }

            @Override
            public boolean owns(String instance, String caller) {
                return false;
            }

            @Override
            public Optional<String> notice(String instance) {
                return Optional.empty();
            }
        };
    }
}

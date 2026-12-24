package dev.amorphic.inventory;

import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.Action;
import java.time.Instant;
import java.util.List;

/**
 * Where one version stands at one web address, or in one host, (spec 07, section 5), as read from the record ({@link Bindings}).
 * It says what is there. What should be there is the address table's to say.
 *
 * @param where    where it is reached: a web address, or the host a part runs inside
 * @param since    since when it has stood so
 * @param instance who last answered as this version there, or null if nobody has
 * @param why      in words
 * @param actions  what its expectation asks for now; empty when there is nothing to do
 */
public record Binding(Address version, String where, State state, Instant since, String instance, String why,
        List<Action> actions) {

    public enum State {
        /** It is being deployed, and hasn't answered as itself yet. */
        EXPECTED,
        /** It answers, is well, and says it is this version. */
        CONFIRMED,
        /** It was confirmed, and has stopped answering. */
        LOST,
        /** The time it had to start, or to come back, has passed. */
        FAILED,
        /** Another version took its place, or it was stopped on purpose. */
        ENDED
    }

    public Binding {
        actions = List.copyOf(actions);
    }

    /** Whether callers may be sent there: only what has answered as itself. */
    public boolean usable() {
        return state == State.CONFIRMED;
    }
}

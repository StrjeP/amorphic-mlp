package dev.amorphic.making;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Proposal;
import dev.amorphic.concierge.Answer;
import java.util.List;

/** What a caller is told (spec 09, section 4). A no says what could be done, so it may be the start of a conversation. */
public sealed interface Reply {

    /** Something running suits. */
    record Use(Answer.Directions directions) implements Reply {}

    /** Nobody can tell what is running. */
    record CannotTell(Answer.CannotTell answer) implements Reply {}

    /**
     * Nothing suits, as far as the caller will go.
     *
     * @param next what could be done about it, or why something new wasn't proposed; empty if nothing could be done
     */
    record No(Answer.NoMatch answer, List<String> next) implements Reply {
        public No {
            next = List.copyOf(next);
        }
    }

    /**
     * It isn't running, and there is an approved recipe for it.
     *
     * @param owner  who may start it: whoever asked for it; null if nobody approved it here, and then nobody may
     * @param needs  how much room it takes, in words
     * @param starts how long it may take to start, or that nobody has said, in words
     */
    record Ready(Answer.NoMatch answer, Address recipe, String owner, String needs, String starts) implements Reply {}

    /** It was tested, and people have to decide. */
    record Proposed(Proposal proposal, Approvals.Standing standing) implements Reply {}
}

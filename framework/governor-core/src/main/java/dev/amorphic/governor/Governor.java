package dev.amorphic.governor;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The governor, seen from its callers. Presumed remote: every call has a deadline and returns a
 * value; failures are results, not exceptions. The same interface is served in-process or by a
 * separate governor service. It proposes; a human approves. It makes a change only when a human has approved it: that
 * one change, or a whole move whose steps it then makes as each earns its evidence ({@link #approveWholeMove}).
 */
public interface Governor {

    /** Looks at the system now and proposes the next address table, or a change to a recipe, if a rule says so. */
    ProposeResult propose(Duration timeout);

    /**
     * Applies a proposal a human has approved, if the system hasn't moved on since. {@code by} names who approved it,
     * for the record of decisions; null if not said.
     */
    ApproveResult approve(String proposalId, String by, Duration timeout);

    default ApproveResult approve(String proposalId, Duration timeout) {
        return approve(proposalId, null, timeout);
    }

    Optional<Proposal> proposal(String proposalId);

    /**
     * Applies a proposal as {@link #approve} does, and approves the rest of its move in advance
     * ({@link Proposal#wholeMove}): a version answering a few customers, then more, then everyone. Refused for a
     * proposal that isn't part of one, and while another whole move is approved.
     */
    ApproveResult approveWholeMove(String proposalId, String by, Duration timeout);

    /**
     * Makes the next step of the whole move that is approved, if its evidence is in. Whoever runs the governor calls this
     * again and again; with nothing approved it does nothing. The approval ends when the move is finished, when one
     * answer differs, when a person withdraws the version, or when the rules or the routing change under it.
     */
    CarriedOn carryOn(Duration timeout);

    /** Takes back the approval of a whole move: where calls go stays as it is, and each step is asked for again. */
    CarriedOn takeBack(String by, Duration timeout);

    sealed interface ProposeResult permits Proposed, Waiting, Holding, NoChange, Unavailable {}

    /** A proposal, waiting for a human to approve it. */
    record Proposed(Proposal proposal) implements ProposeResult {}

    /** Not proposing yet: the inventory isn't ready, or a rule's evidence gate isn't met. */
    record Waiting(List<String> reasons) implements ProposeResult {}

    /** A rule says hold: nothing should move, and why. */
    record Holding(String rule, String why, List<String> details) implements ProposeResult {}

    /** No rule applies to the current situation. */
    record NoChange(String reason) implements ProposeResult {}

    /** The governor couldn't look at the system (inventory, catalogue or rules unavailable). */
    record Unavailable(String reason) implements ProposeResult {}

    sealed interface ApproveResult permits Applied, Changed, NeedsRebuild, Rejected {}

    /** A catalogue change appended: {@code catalogue} (its name) is now at {@code changeNumber}. */
    record Changed(String catalogue, String changeNumber, Proposal proposal) implements ApproveResult {}

    /** Applied without a restart: the address table is now at {@code generation}. */
    record Applied(long generation, Proposal proposal) implements ApproveResult {}

    /** Can't be applied to the running app (it needs code the app wasn't built with); {@code how} says what to do. */
    record NeedsRebuild(Proposal proposal, String how) implements ApproveResult {}

    /** Not applied, and why (unknown proposal, the table moved on, or the app refused it). */
    record Rejected(String reason) implements ApproveResult {}

    sealed interface CarriedOn permits NothingApproved, StillWaiting, Moved, Ended {}

    /** No whole move is approved. */
    record NothingApproved() implements CarriedOn {}

    /** A whole move is approved, and its next step isn't made yet, and why. */
    record StillWaiting(List<String> reasons) implements CarriedOn {}

    /** The next step is made: the table is live at the given generation. {@code finished} if it was the last. */
    record Moved(long generation, Proposal proposal, boolean finished) implements CarriedOn {}

    /** The approval has ended before the move was finished, and why. Nothing else was changed. */
    record Ended(String why) implements CarriedOn {}
}

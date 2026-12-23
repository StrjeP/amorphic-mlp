package dev.amorphic.expectation;

import java.util.Locale;

/**
 * What an expectation's policies may do. The happy path delivers, or for a recipe on trial proposes promotion; the
 * unhappy path takes one or more of a fixed set of six, which the governor knows how to carry out.
 */
public enum Action {
    /** Count the cycle as delivered. */
    DELIVER(true),
    /** For a recipe on trial: the cycle counts towards proposing it be published. */
    PROMOTE(true),
    /**
     * Do the same thing again, where that may be all it needs, a limited number of times ({@link Expectation.Again}). It
     * chooses nothing new, so nobody has to approve it.
     */
    TRY_AGAIN(false),
    /** Record the breach and tell the owners. */
    TELL_OWNERS(false),
    /** Stop: a recipe on trial stops counting towards promotion, or what is live stays as it is. */
    HOLD(false),
    /** Withdraw a recipe on trial, with the evidence as the reason. */
    WITHDRAW(false),
    /** Propose the publishing change in reverse, back to what served before. */
    FALL_BACK(false),
    /** Put the problem and its evidence in front of a person. */
    HAND_TO_PERSON(false);

    private final boolean happy;

    Action(boolean happy) {
        this.happy = happy;
    }

    /** Whether this action belongs on the happy path. */
    public boolean happy() {
        return happy;
    }

    /** The word for it: {@code tell-owners}. */
    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** The action named {@code word}. */
    public static Action of(String word) {
        for (Action a : values()) {
            if (a.word().equals(word)) {
                return a;
            }
        }
        throw new IllegalArgumentException("'" + word + "' isn't an action an expectation can take; the actions are"
                + " deliver, promote, try-again, tell-owners, hold, withdraw, fall-back and hand-to-person");
    }
}

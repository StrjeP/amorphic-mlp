package dev.amorphic.expectation;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Something late, as whoever rests on it hears of it: what happened, and nothing of what it means for them.
 *
 * @param expectation the address of the one the trouble started with, however far away
 * @param what        what that one is, in words
 * @param says        the last word on when it will come, or null if there is none
 * @param until       when what is late may be here, or null where nobody can say
 */
public record Delay(String expectation, String what, String says, Instant until) {

    /** The one that lasts longest: one that nobody can say the end of, before any other. */
    public static Optional<Delay> worst(List<Delay> delays) {
        return delays.stream().reduce((a, b) -> a.until() == null || b.until() != null && !b.until().isAfter(a.until()) ? a : b);
    }
}

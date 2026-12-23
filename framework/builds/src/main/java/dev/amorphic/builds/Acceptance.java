package dev.amorphic.builds;

import java.time.LocalDate;

/**
 * A person knowingly leaves a build running that a notice is about, until a date. It is for that build only, so a
 * changed one is asked about afresh, and it ends by itself: nobody has to remember to take it back.
 *
 * @param notice  the notice it is about
 * @param service what runs the build
 * @param build   the hash of the build left running
 * @param risk    what may happen, in words
 * @param by      who accepted it
 * @param on      the day they did
 * @param until   the last day it holds
 */
public record Acceptance(String notice, String service, String build, String risk, String by, LocalDate on,
        LocalDate until) {

    public Acceptance {
        if (by == null || by.isBlank()) {
            throw new IllegalArgumentException("A risk is accepted by somebody, by name");
        }
        if (risk == null || risk.isBlank()) {
            throw new IllegalArgumentException("The risk accepted must be said");
        }
        if (!until.isAfter(on)) {
            throw new IllegalArgumentException("A risk is accepted until a later day than " + on + ", not " + until);
        }
    }

    public boolean holds(LocalDate today) {
        return !today.isBefore(on) && !today.isAfter(until);
    }
}

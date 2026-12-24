package dev.amorphic.concierge;

/**
 * How far a caller will let the system go to find an answer (spec 09, section 4), in one word. Each takes longer than the one
 * before, and usually costs more. Nothing is ever started or built by surprise.
 */
public enum Accept {
    /** One thing that fits, and is running. */
    SINGLE,
    /** Several parts joined, already running. This is what a caller that says nothing gets. */
    RUNNING,
    /** A recipe that was approved before, and only has to be started. */
    KNOWN,
    /** A new recipe, which has to be proposed, tested and approved. */
    NEW;

    /** Whether a caller that says this will go as far as {@code other}. */
    public boolean reaches(Accept other) {
        return compareTo(other) >= 0;
    }

    /** The word itself: {@code single}, {@code running}, {@code known} or {@code new}. */
    public String word() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Accept of(String word) {
        for (Accept a : values()) {
            if (a.word().equals(word)) {
                return a;
            }
        }
        throw new IllegalArgumentException("a caller accepts single, running, known or new, not '" + word + "'");
    }
}

package dev.amorphic.addressing;

import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Who may have a version, and for what: its {@link Stage} (how far it has come) and its {@code callers} (who may see
 * it at that stage; empty means any caller). A caller has a version only when both allow it. A version that says
 * nothing is {@link #EVERYONE}, so content written before visibility existed resolves as it always did.
 */
public record Visibility(Stage stage, Set<String> callers) {

    /** How far a version has come, in order. Each step forward is earned by evidence and approved. */
    public enum Stage {
        /** Stored, but only its listed callers may have it (for example, a recipe the planner just made). */
        PRIVATE,
        /** May be compared beside what serves (a shadow), never served. */
        SHADOW,
        /** May serve a share of calls when the routing makes it the canary, and may still be compared. */
        CANARY,
        /** May serve any request. */
        EVERYONE
    }

    /** The part a request asks a version to play. */
    public enum Use {
        /** To serve the request: the plain case. */
        SERVE,
        /** To serve as the canary, for the share of calls the routing gives it. */
        CANARY,
        /** To be compared with what serves, its answer never used. */
        SHADOW
    }

    public static final Visibility EVERYONE = new Visibility(Stage.EVERYONE, Set.of());

    public Visibility {
        Objects.requireNonNull(stage, "a visibility needs a stage");
        callers = callers == null ? Set.of() : Set.copyOf(callers);
        if (stage == Stage.PRIVATE && callers.isEmpty()) {
            throw new IllegalArgumentException("a private version must name the callers who may have it");
        }
    }

    public static Visibility privateTo(String... callers) {
        return new Visibility(Stage.PRIVATE, Set.of(callers));
    }

    /**
     * Whether {@code caller} (an identity, or null for a caller who doesn't say) may have this version to {@code use}.
     * Its callers must include the caller, when it names any; then a private version may be had for any use by them,
     * a shadow only to compare, a canary to serve as canary or to compare, and everyone's for anything.
     */
    public boolean allows(String caller, Use use) {
        if (!callers.isEmpty() && (caller == null || !callers.contains(caller))) {
            return false;
        }
        return switch (stage) {
            case PRIVATE, EVERYONE -> true;
            case SHADOW -> use == Use.SHADOW;
            case CANARY -> use == Use.CANARY || use == Use.SHADOW;
        };
    }

    @Override
    public String toString() {
        return stage.name().toLowerCase() + (callers.isEmpty() ? "" : " to " + String.join(", ", new TreeSet<>(callers)));
    }
}

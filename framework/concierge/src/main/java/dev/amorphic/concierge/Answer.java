package dev.amorphic.concierge;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import java.time.Instant;
import java.util.List;

/**
 * What the Concierge says (spec 07, section 6): where to go, that there is nowhere, or that it can't tell. A no is an
 * answer like the others. Nothing is quietly put in place of what was asked for.
 */
public sealed interface Answer {

    Request request();

    /** Anything the caller should know besides, such as that what it asked for was withdrawn. */
    List<String> warnings();

    /**
     * Use this one. The caller makes the call itself, and checks that who answers is who it was sent to: things may
     * have changed since.
     *
     * @param instance who runs it, as it said when last asked; null for one inside the program
     * @param where    the URL it is reached at; null for one inside the program
     * @param access   the usual way to call it: with an envelope, or through an adapter; null if the catalogue doesn't say
     * @param ways     every way to call it there, the usual one first; empty for one inside the program, since nobody
     *                 outside can call that
     * @param why      why it was chosen, in words
     * @param others   the other versions there are, each with the reason it wasn't chosen
     * @param lookedAt when the system was last looked at
     */
    record Directions(Request request, Address version, String instance, String where, Catalogue.Access access,
            List<Catalogue.Access> ways, String why, List<RuledOut> others, Instant lookedAt, List<String> warnings)
            implements Answer {

        /** Directions to a version that can be called in one way. */
        public Directions(Request request, Address version, String instance, String where, Catalogue.Access access,
                String why, List<RuledOut> others, Instant lookedAt, List<String> warnings) {
            this(request, version, instance, where, access, where == null || access == null ? List.of() : List.of(access),
                    why, others, lookedAt, warnings);
        }

        public Directions {
            ways = List.copyOf(ways);
            others = List.copyOf(others);
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * Nothing running meets the request.
     *
     * @param others every version there is, each with the reason it was ruled out; empty if none goes by that name
     */
    record NoMatch(Request request, String why, List<RuledOut> others, Instant lookedAt, List<String> warnings)
            implements Answer {

        public NoMatch {
            others = List.copyOf(others);
            warnings = List.copyOf(warnings);
        }
    }

    /** It can't tell, because it couldn't find out what is running. */
    record CannotTell(Request request, String why, List<String> warnings) implements Answer {

        public CannotTell {
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * A version that wasn't chosen, and the first reason why not.
     *
     * @param failed for {@link Reason#ASKED_FOR_SOMETHING_ELSE}, each part of the request it doesn't meet, as written
     *               there: {@code @1.0}, {@code oven=gas}. Otherwise empty
     * @param why    in words, to put after the version's name
     */
    record RuledOut(Address version, Reason reason, List<String> failed, String why) {

        public RuledOut {
            failed = List.copyOf(failed);
        }
    }

    /** Why a version wasn't chosen, in the order they are looked at. */
    enum Reason {
        /** It doesn't meet the request's constraints. */
        ASKED_FOR_SOMETHING_ELSE,
        /** This caller may not have it. */
        NOT_FOR_THIS_CALLER,
        /** It isn't built yet. */
        PLANNED,
        /** It was withdrawn, and wasn't asked for exactly. */
        WITHDRAWN,
        /** Nothing has answered as this version and is still there. */
        NOT_RUNNING,
        /** It runs, but it has never been the serving one: it is on trial, or not in use at all. */
        NEVER_SERVED,
        /** It would do, but another was better. */
        ANOTHER_IS_BETTER
    }
}

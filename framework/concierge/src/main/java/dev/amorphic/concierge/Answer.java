package dev.amorphic.concierge;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Catalogue;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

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
     * @param access   how to call it: the way the caller said it would ask, or else the usual one, which is with an
     *                 envelope or through an adapter; null if the catalogue doesn't say
     * @param ways     every way to call it there, the usual one first; empty for one inside the program, since nobody
     *                 outside can call that
     * @param through  the recipe of parts that whatever answers there was made from, with the version inside it; null if the
     *                 version answers for itself
     * @param why      why it was chosen, in words
     * @param others   the other versions there are, each with the reason it wasn't chosen
     * @param lookedAt when the system was last looked at
     */
    record Directions(Request request, Address version, String instance, String where, Catalogue.Access access,
            List<Catalogue.Access> ways, @JsonInclude(JsonInclude.Include.NON_NULL) Address through, String why, List<RuledOut> others,
            Instant lookedAt, List<String> warnings) implements Answer {

        /** Directions to a version that can be called in one way. */
        public Directions(Request request, Address version, String instance, String where, Catalogue.Access access,
                String why, List<RuledOut> others, Instant lookedAt, List<String> warnings) {
            this(request, version, instance, where, access, where == null || access == null ? List.of() : List.of(access),
                    null, why, others, lookedAt, warnings);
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
     * @param others  every version there is, each with the reason it was ruled out; empty if none goes by that name
     * @param couldBe what could be put together to meet it, the best first; empty if nothing could
     */
    record NoMatch(Request request, String why, List<RuledOut> others, List<Suggestion> couldBe, Instant lookedAt,
            List<String> warnings) implements Answer {

        /** A no with nothing to suggest. */
        public NoMatch(Request request, String why, List<RuledOut> others, Instant lookedAt, List<String> warnings) {
            this(request, why, others, List.of(), lookedAt, warnings);
        }

        public NoMatch {
            couldBe = List.copyOf(couldBe);
            others = List.copyOf(others);
            warnings = List.copyOf(warnings);
        }

        /**
         * How far the caller would have to let the system go for something that is known how to make. Empty if nothing is, or
         * if it said that already.
         */
        public Optional<Accept> further() {
            return couldBe.stream().filter(s -> s.recipe() != null).map(Suggestion::takes).min(Comparator.naturalOrder())
                    .filter(a -> !request.accept().reaches(a));
        }
    }

    /** It can't tell, because it couldn't find out what is running. */
    record CannotTell(Request request, String why, List<String> warnings) implements Answer {

        public CannotTell {
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * Two parts that would meet the request together (spec 09): a version that does the work, and a front, which is asked
     * in the way the caller wants and passes it on. It is only a possibility. Nobody has proposed, tested or approved it,
     * and nothing has been started.
     *
     * @param worker   the version that does the work; it is running, and this caller may have it
     * @param where    the URL it is reached at; null for one inside the program. With {@code ready}, where something made from
     *                 that runs already; null if nothing does
     * @param asked    how the front would be asked: what the request said
     * @param passesOn how the front would ask the worker; null for one inside the program, which the front would have to
     *                 have inside it too
     * @param recipe   the recipe that says how to put the two together; null if nobody has written one
     * @param ready    that recipe filled with this very version, if somebody has approved it before; otherwise null
     */
    record Suggestion(Address worker, String where, String asked, String passesOn, Address recipe, Address ready) {

        /** Two parts that nobody has written a recipe for. */
        public Suggestion(Address worker, String where, String asked, String passesOn) {
            this(worker, where, asked, passesOn, null, null);
        }

        /** How far a caller has to let the system go to have it. */
        public Accept takes() {
            return ready == null ? Accept.NEW : where == null ? Accept.KNOWN : Accept.RUNNING;
        }

        /** What it is made of, in words. */
        public String inWords() {
            if (ready != null) {
                return worker + ", as " + ready + ", which " + (where == null ? "is approved and has to be started" : "is running at " + where);
            }
            if (recipe != null) {
                return worker + ", made into something that is asked " + Request.asked(asked) + " by following " + recipe;
            }
            return worker + (where == null ? "" : " at " + where) + ", behind something that is asked "
                    + Request.asked(asked) + " and " + (passesOn == null ? "runs it inside"
                            : "passes it on " + Request.asked(passesOn));
        }
    }

    /**
     * A version that wasn't chosen, and the first reason why not.
     *
     * @param failed for {@link Reason#ASKED_FOR_SOMETHING_ELSE}, each part of the request it doesn't meet, as written
     *               there: {@code @1.0}, {@code oven=gas}. For {@link Reason#SOMEBODY_ELSES}, each instance that would do, the
     *               one {@code why} is about first. For {@link Reason#ASKED_ANOTHER_WAY}, how the caller would ask: {@code rest}.
     *               For {@link Reason#SOMEWHERE_ELSE}, the place it had to be in. Otherwise empty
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
        /** It isn't where the caller said it had to be, or nobody knows where it is. */
        SOMEWHERE_ELSE,
        /**
         * It would do, but can't be asked in the way the caller said. This is looked at after the rest, because it is the
         * one thing that a part put in front could change.
         */
        ASKED_ANOTHER_WAY,
        /** It could be asked in that way, but only inside something that belongs to somebody who hasn't agreed to share it. */
        SOMEBODY_ELSES,
        /** It would do, but another was better. */
        ANOTHER_IS_BETTER
    }
}

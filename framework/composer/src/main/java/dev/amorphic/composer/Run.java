package dev.amorphic.composer;

import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.access.Reply;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * One run (spec 04, sections 5 and 6): the outcome request, the reply, and every step with its calls.
 * {@code completed} finishes once every comparison is in, the shadow result (if any) is worked out and the topology
 * is recorded. The caller gets its answer without waiting for it.
 *
 * @param failure set when a step answered with an error; {@code reply} is then an error naming it
 * @param took    how long the steps took, from the first call to the reply (comparisons run after, so aren't in it)
 */
public record Run(Envelope request, Recipe recipe, long generation, Envelope reply, Failure failure,
        List<StepRun> steps, CompletableFuture<Completed> completed, Duration took) {

    /**
     * How many calls the steps made: one per step, or one per item of a fan-out (a passed-through item makes none). A step
     * that needed another recipe's result counts the calls made for it.
     */
    public int calls() {
        return steps.stream().flatMap(s -> s.calls().stream()).mapToInt(c -> c.made() == null ? 1 : c.made().calls()).sum();
    }

    public boolean failed() {
        return failure != null;
    }

    /** The quality facts the steps reported, each stamped with who measured it; the reply carries them. */
    public dev.amorphic.envelope.Quality quality() {
        return dev.amorphic.envelope.Quality.from(reply).orElse(dev.amorphic.envelope.Quality.NONE);
    }

    /** The outcome's result: the last step's output. */
    public JsonNode result() {
        return reply.primary().body();
    }

    public StepRun step(String name) {
        return steps.stream().filter(s -> s.step().name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no step '" + name + "' ran"));
    }

    /**
     * One step as it ran. For a fan-out, {@code items} are what it ran over and {@code output} is the list of
     * results in the same order; a passed-through item has no call.
     */
    public record StepRun(Recipe.Step step, Router.Route route, JsonNode output, List<JsonNode> items,
            List<Call> calls) {

        /** The call for item {@code i} of a fan-out, if one was made. */
        public java.util.Optional<Call> callFor(int i) {
            return calls.stream().filter(c -> c.item() == i).findFirst();
        }
    }

    /**
     * One call a step made. {@code item} is its index in a fan-out, or -1. {@code answered} is who served it: what
     * the reply says, or who the handshake found. {@code compared} is null when the route has no comparison. {@code made} is the run that made
     * the answer, for a step that needed another recipe's result (null for any other).
     */
    public record Call(Recipe.Step step, int item, Envelope request, Reply reply, InstanceRef answered,
            CompletableFuture<Compared> compared, Run made) {

        public Call(Recipe.Step step, int item, Envelope request, Reply reply, InstanceRef answered,
                CompletableFuture<Compared> compared) {
            this(step, item, request, reply, answered, compared, null);
        }

        /** Whether something ran beside it to compare: the route's other leg, or a step of the recipe that made it. */
        boolean isCompared() {
            return compared != null;
        }
    }

    /** The comparison leg's answer: a reply, or the error that stopped it. {@code answered} is who it was. */
    public record Compared(Reply reply, InstanceRef answered, String error) {

        public boolean ok() {
            return error == null;
        }
    }

    /**
     * After every comparison is in. {@code topology} is the run's topology, or null when none is recorded.
     * {@code shadowResult} is what the outcome would have been on the compared legs' answers (spec 04, section 8),
     * or null when nothing was compared; {@code shadowError} says why there is none, if a comparison failed.
     * {@code shadowCalls} are the later steps run again on those answers. {@code departures} are the steps served by
     * another version than the one the recipe's plan chose (empty when the recipe has no plan, or the run followed
     * it).
     */
    public record Completed(Address topology, JsonNode shadowResult, String shadowError, List<Call> shadowCalls,
            List<Departure> departures, RecipeShadow recipeShadow) {

        public Completed(Address topology, JsonNode shadowResult, String shadowError, List<Call> shadowCalls) {
            this(topology, shadowResult, shadowError, shadowCalls, List.of(), null);
        }

        public Completed(Address topology, JsonNode shadowResult, String shadowError, List<Call> shadowCalls,
                List<Departure> departures) {
            this(topology, shadowResult, shadowError, shadowCalls, departures, null);
        }

        public Completed {
            departures = departures == null ? List.of() : List.copyOf(departures);
        }

        public boolean compared() {
            return shadowResult != null || shadowError != null;
        }

        /** Whether every step was served by the version its plan chose. True for a recipe without a plan. */
        public boolean followedPlan() {
            return departures.isEmpty();
        }
    }

    /**
     * A shadow recipe run beside the served one (spec 04, section 10): {@code run} is its run (its own request,
     * caused by the outcome request), and {@code result} what the outcome would have been on it, or {@code error} why
     * it gave none. A run that a step stopped is here with its failure and what its steps found; {@code run} is null only
     * where there was no run to speak of. {@code completed} is its own recording: its topology and its departures from its plan.
     */
    public record RecipeShadow(Recipe recipe, Run run, JsonNode result, String error, Completed completed) {

        public boolean ok() {
            return error == null;
        }
    }

    /**
     * A step that didn't run as planned: the plan chose {@code planned}, but the routing served it with
     * {@code resolved}, in the part {@code role} (serving or canary). {@code resolved} is within what the step asks
     * for, so it keeps the contract; but it isn't what was planned, so it is evidence, like a shadow that disagrees:
     * the routing has moved on since the run started, or a canary took the call.
     */
    public record Departure(String step, Address planned, Address resolved, String role) {}

    /** The step that answered with an error, the item (or -1), and the reason it gave. */
    public record Failure(String step, int item, String reason) {}
}

package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.pipeline.data.DatasetStore;

/**
 * One team's step, run in the app as a local capability (decision 12). It is sent a dataset by reference and
 * replies with one, plus the {@link Work} it did. A check that finds a problem stops the run: it replies with an
 * error naming what it found.
 */
abstract class TeamStep implements Handler {

    static final Address ORDERS = Address.parse("pkg:schema/orders@1.0");

    protected final DatasetStore store;

    TeamStep(DatasetStore store) {
        this.store = store;
    }

    /**
     * Does the step's work on the request body; fills {@code reply}, adds to {@code facts} what it measured on the data
     * (slice 5: each step checks at run time what it ensures), and returns the work done.
     */
    abstract Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts);

    /** The schema of the reply's primary aspect. */
    Address replySchema() {
        return ORDERS;
    }

    @Override
    public final Envelope handle(Envelope request) {
        ObjectNode reply = Envelope.body();
        List<Quality.Fact> facts = new java.util.ArrayList<>();
        try {
            Work work = run(request.primary().body(), reply, facts);
            reply.set(Work.FIELD, work.json());
            return new Quality(facts).on(Envelope.reply(request, new Aspect(replySchema(), reply)));
        } catch (Refused e) {
            // A check that fails says what it measured: the run carries it.
            return new Quality(facts).on(Envelope.error(request, e.getMessage()));
        } catch (RuntimeException e) {
            return Envelope.error(request, e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    static String text(JsonNode body, String field) {
        JsonNode v = body.get(field);
        if (v == null || !v.isTextual() || v.asText().isBlank()) {
            throw new Refused("the request has no '" + field + "'");
        }
        return v.asText();
    }

    /** Where a team stages a night's orders, for its own reruns. */
    static String staging(String team, String night) {
        return "staging/" + team + "/" + night + "/orders.csv";
    }

    /** A step that won't go on: a check that failed, or a request it can't work on. */
    static final class Refused extends RuntimeException {
        Refused(String message) {
            super(message);
        }
    }
}

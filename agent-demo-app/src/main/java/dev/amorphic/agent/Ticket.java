package dev.amorphic.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.envelope.Envelope;

/**
 * One ticket of the eval set. A step is only ever sent what the shop would have: when it came, the message and the
 * order's record ({@link #seen()}), never the answer.
 *
 * @param order    the shop's record of the order, or null when the customer gave none
 * @param answer   the right answer, written by hand from the policy
 * @param unsteady whether a model may answer it differently on different runs, so it is recorded three times
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Ticket(String id, String slice, String received, String message, JsonNode order, Answer answer,
        boolean unsteady) {

    /** @param clause the clause the decision rests on, or null when none applies */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Answer(String category, String decision, Integer clause) {}

    private static final int UNSTEADY_RUNS = 3;

    public int runs() {
        return unsteady ? UNSTEADY_RUNS : 1;
    }

    public ObjectNode seen() {
        ObjectNode seen = Envelope.body();
        seen.put("received", received);
        seen.put("message", message);
        seen.set("order", order == null || order.isNull() ? seen.nullNode() : order.deepCopy());
        return seen;
    }
}

package dev.amorphic.agent;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.envelope.Envelope;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * One ticket, of the eval set or a live one. A step is only ever sent what the shop would have: when it came, the message and the
 * order's record ({@link #seen()}), never the answer.
 *
 * @param order    the shop's record of the order, or null when the customer gave none
 * @param slice    the kind of ticket it is, or null for a live one, which nobody has sorted
 * @param answer   the right answer, written by hand from the policy, or null for a live ticket: nobody knows it
 * @param unsteady whether a model may answer it differently on different runs, so it is recorded three times
 * @param facts    what a careful reader takes from the message, by hand, or null for a live ticket; no step of the pipeline sees it
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Ticket(String id, String slice, String received, String message, JsonNode order, Answer answer,
        boolean unsteady, JsonNode facts) {

    /** @param clause the clause the decision rests on, or null when none applies */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Answer(String category, String decision, Integer clause) {}

    private static final int UNSTEADY_RUNS = 3;

    public int runs() {
        return unsteady ? UNSTEADY_RUNS : 1;
    }

    /** How many days after delivery the customer wrote, or null when nothing was delivered or they gave no order. */
    Long days() {
        JsonNode delivered = order == null ? null : order.get("delivered");
        return delivered == null || delivered.isNull() ? null
                : ChronoUnit.DAYS.between(LocalDate.parse(delivered.asText()), LocalDate.parse(received));
    }

    public ObjectNode seen() {
        ObjectNode seen = Envelope.body();
        seen.put("received", received);
        seen.put("message", message);
        seen.set("order", order == null || order.isNull() ? seen.nullNode() : order.deepCopy());
        return seen;
    }
}

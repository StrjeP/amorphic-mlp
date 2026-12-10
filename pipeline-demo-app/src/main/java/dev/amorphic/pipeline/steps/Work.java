package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.envelope.Envelope;

/**
 * What one step cost: passes over the orders and copies staged, with the rows and bytes behind them. Every team
 * step puts this in its reply, and a run adds them up. Slice 2 moves this into the framework as evidence; for now
 * it is the demo's own.
 *
 * @param passes       whole reads of the orders: 1 for every step here
 * @param copies       staged copies written: a step that stages for its own reruns writes one
 * @param staged       where the staged copy was written, or null if the step staged nothing
 */
public record Work(int passes, int copies, long rowsRead, long rowsWritten, long bytesRead, long bytesWritten,
        String staged) {

    public static final String FIELD = "work";

    ObjectNode json() {
        ObjectNode n = Envelope.body().put("passes", passes).put("copies", copies).put("rows_read", rowsRead)
                .put("rows_written", rowsWritten).put("bytes_read", bytesRead).put("bytes_written", bytesWritten);
        if (staged != null) {
            n.put("staged", staged);
        }
        return n;
    }

    /** The work recorded in a step's reply body, or none if it records none. */
    public static Work from(JsonNode reply) {
        JsonNode w = reply == null ? null : reply.get(FIELD);
        if (w == null) {
            return new Work(0, 0, 0, 0, 0, 0, null);
        }
        return new Work(w.path("passes").asInt(), w.path("copies").asInt(), w.path("rows_read").asLong(),
                w.path("rows_written").asLong(), w.path("bytes_read").asLong(), w.path("bytes_written").asLong(),
                w.hasNonNull("staged") ? w.get("staged").asText() : null);
    }
}

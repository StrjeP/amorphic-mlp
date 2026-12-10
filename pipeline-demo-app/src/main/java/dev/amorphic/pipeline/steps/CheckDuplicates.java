package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;

/** A team's own duplicate check: passes the orders on untouched, or stops the run. */
final class CheckDuplicates extends TeamStep {

    CheckDuplicates(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply) {
        String ref = text(request, "orders");
        DatasetStore.Read read = store.read(ref);
        OrderChecks.noDuplicates(read.table(), ref);
        reply.put("orders", ref);
        return new Work(1, 0, read.table().size(), 0, read.bytes(), 0, null);
    }
}

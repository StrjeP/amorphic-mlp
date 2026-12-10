package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;

/** A team's own field check: passes the orders on untouched, or stops the run. */
final class CheckFields extends TeamStep {

    CheckFields(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String ref = text(request, "orders");
        DatasetStore.Read read = store.read(ref);
        OrderChecks.Measured m = OrderChecks.fields(read.table(), ref);
        facts.add(m.fact(ref, "complete"));
        m.orRefuse();
        reply.put("orders", ref);
        return new Work(1, 0, read.table().size(), 0, read.bytes(), 0, null);
    }
}

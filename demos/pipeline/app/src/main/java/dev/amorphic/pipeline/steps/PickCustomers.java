package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;

/**
 * Enrichment: picks the customer list to join the night's orders to, by name where it landed. It reads the list to
 * be sure it is there, but no orders, and stages nothing.
 */
final class PickCustomers extends TeamStep {

    static final String LIST = "customers.csv";

    PickCustomers(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        text(request, "night");
        Table customers = store.reference(LIST);
        customers.column("customer_id");
        customers.column("region");
        reply.put("customers", LIST);
        return new Work(0, 0, customers.size(), 0, 0, 0, null);
    }
}

package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.HashMap;
import java.util.Map;

/** Enrichment: joins each order to its customer's region, and stages the result. */
final class JoinCustomers extends TeamStep {

    static final String UNKNOWN = "Unknown";

    JoinCustomers(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply) {
        String ref = text(request, "orders");
        String night = text(request, "night");
        Table customers = store.reference("customers.csv");
        int cid = customers.column("customer_id");
        int region = customers.column("region");
        Map<String, String> regions = new HashMap<>();
        customers.rows().forEach(r -> regions.put(r.get(cid), r.get(region)));

        DatasetStore.Read read = store.read(ref);
        Table in = read.table();
        int customer = in.column("customer_id");
        Table out = in.withColumn("region", r -> regions.getOrDefault(r.get(customer), UNKNOWN));
        String staged = staging("enrichment", night);
        long written = store.write(staged, out);
        reply.put("orders", staged);
        return new Work(1, 1, in.size(), out.size(), read.bytes(), written, staged);
    }
}

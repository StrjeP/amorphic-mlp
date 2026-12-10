package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.composer.Fusible;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Enrichment: joins each order to its customer's region, and stages the result. Version 2.0 is given the customer
 * list ({@code customers}); 1.0, withdrawn, read it without its contract saying so.
 */
final class JoinCustomers extends TeamStep implements Fusible {

    static final String UNKNOWN = "Unknown";

    JoinCustomers(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String ref = text(request, "orders");
        String night = text(request, "night");
        Map<String, String> regions = regions(request);

        DatasetStore.Read read = store.read(ref);
        Table in = read.table();
        int customer = in.column("customer_id");
        Table out = in.withColumn("region", r -> regions.getOrDefault(r.get(customer), UNKNOWN));
        String staged = staging("enrichment", night);
        long written = store.write(staged, out);
        reply.put("orders", staged);
        return new Work(1, 1, in.size(), out.size(), read.bytes(), written, staged);
    }

    /** Each customer's region, from the list it is given (2.0), or reads (1.0). */
    private Map<String, String> regions(JsonNode request) {
        // 1.0 read the list behind its contract's back; 2.0 is given it.
        Table customers = store.reference(request.hasNonNull("customers") ? text(request, "customers")
                : PickCustomers.LIST);
        int cid = customers.column("customer_id");
        int region = customers.column("region");
        Map<String, String> regions = new HashMap<>();
        customers.rows().forEach(r -> regions.put(r.get(cid), r.get(region)));
        return regions;
    }

    @Override
    public Part open(JsonNode request) {
        Map<String, String> regions = regions(request);
        return new InPass(store, request, replySchema(), "enrichment") {
            List<String> columns;

            @Override
            Stream<Row> each(Stream<Row> rows) {
                return rows.map(r -> {
                    if (columns == null) {
                        columns = new ArrayList<>(r.columns());
                        columns.add("region");
                    }
                    return r.with(columns, regions.getOrDefault(r.get("customer_id"), UNKNOWN));
                });
            }
        };
    }
}

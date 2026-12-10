package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.ArrayList;
import java.util.List;

/** Intake: lands the night's files from the shops, checks every row has the expected fields, and stages them. */
final class LandOrders extends TeamStep {

    LandOrders(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String night = text(request, "night");
        List<DatasetStore.Landed> files = store.landed("shops/" + night);
        if (files.isEmpty()) {
            throw new Refused("no shop has sent a file for " + night);
        }
        List<String> columns = files.get(0).table().columns();
        List<List<String>> rows = new ArrayList<>();
        long bytes = 0;
        for (DatasetStore.Landed f : files) {
            OrderChecks.Measured m = OrderChecks.fields(f.table(), f.name());
            if (m.problem() != null) {
                facts.add(m.fact("shops/" + night + "/" + f.name(), "complete"));
                m.orRefuse();
            }
            if (!f.table().columns().equals(columns)) {
                throw new Refused(f.name() + " has the columns " + f.table().columns() + ", not " + columns);
            }
            rows.addAll(f.table().rows());
            bytes += f.bytes();
        }
        Table orders = Table.of(columns, rows);
        String staged = staging("intake", night);
        long written = store.write(staged, orders);
        facts.add(Quality.Fact.of(staged, "complete", true, java.util.Map.of("rows_checked", (long) rows.size(),
                "rows_rejected", 0L)));
        reply.put("orders", staged);
        return new Work(1, 1, rows.size(), rows.size(), bytes, written, staged);
    }
}

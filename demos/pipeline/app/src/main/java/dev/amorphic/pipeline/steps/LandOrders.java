package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Intake: lands the night's files from the shops, checks every row has the expected fields, and stages them. */
final class LandOrders extends TeamStep {

    /** Whether every shop that owes a file for the night has sent one. */
    static final String EVERY_SHOP = "every-shop";

    private final Function<String, List<String>> missing;
    private final Function<String, Integer> owed;

    /**
     * @param owed    how many shops owe a file for a night: none until they are asked for one (act 3)
     * @param missing those of them whose file for a night hasn't come
     */
    LandOrders(DatasetStore store, Function<String, Integer> owed, Function<String, List<String>> missing) {
        super(store);
        this.owed = owed;
        this.missing = missing;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String night = text(request, "night");
        List<DatasetStore.Landed> files = store.landed("shops/" + night);
        int shops = owed.apply(night);
        if (shops > 0) {
            List<String> late = missing.apply(night);
            facts.add(Quality.Fact.of("shops/" + night, EVERY_SHOP, late.isEmpty(),
                    java.util.Map.of("files_owed", (long) shops, "files_missing", (long) late.size())));
            if (!late.isEmpty()) {
                throw new Refused("the night is held, since no file has come from " + String.join(" or ", late));
            }
        }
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

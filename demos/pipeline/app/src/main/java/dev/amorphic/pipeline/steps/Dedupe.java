package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.composer.Fusible;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** Cleaning: removes duplicate orders, keeping the first of each, and stages the result. It works row by row. */
final class Dedupe extends TeamStep implements Fusible {

    Dedupe(DatasetStore store) {
        super(store);
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String ref = text(request, "orders");
        String night = text(request, "night");
        DatasetStore.Read read = store.read(ref);
        Table in = read.table();
        int id = in.column("order_id");
        Set<String> seen = new HashSet<>();
        List<List<String>> kept = in.rows().stream().filter(r -> seen.add(r.get(id))).toList();
        String staged = staging("cleaning", night);
        long written = store.write(staged, Table.of(in.columns(), kept));
        facts.add(deduplicated(staged, in.size(), in.size() - kept.size()));
        reply.put("orders", staged).put("removed", in.size() - kept.size());
        return new Work(1, 1, in.size(), kept.size(), read.bytes(), written, staged);
    }

    /** Kept the first of each order: none is left twice, and this many were taken out. */
    private static Quality.Fact deduplicated(String dataset, long checked, long removed) {
        return Quality.Fact.of(dataset, "deduplicated", true, java.util.Map.of("rows_checked", checked,
                "duplicates_removed", removed));
    }

    @Override
    public Part open(JsonNode request) {
        return new InPass(store, request, replySchema(), "cleaning") {
            final Set<String> seen = new HashSet<>();

            @Override
            Stream<Row> each(Stream<Row> rows) {
                return rows.filter(r -> seen.add(r.get("order_id")));
            }

            @Override
            void fields(ObjectNode reply) {
                reply.put("removed", rowsIn - rowsOut);
                fact(deduplicated(inPass(), rowsIn, rowsIn - rowsOut));
            }
        };
    }
}

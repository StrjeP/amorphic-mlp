package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Reporting: sums the night's sales by region and publishes the daily sales report. */
final class SumByRegion extends TeamStep {

    static final Address REPORT = Address.parse("pkg:schema/daily-sales-report@1.0");

    SumByRegion(DatasetStore store) {
        super(store);
    }

    @Override
    Address replySchema() {
        return REPORT;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply) {
        String ref = text(request, "orders");
        String night = text(request, "night");
        DatasetStore.Read read = store.read(ref);
        Table in = read.table();
        int region = in.column("region");
        int amount = in.column("amount");
        Map<String, BigDecimal> sales = new TreeMap<>();
        Map<String, Integer> orders = new TreeMap<>();
        for (List<String> r : in.rows()) {
            sales.merge(r.get(region), new BigDecimal(r.get(amount)), BigDecimal::add);
            orders.merge(r.get(region), 1, Integer::sum);
        }
        List<List<String>> rows = new ArrayList<>();
        sales.forEach((k, v) -> rows.add(List.of(night, k, String.valueOf(orders.get(k)), v.toPlainString())));
        String report = "reports/daily-sales/" + night + ".csv";
        long written = store.write(report, Table.of(List.of("day", "region", "orders", "sales"), rows));
        reply.put("report", report).put("regions", rows.size());
        return new Work(1, 0, in.size(), rows.size(), read.bytes(), written, null);
    }
}

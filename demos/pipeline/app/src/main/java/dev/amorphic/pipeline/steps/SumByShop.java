package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reporting, in the simple pipeline ("One check too many"): adds up each shop's sales for the night. An order names its
 * shop, so this needs no other team, unlike {@link SumByRegion}.
 */
final class SumByShop extends TeamStep {

    SumByShop(DatasetStore store) {
        super(store);
    }

    @Override
    Address replySchema() {
        return SumByRegion.REPORT;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String night = text(request, "night");
        DatasetStore.Read read = store.read(text(request, "orders"));
        Table in = read.table();
        int shop = in.column("shop");
        int amount = in.column("amount");
        Map<String, BigDecimal> sales = new TreeMap<>();
        Map<String, Integer> orders = new TreeMap<>();
        in.rows().forEach(r -> {
            sales.merge(r.get(shop), new BigDecimal(r.get(amount)), BigDecimal::add);
            orders.merge(r.get(shop), 1, Integer::sum);
        });
        Table table = Table.of(List.of("day", "shop", "orders", "sales"), sales.entrySet().stream()
                .map(e -> List.of(night, e.getKey(), String.valueOf(orders.get(e.getKey())), e.getValue().toPlainString()))
                .toList());
        String report = "reports/daily-sales/" + night + "/" + Dataset.hash(table.text()).substring(0, 12) + ".csv";
        long written = store.write(report, table);
        reply.put("report", report);
        long counted = orders.values().stream().mapToLong(Integer::longValue).sum();
        facts.add(Quality.Fact.of(report, "complete", counted == in.size(),
                Map.of("rows_checked", (long) in.size(), "orders_counted", counted)));
        return new Work(1, 0, in.size(), table.size(), read.bytes(), written, null);
    }
}

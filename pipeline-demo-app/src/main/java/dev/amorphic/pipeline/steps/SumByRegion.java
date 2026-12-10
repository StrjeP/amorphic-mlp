package dev.amorphic.pipeline.steps;

import dev.amorphic.envelope.Quality;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Fusible;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Reporting: sums the night's sales by region and publishes the daily sales report. In a pass, it ends it. */
final class SumByRegion extends TeamStep implements Fusible {

    static final Address REPORT = Address.parse("pkg:schema/daily-sales-report@1.0");

    SumByRegion(DatasetStore store) {
        super(store);
    }

    @Override
    Address replySchema() {
        return REPORT;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String ref = text(request, "orders");
        String night = text(request, "night");
        DatasetStore.Read read = store.read(ref);
        Table in = read.table();
        int region = in.column("region");
        int amount = in.column("amount");
        Sums sums = new Sums();
        in.rows().forEach(r -> sums.add(r.get(region), r.get(amount)));
        List<List<String>> rows = sums.rows(night);
        String report = report(night);
        long written = store.write(report, Table.of(COLUMNS, rows));
        reply.put("report", report).put("regions", rows.size());
        facts.add(sums.counted(report, in.size()));
        return new Work(1, 0, in.size(), rows.size(), read.bytes(), written, null);
    }

    private static final List<String> COLUMNS = List.of("day", "region", "orders", "sales");

    private static String report(String night) {
        return "reports/daily-sales/" + night + ".csv";
    }

    /** Sales and orders by region, as the rows go by. */
    private static final class Sums {
        final Map<String, BigDecimal> sales = new TreeMap<>();
        final Map<String, Integer> orders = new TreeMap<>();

        void add(String region, String amount) {
            sales.merge(region, new BigDecimal(amount), BigDecimal::add);
            orders.merge(region, 1, Integer::sum);
        }

        /** The report counts every order it was sent, once: the orders by region add up to the rows read. */
        Quality.Fact counted(String report, long rows) {
            long counted = orders.values().stream().mapToLong(Integer::longValue).sum();
            return Quality.Fact.of(report, "complete", counted == rows, java.util.Map.of("rows_checked", rows,
                    "orders_counted", counted));
        }

        List<List<String>> rows(String night) {
            List<List<String>> rows = new ArrayList<>();
            sales.forEach((k, v) -> rows.add(List.of(night, k, String.valueOf(orders.get(k)), v.toPlainString())));
            return rows;
        }
    }

    @Override
    public Part open(JsonNode request) {
        String night = text(request, "night");
        return new InPass(store, request, replySchema(), "reporting") {
            String report;
            int regions;

            @Override
            Stream<Row> each(Stream<Row> rows) {
                return rows;
            }

            @Override
            public void end(Stream<?> rows) {
                Sums sums = new Sums();
                through(rows).forEach(r -> sums.add(((Row) r).get("region"), ((Row) r).get("amount")));
                List<List<String>> out = sums.rows(night);
                report = report(night);
                bytesWritten = store.write(report, Table.of(COLUMNS, out));
                regions = out.size();
                fact(sums.counted(report, rowsIn));
                rowsOut = regions;
            }

            @Override
            void fields(ObjectNode reply) {
                reply.put("report", report).put("regions", regions);
            }
        };
    }
}

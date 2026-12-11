package dev.amorphic.pipeline.steps;

import dev.amorphic.delivery.Dataset;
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

/**
 * Reporting: sums the night's sales by region and publishes the daily sales report. In a pass, it ends it.
 *
 * <p>Version 1.0 has a bug, found once the tills began sending refunds in the same files (2027): it counts a refund as
 * a sale. Version 1.1 subtracts it, and reads any of {@code true}, {@code yes} or {@code y} as a refund, since some
 * tills write it that way. Both count a refund as an order.
 */
final class SumByRegion extends TeamStep implements Fusible {

    static final Address REPORT = Address.parse("pkg:schema/daily-sales-report@1.0");

    private final java.util.concurrent.atomic.AtomicBoolean fault;
    private final boolean subtractsRefunds;

    SumByRegion(DatasetStore store, java.util.concurrent.atomic.AtomicBoolean fault, boolean subtractsRefunds) {
        super(store);
        this.fault = fault;
        this.subtractsRefunds = subtractsRefunds;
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
        int refund = in.columns().indexOf("refund");
        Sums sums = new Sums();
        in.rows().forEach(r -> sums.add(r.get(region), r.get(amount), refund < 0 ? null : r.get(refund)));
        List<List<String>> rows = sums.rows(night);
        Table table = Table.of(COLUMNS, rows);
        String report = report(night, table);
        long written = store.write(report, table);
        reply.put("report", report).put("regions", rows.size());
        facts.add(sums.counted(report, in.size()));
        return new Work(1, 0, in.size(), rows.size(), read.bytes(), written, null);
    }

    private static final List<String> COLUMNS = List.of("day", "region", "orders", "sales");

    /**
     * Where a report is written: under its night, named by its content's hash, so two recipes' reports never
     * overwrite each other, and the same report is stored once however many deliver it (slice 6).
     */
    private static String report(String night, Table table) {
        return "reports/daily-sales/" + night + "/" + Dataset.hash(table.text()).substring(0, 12) + ".csv";
    }

    /** Sales and orders by region, as the rows go by. */
    private final class Sums {
        final Map<String, BigDecimal> sales = new TreeMap<>();
        final Map<String, Integer> orders = new TreeMap<>();

        void add(String region, String amount, String refund) {
            BigDecimal paid = new BigDecimal(amount);
            boolean refunded = refund != null && java.util.Set.of("true", "yes", "y")
                    .contains(refund.strip().toLowerCase(java.util.Locale.ROOT));
            sales.merge(region, subtractsRefunds && refunded ? paid.negate() : paid, BigDecimal::add);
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
                List<?> passed = through(rows).toList();
                if (fault.get() && !passed.isEmpty()) {
                    passed = passed.subList(0, passed.size() - 1); // the forced fault: the pass's last order is lost
                }
                passed.forEach(r -> {
                    Row row = (Row) r;
                    sums.add(row.get("region"), row.get("amount"),
                            row.columns().contains("refund") ? row.get("refund") : null);
                });
                List<List<String>> out = sums.rows(night);
                Table table = Table.of(COLUMNS, out);
                report = report(night, table);
                bytesWritten = store.write(report, table);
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

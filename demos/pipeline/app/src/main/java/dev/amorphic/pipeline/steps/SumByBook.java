package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Fusible;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Stock: adds up the night's sales by shop and item (act 2). A refund is a book brought back: it counts as returned and
 * its amount comes off what was taken. In a pass, it ends it.
 */
final class SumByBook extends TeamStep implements Fusible {

    static final Address SALES = Address.parse("pkg:schema/sales-by-book@1.0");
    private static final List<String> COLUMNS = List.of("day", "shop", "item", "sold", "returned", "taken");
    private static final Set<String> REFUND = Set.of("true", "yes", "y");

    SumByBook(DatasetStore store) {
        super(store);
    }

    @Override
    Address replySchema() {
        return SALES;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String night = text(request, "night");
        DatasetStore.Read read = store.read(text(request, "orders"));
        List<String> columns = read.table().columns();
        Sums sums = new Sums();
        read.table().rows().forEach(r -> sums.add(new Row(columns, r)));
        long written = sums.write(night);
        sums.fields(reply);
        facts.add(sums.counted(read.table().size()));
        return new Work(1, 0, read.table().size(), sums.lines.size(), read.bytes(), written, null);
    }

    /** What one shop sold of one item. */
    private static final class Line {
        int sold;
        int returned;
        BigDecimal taken = new BigDecimal("0.00");
    }

    private final class Sums {
        final Map<List<String>, Line> lines = new TreeMap<>(java.util.Comparator.comparing((List<String> k) -> k.get(0))
                .thenComparing(k -> k.get(1)));
        long orders;
        String stored;

        void add(Row r) {
            if (!r.columns().contains("item") || !r.columns().contains("quantity")) {
                throw new Refused("the night's orders don't say what was sold: they have no 'item' and 'quantity'");
            }
            int quantity;
            try {
                quantity = Integer.parseInt(r.get("quantity"));
            } catch (NumberFormatException e) {
                throw new Refused("order " + r.get("order_id") + ": '" + r.get("quantity") + "' isn't how many");
            }
            Line line = lines.computeIfAbsent(List.of(r.get("shop"), r.get("item")), k -> new Line());
            BigDecimal amount = new BigDecimal(r.get("amount"));
            if (r.columns().contains("refund") && REFUND.contains(r.get("refund").strip().toLowerCase(Locale.ROOT))) {
                line.returned += quantity;
                line.taken = line.taken.subtract(amount);
            } else {
                line.sold += quantity;
                line.taken = line.taken.add(amount);
            }
            orders++;
        }

        /** Written under its night, named by its content's hash, as the report is. */
        long write(String night) {
            List<List<String>> rows = new ArrayList<>();
            lines.forEach((k, l) -> rows.add(List.of(night, k.get(0), k.get(1), String.valueOf(l.sold),
                    String.valueOf(l.returned), l.taken.toPlainString())));
            Table table = Table.of(COLUMNS, rows);
            stored = "sales/by-book/" + night + "/" + Dataset.hash(table.text()).substring(0, 12) + ".csv";
            return store.write(stored, table);
        }

        void fields(ObjectNode reply) {
            reply.put("sales", stored).put("items", lines.keySet().stream().map(k -> k.get(1)).distinct().count())
                    .put("sold", lines.values().stream().mapToInt(l -> l.sold).sum())
                    .put("returned", lines.values().stream().mapToInt(l -> l.returned).sum());
        }

        /** Every order it was sent was counted. */
        Quality.Fact counted(long rows) {
            return Quality.Fact.of(stored, "complete", orders == rows,
                    Map.of("rows_checked", rows, "orders_counted", orders));
        }
    }

    @Override
    public Part open(JsonNode request) {
        return new InPass(store, request, replySchema(), "stock") {
            private final Sums sums = new Sums();

            @Override
            Stream<Row> each(Stream<Row> rows) {
                return rows;
            }

            @Override
            public void end(Stream<?> rows) {
                through(rows).forEach(r -> sums.add((Row) r));
                bytesWritten = sums.write(text(request, "night"));
                rowsOut = sums.lines.size();
                fact(sums.counted(rowsIn));
            }

            @Override
            void fields(ObjectNode reply) {
                sums.fields(reply);
            }
        };
    }
}

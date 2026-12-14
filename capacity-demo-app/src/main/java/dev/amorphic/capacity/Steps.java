package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.envelope.Quality;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToLongFunction;

/**
 * The sales report's five steps, run in the app, and the customers' report's one, which starts a program of its own. The first keeps the orders as the shops
 * sent them; the next three each leave a working copy on the disk; the last writes the report. Data is passed by
 * reference: a step is sent where the orders are, never the rows. They read by name, so it makes no difference to them where the data is kept.
 */
final class Steps extends Parts {

    static final String ORDERS = "orders";
    static final String WORKING = "working-copies";
    static final String REPORTS = "daily-sales-report";
    static final String CUSTOMERS = "customer-spend";
    /** How many nights the customers' report covers, the last of them included. */
    static final int COVERS = 90;

    private static final Address ORDERS_SCHEMA = Address.parse("pkg:schema/orders@1.0");
    private static final Address REPORT_SCHEMA = Address.parse("pkg:schema/daily-sales-report@1.0");

    private static final Address CUSTOMERS_SCHEMA = Address.parse("pkg:schema/customer-spend@1.0");

    private final Store store;
    private final Shops shops;
    private final Job job;
    private final ToLongFunction<Address> memory;

    /** @param memory how much memory a program may use, in bytes, where it runs */
    Steps(Instance self, Store store, Shops shops, Job job, ToLongFunction<Address> memory) {
        this.job = job;
        this.memory = memory;
        this.store = store;
        this.shops = shops;
        add(self, "land-orders", ORDERS_SCHEMA, this::land);
        add(self, "gather-orders", ORDERS_SCHEMA, this::gather);
        add(self, "remove-duplicates", ORDERS_SCHEMA, this::removeDuplicates);
        add(self, "add-regions", ORDERS_SCHEMA, this::addRegions);
        add(self, "sum-by-region", REPORT_SCHEMA, this::sum);
        add(self, "total-by-customer", CUSTOMERS_SCHEMA, totalByCustomer(Job.ALL_AT_ONCE, Memory.PROGRAM));
        add(self, "total-by-customer", "1.1?lang=java", CUSTOMERS_SCHEMA, totalByCustomer(Job.BY_ROW, Memory.PROGRAM));
        add(self, "total-by-customer", "1.0?lang=java&size=large", CUSTOMERS_SCHEMA,
                totalByCustomer(Job.ALL_AT_ONCE, Memory.LARGE_PROGRAM));
    }

    private void land(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String folder = ORDERS + "/" + night(request);
        shops.sent(LocalDate.parse(night(request))).forEach((name, text) -> store.write(folder + "/" + name, text));
        reply.put("orders", folder);
    }

    private void gather(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        List<String> rows = new ArrayList<>();
        store.list(text(request, "orders")).forEach(f -> rows.addAll(rows(f)));
        reply.put("orders", copy(request, "gathered", Shops.HEADER, rows));
    }

    private void removeDuplicates(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        List<String> rows = rows(text(request, "orders"));
        Set<String> seen = new HashSet<>();
        List<String> once = rows.stream().filter(r -> seen.add(r.substring(0, r.indexOf(',')))).toList();
        String ref = copy(request, "without-duplicates", Shops.HEADER, once);
        facts.add(Quality.Fact.of(ref, "deduplicated", true,
                Map.of("rows", (long) once.size(), "removed", (long) (rows.size() - once.size()))));
        reply.put("orders", ref);
    }

    private void addRegions(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        Map<String, String> regions = shops.regions();
        List<String> rows = rows(text(request, "orders")).stream()
                .map(r -> r + "," + regions.getOrDefault(r.split(",")[2], "Unknown")).toList();
        reply.put("orders", copy(request, "with-regions", Shops.HEADER + ",region", rows));
    }

    private void sum(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        Map<String, BigDecimal> sales = new TreeMap<>();
        Map<String, Integer> orders = new TreeMap<>();
        for (String row : rows(text(request, "orders"))) {
            String[] r = row.split(",");
            sales.merge(r[5], new BigDecimal(r[4]), BigDecimal::add);
            orders.merge(r[5], 1, Integer::sum);
        }
        StringBuilder report = new StringBuilder("day,region,orders,sales\n");
        sales.forEach((region, total) -> report.append(String.join(",", night(request), region,
                orders.get(region).toString(), total.toPlainString())).append('\n'));
        String ref = REPORTS + "/" + night(request) + ".csv";
        store.write(ref, report.toString());
        reply.put("report", ref);
    }

    private Work totalByCustomer(String program, Address where) {
        return (request, reply, facts) -> totalByCustomer(program, where, request, reply, facts);
    }

    /**
     * Hands the last 90 nights' orders to the program, and keeps the report it makes. The file is named by its hash, so
     * two programs that make the same report write the same file.
     */
    private void totalByCustomer(String program, Address where, JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        LocalDate night = LocalDate.parse(night(request));
        List<Path> files = new ArrayList<>();
        int nights = 0;
        for (LocalDate d = night.minusDays(COVERS - 1); !d.isAfter(night); d = d.plusDays(1)) {
            List<String> sent = store.list(ORDERS + "/" + d);
            sent.forEach(f -> files.add(store.file(f)));
            nights += sent.isEmpty() ? 0 : 1;
        }
        if (store.list(ORDERS + "/" + night).isEmpty()) {
            throw new IllegalStateException("the orders for " + night + " aren't there, so it would be a day short");
        }
        Job.Made made = job.run(program, files, memory.applyAsLong(where));
        String ref = CUSTOMERS + "/" + night + "/" + Dataset.hash(made.report()).substring(0, 12) + ".csv";
        store.write(ref, made.report());
        facts.add(Quality.Fact.of(ref, "deduplicated", true, Map.of("rows", made.orders(), "removed", made.twice())));
        reply.put("report", ref).put("nights", nights).put("orders", made.orders()).put("held", made.held());
    }

    private String copy(JsonNode request, String name, String header, List<String> rows) {
        String ref = WORKING + "/" + night(request) + "/" + name + ".csv";
        store.write(ref, header + "\n" + String.join("\n", rows) + "\n");
        return ref;
    }

    private List<String> rows(String ref) {
        return store.read(ref).lines().skip(1).toList();
    }

    private static String night(JsonNode request) {
        return text(request, "night");
    }
}

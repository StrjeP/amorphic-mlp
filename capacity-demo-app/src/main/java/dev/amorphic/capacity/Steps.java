package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.access.Handler;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.envelope.Quality;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The report's five steps, run in the app, and the composer's router to them. The first keeps the orders as the shops
 * sent them; the next three each leave a working copy on the disk; the last writes the report. Data is passed by
 * reference: a step is sent where the orders are, never the rows.
 */
final class Steps implements Router {

    static final String KIND = "capacity";
    static final String ORDERS = "orders";
    static final String WORKING = "working-copies";
    static final String REPORTS = "daily-sales-report";

    private static final Address ORDERS_SCHEMA = Address.parse("pkg:schema/orders@1.0");
    private static final Address REPORT_SCHEMA = Address.parse("pkg:schema/daily-sales-report@1.0");

    /** A step's work: reads the request, fills the reply, and adds what it measured. */
    private interface Work {
        void run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts);
    }

    private final Disk disk;
    private final Shops shops;
    private final Map<Address, Router.Leg> legs = new LinkedHashMap<>();

    Steps(Instance self, Disk disk, Shops shops) {
        this.disk = disk;
        this.shops = shops;
        add(self, "land-orders", ORDERS_SCHEMA, this::land);
        add(self, "gather-orders", ORDERS_SCHEMA, this::gather);
        add(self, "remove-duplicates", ORDERS_SCHEMA, this::removeDuplicates);
        add(self, "add-regions", ORDERS_SCHEMA, this::addRegions);
        add(self, "sum-by-region", REPORT_SCHEMA, this::sum);
    }

    private void land(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        String folder = ORDERS + "/" + night(request);
        shops.sent(LocalDate.parse(night(request))).forEach((name, text) -> disk.write(folder + "/" + name, text));
        reply.put("orders", folder);
    }

    private void gather(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        List<String> rows = new ArrayList<>();
        disk.list(text(request, "orders")).forEach(f -> rows.addAll(rows(f)));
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
        disk.write(ref, report.toString());
        reply.put("report", ref);
    }

    private String copy(JsonNode request, String name, String header, List<String> rows) {
        String ref = WORKING + "/" + night(request) + "/" + name + ".csv";
        disk.write(ref, header + "\n" + String.join("\n", rows) + "\n");
        return ref;
    }

    private List<String> rows(String ref) {
        return disk.read(ref).lines().skip(1).toList();
    }

    private static String night(JsonNode request) {
        return text(request, "night");
    }

    private static String text(JsonNode request, String field) {
        String v = request.path(field).asText("");
        if (v.isBlank()) {
            throw new IllegalArgumentException("the request has no '" + field + "'");
        }
        return v;
    }

    private void add(Instance self, String name, Address replies, Work work) {
        Address address = Address.parse("pkg:" + KIND + "/" + name + "@1.0?lang=java");
        Handler handler = request -> {
            ObjectNode reply = Envelope.body();
            List<Quality.Fact> facts = new ArrayList<>();
            try {
                work.run(request.primary().body(), reply, facts);
                return new Quality(facts).on(Envelope.reply(request, new Aspect(replies, reply)));
            } catch (RuntimeException e) {
                return Envelope.error(request, e.getMessage() == null ? e.toString() : e.getMessage());
            }
        };
        legs.put(address, new Router.Leg("serve", address, "local", null,
                InstanceRef.of(Instance.part(self, name, address)), false, new LocalBinding(handler)));
    }

    @Override
    public Routing begin() {
        return new Routing() {
            @Override
            public long generation() {
                return 1;
            }

            @Override
            public Route route(Recipe.Step step) {
                return legs.entrySet().stream().filter(l -> step.capability().matches(l.getKey())).findFirst()
                        .map(l -> Route.of(l.getValue()))
                        .orElseThrow(() -> new CompositionException("nothing in the app serves " + step.capability()));
            }
        };
    }
}

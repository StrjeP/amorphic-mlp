package dev.amorphic.pipeline.steps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.envelope.Quality;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Stock: how many copies of each book the agreed shops sold in a month, less those brought back (act 2, slice 5). It adds
 * up each night's sales by book, which are there already, and never reads an order: its passes over them are none.
 */
final class PopularTitles extends TeamStep {

    static final Address TITLES = Address.parse("pkg:schema/popular-titles@1.0");
    private static final List<String> COLUMNS = List.of("month", "item", "title", "copies");
    private static final String BOOK = "book";

    PopularTitles(DatasetStore store) {
        super(store);
    }

    @Override
    Address replySchema() {
        return TITLES;
    }

    @Override
    Work run(JsonNode request, ObjectNode reply, List<Quality.Fact> facts) {
        YearMonth month;
        try {
            month = YearMonth.parse(text(request, "month"));
        } catch (DateTimeException e) {
            throw new Refused("'" + text(request, "month") + "' isn't a month");
        }
        Set<String> agreed = new TreeSet<>(texts(request, "shops"));
        Map<String, String> titles = new TreeMap<>();
        Table books = store.read(text(request, "books")).table();
        books.rows().stream().filter(r -> r.get(books.column("kind")).equals(BOOK))
                .forEach(r -> titles.put(r.get(books.column("item")), r.get(books.column("title"))));
        Set<String> listed = new HashSet<>();
        books.rows().forEach(r -> listed.add(r.get(books.column("item"))));

        Map<String, Integer> copies = new TreeMap<>();
        Set<String> days = new TreeSet<>();
        Set<String> leftOut = new TreeSet<>();
        long rows = 0;
        long bytes = 0;
        for (String night : texts(request, "sales")) {
            DatasetStore.Read read = store.read(night);
            Table t = read.table();
            bytes += read.bytes();
            for (List<String> r : t.rows()) {
                rows++;
                days.add(r.get(t.column("day")));
                String item = r.get(t.column("item"));
                if (!agreed.contains(r.get(t.column("shop")))) {
                    leftOut.add(r.get(t.column("shop")));
                } else if (!listed.contains(item)) {
                    throw new Refused("nobody has told us what " + item + " is, so it can't be named");
                } else if (titles.containsKey(item)) {
                    copies.merge(item, Integer.parseInt(r.get(t.column("sold")))
                            - Integer.parseInt(r.get(t.column("returned"))), Integer::sum);
                }
            }
        }
        List<List<String>> out = new ArrayList<>();
        copies.entrySet().stream().filter(e -> e.getValue() > 0)
                .sorted(Comparator.comparing((Map.Entry<String, Integer> e) -> -e.getValue()).thenComparing(Map.Entry::getKey))
                .forEach(e -> out.add(List.of(month.toString(), e.getKey(), titles.get(e.getKey()), e.getValue().toString())));
        Table table = Table.of(COLUMNS, out);
        String stored = "popular-titles/" + month + "/" + Dataset.hash(table.text()).substring(0, 12) + ".csv";
        long written = store.write(stored, table);

        long wanted = month.lengthOfMonth();
        long there = days.stream().filter(d -> d.startsWith(month + "-")).count();
        facts.add(Quality.Fact.of(stored, "every-night", there == wanted && days.size() == wanted,
                Map.of("nights_wanted", wanted, "nights_added_up", (long) days.size())));
        facts.add(Quality.Fact.of(stored, "agreed-only", !agreed.isEmpty(), Map.of("shops_agreed", (long) agreed.size(),
                "shops_left_out", (long) leftOut.size())));
        reply.put("titles", stored).put("books", out.size())
                .put("copies", copies.values().stream().filter(n -> n > 0).mapToInt(Integer::intValue).sum());
        leftOut.forEach(reply.putArray("left_out")::add);
        return new Work(0, 0, rows, out.size(), bytes, written, null);
    }

    private static List<String> texts(JsonNode body, String field) {
        List<String> out = new ArrayList<>();
        body.path(field).forEach(v -> out.add(v.asText()));
        if (out.isEmpty()) {
            throw new Refused("the request has no '" + field + "'");
        }
        return out;
    }
}

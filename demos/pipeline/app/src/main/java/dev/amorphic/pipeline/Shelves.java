package dev.amorphic.pipeline;

import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What is left on each shop's shelves (act 2, slice 0): what was counted there ({@code shelves.csv}), less what each
 * night's delivered sales say was sold since, plus what came back. Worked out when asked and never stored, so it can't
 * disagree with the sales it rests on.
 */
public final class Shelves {

    private final DeliveryLog log;
    private final DatasetStore store;
    private final BookList list;

    public Shelves(DeliveryLog log, DatasetStore store, BookList list) {
        this.list = list;
        this.log = log;
        this.store = store;
    }

    /**
     * One item in one shop.
     *
     * @param received how many we have counted in since, from the wholesaler
     * @param left  how many are left; below none when more were sold than were counted, which only a new count settles
     * @param keep  the shop wants at least this many
     */
    public record Shelf(String shop, String item, String title, int counted, int sold, int returned, int received, int left, int keep) {

        public boolean low() {
            return left < keep;
        }
    }

    /** One shop's shelves in all: how many different items it keeps, and how many of those are low. */
    public record Shop(String shop, int items, int counted, int sold, int returned, int received, int left, int low) {}

    /**
     * @param countedOn the day the shelves were counted
     * @param asOf      the last night taken into account, or null when none has been
     * @param missing   nights between the two with no sales added up: what is left is too high by whatever they sold
     * @param low       the shelves holding fewer than the shop wants, the emptiest first
     * @param lists     which of each supplier's lists the titles come from, on the morning after {@code asOf}
     */
    public record View(String countedOn, String asOf, List<String> missing, List<Shop> shops, List<Shelf> low,
            List<Shelf> shelves, List<BookList.From> lists) {}

    /** @param night the last night to take into account, or null for the latest there is */
    public View view(String night) {
        LocalDate last = null;
        if (night != null) {
            try {
                last = LocalDate.parse(night);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("'" + night + "' isn't a night: give a date, such as 2027-02-05");
            }
        }
        Table counted = store.reference("shelves.csv");
        LocalDate countedOn = LocalDate.parse(counted.rows().get(0).get(counted.column("counted_on")));
        if (last != null && !last.isAfter(countedOn)) {
            throw new IllegalArgumentException("the shelves were counted on " + countedOn + ": give a night after it");
        }
        Map<LocalDate, Delivery> sales = sales(countedOn, last);
        LocalDate asOf = sales.isEmpty() ? null : last != null ? last : ((TreeMap<LocalDate, Delivery>) sales).lastKey();
        List<String> missing = asOf == null ? List.of() : countedOn.plusDays(1).datesUntil(asOf.plusDays(1))
                .filter(d -> !sales.containsKey(d)).map(LocalDate::toString).toList();

        Map<List<String>, int[]> moved = new java.util.HashMap<>();
        for (Delivery d : sales.values()) {
            Table t = store.read(d.dataset().stored()).table();
            int shop = t.column("shop");
            int item = t.column("item");
            int sold = t.column("sold");
            int returned = t.column("returned");
            for (List<String> r : t.rows()) {
                int[] m = moved.computeIfAbsent(List.of(r.get(shop), r.get(item)), k -> new int[2]);
                m[0] += Integer.parseInt(r.get(sold));
                m[1] += Integer.parseInt(r.get(returned));
            }
        }
        Map<List<String>, Integer> received = received(asOf);
        BookList.View books = list.view(asOf == null ? null : Expectations.lookedAt(asOf.plusDays(1)));
        Map<String, String> titles = new java.util.HashMap<>();
        books.books().forEach(b -> titles.put(b.item(), b.title()));
        List<Shelf> shelves = new ArrayList<>();
        for (List<String> r : counted.rows()) {
            String shop = r.get(counted.column("shop"));
            String item = r.get(counted.column("item"));
            int n = Integer.parseInt(r.get(counted.column("counted")));
            int[] m = moved.getOrDefault(List.of(shop, item), new int[2]);
            moved.remove(List.of(shop, item));
            int in = received.getOrDefault(List.of(shop, item), 0);
            shelves.add(new Shelf(shop, item, titles.getOrDefault(item, item), n, m[0], m[1], in, n - m[0] + m[1] + in,
                    Integer.parseInt(r.get(counted.column("keep_at_least")))));
        }
        // Sold, and never counted: the shelf began with none that we know of.
        moved.forEach((k, m) -> shelves.add(new Shelf(k.get(0), k.get(1), titles.getOrDefault(k.get(1), k.get(1)), 0,
                m[0], m[1], received.getOrDefault(k, 0), m[1] - m[0] + received.getOrDefault(k, 0), 0)));

        Map<String, List<Shelf>> byShop = new LinkedHashMap<>();
        shelves.forEach(s -> byShop.computeIfAbsent(s.shop(), k -> new ArrayList<>()).add(s));
        List<Shop> shops = byShop.entrySet().stream().map(e -> new Shop(e.getKey(), e.getValue().size(),
                e.getValue().stream().mapToInt(Shelf::counted).sum(), e.getValue().stream().mapToInt(Shelf::sold).sum(),
                e.getValue().stream().mapToInt(Shelf::returned).sum(),
                e.getValue().stream().mapToInt(Shelf::received).sum(), e.getValue().stream().mapToInt(Shelf::left).sum(),
                (int) e.getValue().stream().filter(Shelf::low).count())).toList();
        List<Shelf> low = shelves.stream().filter(Shelf::low).sorted(Comparator.comparingInt(Shelf::left)
                .thenComparing(Shelf::item).thenComparing(Shelf::shop)).toList();
        return new View(countedOn.toString(), asOf == null ? null : asOf.toString(), missing, shops, low, shelves, books.lists());
    }

    /** What we have counted in of each purchase order, by shop and item, up to the day of {@code asOf}. */
    private Map<List<String>, Integer> received(LocalDate asOf) {
        Map<List<String>, Integer> out = new java.util.HashMap<>();
        log.deliveries().stream().filter(d -> asOf != null && d.location().equals(Orders.GOODS_IN)
                && !Expectations.day(d.at()).isAfter(asOf)).forEach(d -> {
                    Table t = store.read(d.dataset().stored()).table();
                    t.rows().forEach(r -> out.merge(List.of(r.get(t.column("shop")), r.get(t.column("item"))),
                            Integer.parseInt(r.get(t.column("counted"))), Integer::sum));
                });
        return out;
    }

    /** Each night's latest delivered sales, after {@code countedOn} and no later than {@code last}. */
    private Map<LocalDate, Delivery> sales(LocalDate countedOn, LocalDate last) {
        Map<LocalDate, Delivery> out = new TreeMap<>();
        log.deliveries().stream().filter(d -> d.location().equals(Books.LOCATION)
                && d.environment().equals(Delivery.LIVE)).forEach(d -> {
                    LocalDate night = LocalDate.parse(d.cycle());
                    if (night.isAfter(countedOn) && (last == null || !night.isAfter(last))) {
                        out.put(night, d); // the log is in order, so the last one stands
                    }
                });
        return out;
    }
}

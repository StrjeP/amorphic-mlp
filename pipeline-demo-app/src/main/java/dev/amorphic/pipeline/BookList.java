package dev.amorphic.pipeline;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.expectation.Asked;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.data.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The books there are (act 2, slice 1): those we began with ({@code books.csv}), as each supplier's lists have changed
 * them since. Worked out when asked, from the lists delivered by then, and it says which list of each supplier's it rests
 * on: a list that hasn't come leaves the last one standing.
 */
public final class BookList {

    static final String NEW = "new";
    static final String WITHDRAWN = "withdrawn";
    private static final List<String> COLUMNS = List.of("item", "title", "kind", "price", "change");
    private static final Pattern PRICE = Pattern.compile("\\d+\\.\\d{2}");

    private final FileCatalogue published;
    private final DeliveryLog log;
    private final DatasetStore store;

    public BookList(FileCatalogue published, DeliveryLog log, DatasetStore store) {
        this.published = published;
        this.log = log;
        this.store = store;
    }

    /** @param withdrawn the list that withdrew it, or null while it is on sale */
    public record Book(String item, String title, String kind, String supplier, String price, String withdrawn) {}

    /** @param asOf the latest of the supplier's lists that has come, or null when none has */
    public record From(String supplier, String asOf) {}

    public record View(List<From> lists, int onSale, int added, int withdrawn, List<Book> books) {}

    /** One asked outcome of the catalogue's: its entry, and who it is asked of. */
    record AskedOf(Entry entry, Asked asked) {

        Address location() {
            return Address.parse(entry.aspects().get("delivers").body().path("location").asText());
        }

        String what() {
            return entry.aspects().get("about").body().path("description").asText();
        }
    }

    /** What is asked of somebody every week, by the catalogue. */
    static List<AskedOf> weekly(FileCatalogue published) {
        return published.current().entries().stream().filter(e -> e.aspects().containsKey("asked"))
                .map(e -> new AskedOf(e, Asked.read(e.aspects().get("asked").body())))
                .filter(a -> a.asked().every() != null).toList();
    }

    /** @param at the moment asked about; null for what we began with alone */
    public View view(Instant at) {
        Map<String, Book> books = new LinkedHashMap<>();
        Table began = store.reference("books.csv");
        began.rows().forEach(r -> books.put(r.get(0), new Book(r.get(0), r.get(1), r.get(2), r.get(3), r.get(4), null)));
        int before = books.size();
        List<From> lists = new ArrayList<>();
        for (AskedOf a : weekly(published)) {
            String asOf = null;
            for (Delivery d : log.deliveries()) {
                if (at == null || !d.location().equals(a.location()) || d.at().isAfter(at)) {
                    continue;
                }
                for (List<String> r : store.read(d.dataset().stored()).table().rows()) {
                    books.put(r.get(0), new Book(r.get(0), r.get(1), r.get(2), a.asked().of(), r.get(3),
                            r.get(4).equals(WITHDRAWN) ? d.cycle() : null));
                }
                asOf = asOf == null || d.cycle().compareTo(asOf) > 0 ? d.cycle() : asOf;
            }
            lists.add(new From(a.asked().of(), asOf));
        }
        int withdrawn = (int) books.values().stream().filter(b -> b.withdrawn() != null).count();
        return new View(lists, books.size() - withdrawn, books.size() - before, withdrawn, List.copyOf(books.values()));
    }

    /** What a check of a list found: whether every row can be used, and the first that can't, in words. */
    record Checked(Quality.Fact fact, String problem) {}

    /** Checks a supplier's list on its way in: every row says what it must, and withdraws only what is theirs. */
    Checked check(String supplier, String where, Table list, Instant at) {
        String problem = null;
        long bad = 0;
        if (!list.columns().equals(COLUMNS)) {
            problem = "it has the columns " + list.columns() + ", not " + COLUMNS;
            bad = list.size();
        } else {
            Map<String, Book> known = new LinkedHashMap<>();
            view(at).books().forEach(b -> known.put(b.item(), b));
            for (int i = 0; i < list.size(); i++) {
                String wrong = wrong(supplier, list.rows().get(i), known);
                if (wrong != null) {
                    bad++;
                    problem = problem == null ? "row " + (i + 1) + ": " + wrong : problem;
                }
            }
        }
        return new Checked(Quality.Fact.of(where, "complete", problem == null, Map.of("rows_checked", (long) list.size(),
                "rows_rejected", bad)), problem);
    }

    private static String wrong(String supplier, List<String> r, Map<String, Book> known) {
        if (r.size() != COLUMNS.size() || r.stream().anyMatch(String::isBlank)) {
            return "a field is missing";
        }
        if (!PRICE.matcher(r.get(3)).matches()) {
            return "the price '" + r.get(3) + "' isn't pounds and pence";
        }
        if (!Set.of(NEW, WITHDRAWN).contains(r.get(4))) {
            return "'" + r.get(4) + "' is neither " + NEW + " nor " + WITHDRAWN;
        }
        Book b = known.get(r.get(0));
        if (r.get(4).equals(WITHDRAWN) && b == null) {
            return "it withdraws " + r.get(0) + ", which nobody sells";
        }
        if (b != null && !b.supplier().equals(supplier)) {
            return r.get(0) + " is " + b.supplier() + "'s";
        }
        return null;
    }
}

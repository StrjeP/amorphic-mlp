package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.delivery.Reads;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * What still uses an item of data, asked before any deletion. Four things do: an outcome whose runs may still read it
 * (its {@code reads}), a location whose name shows it, data still kept that would be made again from it, and a person
 * who has reserved it.
 *
 * <p>What can't be checked counts as in use: where no outcome says it reads a kind of data, nobody can say that nothing
 * does.
 */
final class Uses {

    private final Supplier<CatalogueCopy> catalogue;
    private final DeliveryLog deliveries;
    private final Store store;
    private final Holdings holdings;
    private final JsonLines<Reservation> reservations;

    Uses(Supplier<CatalogueCopy> catalogue, DeliveryLog deliveries, Store store, Holdings holdings, Path records) {
        this.catalogue = catalogue;
        this.deliveries = deliveries;
        this.store = store;
        this.holdings = holdings;
        this.reservations = new JsonLines<>(records.resolve("reservations.jsonl"), Reservation.class);
    }

    /** One item somebody needs, or {@code why} null: they need it no longer. */
    record Reservation(String dataset, String item, String by, String why) {}

    /** One use of one item: whose, and what for. */
    record Use(String item, String by, String why) {}

    /** Reserves {@code item}, which must be on the disk: it isn't deleted until it is released. */
    synchronized Reservation reserve(Address dataset, String item, String by, String why) {
        if (store.item(dataset, item).isEmpty()) {
            throw new IllegalArgumentException("there is no " + dataset.name() + " for " + item);
        }
        if (why == null || why.isBlank()) {
            throw new IllegalArgumentException("say why it is needed, so whoever asks later knows");
        }
        Reservation r = new Reservation(dataset.toString(), item, by, why);
        reservations.add(r);
        return r;
    }

    synchronized Reservation release(Address dataset, String item, String by) {
        if (!reserved(dataset).containsKey(item)) {
            throw new IllegalArgumentException("nobody has reserved the " + dataset.name() + " for " + item);
        }
        Reservation r = new Reservation(dataset.toString(), item, by, null);
        reservations.add(r);
        return r;
    }

    /** The items of {@code dataset} somebody has reserved. */
    synchronized Set<String> reservedItems(Address dataset) {
        return Set.copyOf(reserved(dataset).keySet());
    }

    private Map<String, Reservation> reserved(Address dataset) {
        Map<String, Reservation> out = new LinkedHashMap<>();
        reservations.all().stream().filter(r -> r.dataset().equals(dataset.toString())).forEach(r -> {
            if (r.why() == null) {
                out.remove(r.item());
            } else {
                out.put(r.item(), r);
            }
        });
        return out;
    }

    /** Whether any outcome says it reads {@code dataset}. Where none does, its uses aren't known. */
    boolean known(Address dataset) {
        return readers().stream().anyMatch(r -> r.reads().dataset().equals(dataset));
    }

    /** Every use found of {@code items}, on the disk, of {@code dataset} on {@code today}. */
    List<Use> of(Address dataset, List<Disk.Item> items, LocalDate today) {
        List<Use> out = new ArrayList<>();
        Map<String, Reservation> reserved = reserved(dataset);
        List<Reader> readers = readers();
        List<String> shown = shown();
        List<Disk.Item> madeFromIt = store.items().stream()
                .filter(i -> holdings.retention(Address.of("dataset", i.folder())).stream()
                        .anyMatch(r -> r.rebuild().contains(dataset)))
                .toList();
        for (Disk.Item item : items) {
            LocalDate made = Holdings.made(item).orElse(null);
            for (Reader r : readers) {
                if (r.reads().dataset().equals(dataset) && (made == null || r.reads().needs(made, today))) {
                    out.add(new Use(item.name(), r.outcome(), "its runs may still read it"));
                }
            }
            store.disk().files(item).stream().filter(shown::contains).findFirst()
                    .ifPresent(f -> out.add(new Use(item.name(), "pkg:location", "it is what people are shown")));
            madeFromIt.stream().filter(i -> i.name().equals(item.name())).findFirst().ifPresent(i -> out.add(
                    new Use(item.name(), "pkg:dataset/" + i.folder(), "it would be made again from it")));
            if (reserved.containsKey(item.name())) {
                out.add(new Use(item.name(), reserved.get(item.name()).by(), reserved.get(item.name()).why()));
            }
        }
        return out;
    }

    private record Reader(String outcome, Reads reads) {}

    private List<Reader> readers() {
        List<Reader> out = new ArrayList<>();
        for (Entry e : catalogue.get().entries()) {
            if (e.aspects().containsKey("reads")) {
                Reads.read(e.aspects().get("reads").body()).forEach(r -> out.add(new Reader(e.address().toString(), r)));
            }
        }
        return out;
    }

    /** Where the data is that each location's name shows. */
    private List<String> shown() {
        return catalogue.get().entries().stream().filter(e -> "location".equals(e.address().kind()))
                .flatMap(e -> deliveries.shows(e.address(), Delivery.LIVE).stream()).map(d -> d.dataset().stored()).toList();
    }
}

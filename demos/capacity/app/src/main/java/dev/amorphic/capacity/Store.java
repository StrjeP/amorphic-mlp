package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Storage;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Where data is found by its name, wherever it is kept: on the disk, or on slower storage once it has moved. A reader
 * asks for {@code orders/2026-10-01} and is given it from the place its name shows, so nothing that reads has to know
 * that anything moved. It only waits longer.
 */
final class Store {

    static final Address DISK = Governor.DISK;
    static final Address SLOWER = Address.parse("pkg:location/slower-storage");

    private final Disk disk;
    private final Disk slower;
    private final Storage slowerStorage;
    private final JsonLines<Place> places;
    private final Map<String, Place> latest = new HashMap<>();

    Store(Disk disk, Disk slower, Storage slowerStorage, Path records) {
        this.disk = disk;
        this.slower = slower;
        this.slowerStorage = slowerStorage;
        this.places = new JsonLines<>(records.resolve("places.jsonl"), Place.class);
        places.all().forEach(p -> latest.put(p.item(), p));
    }

    /**
     * Where an item's name shows, from now on. Until there is one, it is on the disk, where everything is first written.
     *
     * @param hash     the item's hash, the same in the new place as in the old
     * @param proposal the move that brought it there
     */
    record Place(String item, String place, String hash, LocalDate after, String proposal, String by) {}

    /** What is kept in one place, and what that place is like. */
    record Kept(String place, Storage storage, Disk.Usage usage) {}

    Disk disk() {
        return disk;
    }

    /** The folder that is the place {@code location}. */
    Disk at(Address location) {
        if (location.equals(DISK)) {
            return disk;
        }
        if (location.equals(SLOWER)) {
            return slower;
        }
        throw new IllegalArgumentException(location + " isn't storage here");
    }

    Storage slowerStorage() {
        return slowerStorage;
    }

    Kept slower() {
        return new Kept(SLOWER.toString(), slowerStorage, slower.usage());
    }

    static Address name(Disk.Item item) {
        return Address.of("dataset", item.folder()).with("id", item.name());
    }

    /** The last move of {@code item}, or nothing if it has never moved. */
    synchronized Optional<Place> moved(String item) {
        return Optional.ofNullable(latest.get(item));
    }

    /** Where {@code item} is found now. */
    Address place(String item) {
        return moved(item).map(p -> Address.parse(p.place())).orElse(DISK);
    }

    /** Points an item's name at a place. */
    synchronized void point(Place place) {
        places.add(place);
        latest.put(place.item(), place);
    }

    /** Every item that a move {@code proposal} took to slower storage and that is still there. */
    synchronized List<Place> movedBy(String proposal) {
        return latest.values().stream().filter(p -> proposal.equals(p.proposal()) && SLOWER.toString().equals(p.place()))
                .sorted(java.util.Comparator.comparing(Place::item)).toList();
    }

    /** The item {@code name} of the kind {@code dataset}, if it is kept anywhere. */
    Optional<Disk.Item> item(Address dataset, String name) {
        return at(place(dataset.with("id", name).toString())).item(dataset.name(), name);
    }

    /** Everything kept, wherever it is. */
    List<Disk.Item> items() {
        return Stream.concat(disk.items().stream(), slower.items().stream())
                .distinct().toList();
    }

    String read(String ref) {
        return waited(ref).read(ref);
    }

    /** Where the file {@code ref} is, for a program of its own to read. */
    Path file(String ref) {
        return waited(ref).file(ref);
    }

    /** The place {@code ref} is found, once it has come. */
    private Disk waited(String ref) {
        Address place = placeOf(ref);
        if (place.equals(SLOWER)) {
            try {
                Thread.sleep(slowerStorage.delay());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("stopped while waiting for " + ref, e);
            }
        }
        return at(place);
    }

    List<String> list(String folder) {
        return at(placeOf(folder)).list(folder);
    }

    void write(String ref, String text) {
        at(placeOf(ref)).write(ref, text);
    }

    /** Where the item that a reference such as {@code orders/2026-10-01/leeds.csv} is part of is found. */
    private Address placeOf(String ref) {
        String[] parts = ref.split("/");
        return parts.length < 2 ? DISK
                : place(Address.of("dataset", parts[0]).with("id", parts[1].replaceFirst("\\.csv$", "")).toString());
    }
}

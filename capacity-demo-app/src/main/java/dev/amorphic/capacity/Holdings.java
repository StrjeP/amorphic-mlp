package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.delivery.Retention;
import dev.amorphic.delivery.Retention.Allows;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What is on the disk, by kind of data, and what each kind's specification says may be done with it. A folder is a kind
 * of data, {@code pkg:dataset/<folder>}, and what is in it are its items, one a night. Nothing is done here: it only
 * says what is allowed. That nothing still uses an item is checked before any deletion (slice 3), not here.
 */
final class Holdings {

    private final Disk disk;
    private final Supplier<CatalogueCopy> catalogue;

    Holdings(Disk disk, Supplier<CatalogueCopy> catalogue) {
        this.disk = disk;
        this.catalogue = catalogue;
    }

    /** How many items, and how much room they take. */
    record Part(int items, long bytes) {
        static Part of(List<Disk.Item> items) {
            return new Part(items.size(), items.stream().mapToLong(Disk.Item::bytes).sum());
        }
    }

    /**
     * One kind of data.
     *
     * @param owner     whose it is, or null if nobody has described it
     * @param retention what it needs, as its catalogue entry has it, or null if nobody has said
     * @param stay      what must stay where it is; everything, until somebody says otherwise
     * @param move      what must be kept, and needn't be quick to read
     * @param delete    what needn't be kept
     * @param ask       whether somebody has to be asked: its specification says nothing of how long it is kept
     */
    record Kind(String dataset, String description, String owner, Object retention, Part all, Part stay, Part move,
            Part delete, boolean ask) {}

    /** Every kind of data on the disk as it stood after {@code night}, the largest first. */
    record View(LocalDate night, long size, long used, List<Kind> kinds) {}

    View view(LocalDate night) {
        Map<String, List<Disk.Item>> folders = disk.items().stream().collect(Collectors.groupingBy(Disk.Item::folder));
        List<Kind> kinds = folders.entrySet().stream().map(f -> kind(f.getKey(), f.getValue(), night))
                .sorted(Comparator.comparingLong((Kind k) -> k.all().bytes()).reversed()).toList();
        Disk.Usage usage = disk.usage();
        return new View(night, usage.size(), usage.used(), kinds);
    }

    /** What {@code dataset}'s entry says it needs, or nothing if nobody has said. */
    Optional<Retention> retention(Address dataset) {
        return catalogue.get().entries().stream().filter(e -> e.address().equals(dataset)
                && e.aspects().containsKey("retention")).findFirst()
                .map(e -> Retention.read(e.aspects().get("retention").body()));
    }

    /** Whose {@code dataset} is, or nothing if nobody has said. */
    Optional<String> owner(Address dataset) {
        return catalogue.get().entries().stream().filter(e -> e.address().equals(dataset)
                && e.aspects().containsKey("about")).findFirst()
                .map(e -> e.aspects().get("about").body().path("owner").asText(null));
    }

    /** The items of {@code dataset} on the disk that {@code what} is allowed for after {@code night}, oldest first. */
    List<Disk.Item> allowed(Address dataset, LocalDate night, Allows what) {
        Retention retention = retention(dataset).orElse(null);
        return disk.items().stream().filter(i -> i.folder().equals(dataset.name())
                && allows(retention, i, night) == what).toList();
    }

    private Kind kind(String folder, List<Disk.Item> items, LocalDate night) {
        Address dataset = Address.of("dataset", folder);
        Entry entry = catalogue.get().entries().stream().filter(e -> e.address().equals(dataset)).findFirst().orElse(null);
        Retention retention = entry == null || !entry.aspects().containsKey("retention") ? null
                : Retention.read(entry.aspects().get("retention").body());
        Map<Allows, List<Disk.Item>> allowed = items.stream()
                .collect(Collectors.groupingBy(i -> allows(retention, i, night)));
        var about = entry == null || !entry.aspects().containsKey("about") ? null : entry.aspects().get("about").body();
        return new Kind(dataset.toString(), about == null ? null : about.path("description").asText(),
                about == null ? null : about.path("owner").asText(), retention == null ? null : retention.json(),
                Part.of(items), part(allowed, Allows.STAY), part(allowed, Allows.MOVE), part(allowed, Allows.DELETE),
                retention == null);
    }

    /** What may be done with one item. Where nobody has said, or its age can't be told, it stays. */
    private static Allows allows(Retention retention, Disk.Item item, LocalDate night) {
        Optional<LocalDate> made = made(item);
        return retention == null || made.isEmpty() ? Allows.STAY : retention.allows(made.get(), night);
    }

    /** The night an item is for: its name. */
    static Optional<LocalDate> made(Disk.Item item) {
        try {
            return Optional.of(LocalDate.parse(item.name()));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static Part part(Map<Allows, List<Disk.Item>> allowed, Allows what) {
        return Part.of(allowed.getOrDefault(what, List.of()));
    }
}

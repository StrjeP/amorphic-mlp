package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Retention;
import dev.amorphic.delivery.Retention.Allows;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Making room by deleting, the one move with no way back, so it has the most to get past. It is proposed only for items
 * whose specification no longer needs them kept, and only those nothing still uses. The data's owner approves. All of
 * it is checked again at that moment, and each item leaves a line saying what it was before it goes.
 */
final class Deletions {

    private final Store store;
    private final Holdings holdings;
    private final Uses uses;
    private final Governor governor;
    private final JsonLines<Gone> gone;

    Deletions(Store store, Holdings holdings, Uses uses, Governor governor, Path records) {
        this.store = store;
        this.holdings = holdings;
        this.uses = uses;
        this.governor = governor;
        this.gone = new JsonLines<>(records.resolve("deleted.jsonl"), Gone.class);
    }

    /** What is left of a deleted item: what it was, and what happened to it. */
    record Gone(String item, int files, long bytes, String hash, LocalDate after, String proposal, String by, String as,
            List<String> rebuild) {}

    /** What would be proposed for one kind of data: to delete what needn't be kept and nothing uses. */
    Optional<Proposals.Proposal> proposal(Holdings.Kind kind, LocalDate night, Proposals.Fixed fixed) {
        Address dataset = Address.parse(kind.dataset());
        if (kind.owner() == null || !uses.known(dataset)) {
            return Optional.empty(); // nobody to approve it, or nobody has said who reads it
        }
        List<Disk.Item> old = holdings.allowed(dataset, night, Allows.DELETE);
        List<Uses.Use> spared = uses.of(dataset, old, night);
        String id = "delete-" + dataset.name() + "-to-" + old.get(old.size() - 1).name();
        List<Disk.Item> items = fixed.among(id, unused(old, spared));
        if (items.isEmpty()) {
            return Optional.empty();
        }
        long bytes = bytes(items);
        return Optional.of(new Proposals.Proposal(id, Proposals.DELETE, kind.dataset(), kind.owner(),
                items.stream().map(Disk.Item::name).toList(), bytes, spared, rebuild(dataset), null, null, null,
                Proposals.undated(items)));
    }

    /** Deletes what {@code p} covers, which was worked out a moment ago: what has come to use since is already left out. */
    void delete(Proposals.Proposal p, LocalDate night, String by, String as) {
        Disk disk = store.disk();
        Set<String> approved = Set.copyOf(p.items());
        long used = disk.usage().used();
        for (Disk.Item item : holdings.allowed(Address.parse(p.dataset()), night, Allows.DELETE)) {
            if (approved.contains(item.name())) {
                gone.add(new Gone(Store.name(item).toString(), item.files(), item.bytes(), disk.hash(item), night, p.id(),
                        by, as, p.rebuild()));
                disk.delete(item);
            }
        }
        governor.roomMade(used - disk.usage().used());
    }

    /**
     * An item asked for by its name: what is there, or what became of it.
     *
     * @param files      its files, with their content, or none if it is gone
     * @param place      where it is kept, or null if it is gone
     * @param millis     how long its files took to come
     * @param asMoved    whether it has the hash it had when it moved, or null if it never has
     * @param gone       what is left of it if it was deleted, or null
     * @param sourceKept whether what it can be made again from is still kept, wherever that is
     */
    record Found(String item, List<Content> files, String place, long millis, Boolean asMoved, Gone gone,
            boolean sourceKept) {}

    record Content(String file, int lines, List<String> first) {}

    Found find(Address dataset, String name) {
        String address = dataset.with("id", name).toString();
        Optional<Disk.Item> item = store.item(dataset, name);
        if (item.isPresent()) {
            Disk at = store.at(store.place(address));
            long started = System.nanoTime();
            List<Content> files = new ArrayList<>();
            for (String ref : at.files(item.get())) {
                List<String> lines = store.read(ref).lines().toList();
                files.add(new Content(ref, lines.size(), lines.subList(0, Math.min(3, lines.size()))));
            }
            long millis = (System.nanoTime() - started) / 1_000_000;
            return new Found(address, files, store.place(address).toString(), millis,
                    store.moved(address).map(p -> p.hash().equals(at.hash(item.get()))).orElse(null), null, true);
        }
        List<Gone> all = gone.all().stream().filter(g -> g.item().equals(address)).toList();
        if (all.isEmpty()) {
            throw new IllegalArgumentException("there has never been any " + dataset.name() + " for " + name);
        }
        Gone last = all.get(all.size() - 1);
        return new Found(address, List.of(), null, 0, null, last, !last.rebuild().isEmpty()
                && last.rebuild().stream().allMatch(r -> store.item(Address.parse(r), name).isPresent()));
    }

    private List<String> rebuild(Address dataset) {
        return holdings.retention(dataset).map(Retention::rebuild).orElse(List.of()).stream().map(Address::toString).toList();
    }

    private static List<Disk.Item> unused(List<Disk.Item> items, List<Uses.Use> used) {
        Set<String> names = used.stream().map(Uses.Use::item).collect(Collectors.toSet());
        return items.stream().filter(i -> !names.contains(i.name())).toList();
    }

    private static long bytes(List<Disk.Item> items) {
        return items.stream().mapToLong(Disk.Item::bytes).sum();
    }
}

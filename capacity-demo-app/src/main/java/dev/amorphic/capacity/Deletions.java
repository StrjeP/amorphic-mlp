package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Dataset;
import dev.amorphic.delivery.Retention;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Making room by deleting, the one move with no way back, so it has the most to get past. The governor proposes it only
 * when the disk is running out, only for items whose specification no longer needs them kept, and only those nothing
 * still uses. The data's owner approves. All of it is checked again at that moment, each item leaves a line saying what
 * it was before it goes, and the room it made is measured against the room it promised.
 */
final class Deletions {

    private final Disk disk;
    private final Holdings holdings;
    private final Uses uses;
    private final Governor governor;
    private final Lines<Shown> shown;
    private final Lines<Gone> gone;
    private final Lines<Decision> decisions;

    Deletions(Disk disk, Holdings holdings, Uses uses, Governor governor, Path records) {
        this.disk = disk;
        this.holdings = holdings;
        this.uses = uses;
        this.governor = governor;
        this.shown = new Lines<>(records.resolve("proposed.jsonl"), Shown.class);
        this.gone = new Lines<>(records.resolve("deleted.jsonl"), Gone.class);
        this.decisions = new Lines<>(records.resolve("decisions.jsonl"), Decision.class);
    }

    /** What a proposal covered when it was first made. It may shrink after that, and never grows: see {@link Proposal}. */
    record Shown(String id, List<String> items) {}

    /**
     * A deletion the governor proposes. Its id names the last night it covers, and what it covers is fixed when it is
     * first made, so approving it never deletes more than was shown: a night released since waits for the next proposal.
     *
     * @param owner   who must approve it: the data's owner
     * @param items   the nights that would go, oldest first
     * @param spared  those old enough to go that something still uses, and what does
     * @param rebuild the kinds of data it can be made again from; none if it can't be
     * @param fullOn  the first night that wouldn't fit afterwards, if it is heading there
     */
    record Proposal(String id, String dataset, String owner, List<String> items, long bytes, List<Uses.Use> spared,
            List<String> rebuild, LocalDate fullOn) {}

    /** What is left of a deleted item: what it was, and what happened to it. */
    record Gone(String item, int files, long bytes, String hash, LocalDate after, String proposal, String by, String as,
            List<String> rebuild) {}

    /**
     * An approval, and what came of it.
     *
     * @param promised    the room the deletion should have made
     * @param made        the room the disk then had that it hadn't before
     * @param fullOnBefore the night the disk would have been full, or null if it already was
     * @param fullOnAfter the night it would be now, or null if it isn't heading there
     */
    record Decision(LocalDate after, String proposal, String by, String as, String dataset, int items, long promised,
            long made, List<Uses.Use> spared, LocalDate fullOnBefore, LocalDate fullOnAfter) {}

    /** What the governor proposes now: nothing unless the disk is running out. */
    synchronized List<Proposal> proposals() {
        Governor.Outlook now = governor.now().orElse(null);
        if (now == null || !Governor.speaksUp(now)) {
            return List.of();
        }
        return holdings.view(now.night()).kinds().stream().filter(k -> k.delete().items() > 0)
                .flatMap(k -> proposal(k, now).stream()).toList();
    }

    private Optional<Proposal> proposal(Holdings.Kind kind, Governor.Outlook now) {
        Address dataset = Address.parse(kind.dataset());
        if (kind.owner() == null || !uses.known(dataset)) {
            return Optional.empty(); // nobody to approve it, or nobody has said who reads it
        }
        List<Disk.Item> old = holdings.deletable(dataset, now.night());
        List<Uses.Use> spared = uses.of(dataset, old, now.night());
        String id = "delete-" + dataset.name() + "-to-" + old.get(old.size() - 1).name();
        Set<String> first = shown.all().stream().filter(s -> s.id().equals(id)).findFirst()
                .map(s -> Set.copyOf(s.items())).orElse(null);
        List<Disk.Item> items = unused(old, spared).stream().filter(i -> first == null || first.contains(i.name())).toList();
        if (items.isEmpty()) {
            return Optional.empty();
        }
        if (first == null) {
            shown.add(new Shown(id, items.stream().map(Disk.Item::name).toList()));
        }
        long bytes = bytes(items);
        return Optional.of(new Proposal(id, kind.dataset(), kind.owner(), items.stream().map(Disk.Item::name).toList(), bytes, spared,
                rebuild(dataset), governor.fullOnIf(bytes).orElse(null)));
    }

    /**
     * Carries out the proposal {@code id}, if it is still what is proposed and {@code as} owns the data. What something
     * has come to use since it was shown is left alone.
     */
    synchronized Decision approve(String id, String by, String as) {
        Proposal p = proposals().stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow(
                () -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
        if (!p.owner().equals(as)) {
            throw new IllegalArgumentException("the " + Address.parse(p.dataset()).name() + " belong to " + p.owner()
                    + ", who must approve deleting them; " + as + " can't");
        }
        Governor.Outlook before = governor.now().orElseThrow();
        Address dataset = Address.parse(p.dataset());
        Set<String> approved = Set.copyOf(p.items());
        long used = disk.usage().used();
        List<Disk.Item> items = holdings.deletable(dataset, before.night()).stream()
                .filter(i -> approved.contains(i.name())).toList();
        for (Disk.Item item : items) {
            gone.add(new Gone(Address.of("dataset", item.folder()).with("id", item.name()).toString(), item.files(),
                    item.bytes(), hash(item), before.night(), id, by, as, p.rebuild()));
            disk.delete(item);
        }
        long made = used - disk.usage().used();
        governor.roomMade(made);
        Decision d = new Decision(before.night(), id, by, as, p.dataset(), items.size(), p.bytes(), made, p.spared(),
                before.fullOn(), governor.now().orElseThrow().fullOn());
        decisions.add(d);
        return d;
    }

    /** Every approval so far, oldest first. */
    List<Decision> decisions() {
        return decisions.all();
    }

    /**
     * An item asked for by its name: what is there, or what became of it.
     *
     * @param files      its files, with their content, or none if it is gone
     * @param gone       what is left of it if it was deleted, or null
     * @param sourceKept whether what it can be made again from is still there
     */
    record Found(String item, List<Content> files, Gone gone, boolean sourceKept) {}

    record Content(String file, int lines, List<String> first) {}

    Found find(Address dataset, String name) {
        String address = dataset.with("id", name).toString();
        Optional<Disk.Item> item = item(dataset, name);
        if (item.isPresent()) {
            List<Content> files = new ArrayList<>();
            for (String ref : disk.files(item.get())) {
                List<String> lines = disk.read(ref).lines().toList();
                files.add(new Content(ref, lines.size(), lines.subList(0, Math.min(3, lines.size()))));
            }
            return new Found(address, files, null, true);
        }
        List<Gone> all = gone.all().stream().filter(g -> g.item().equals(address)).toList();
        if (all.isEmpty()) {
            throw new IllegalArgumentException("there has never been any " + dataset.name() + " for " + name);
        }
        Gone last = all.get(all.size() - 1);
        return new Found(address, List.of(), last, !last.rebuild().isEmpty()
                && last.rebuild().stream().allMatch(r -> item(Address.parse(r), name).isPresent()));
    }

    private Optional<Disk.Item> item(Address dataset, String name) {
        return disk.items().stream().filter(i -> i.folder().equals(dataset.name()) && i.name().equals(name)).findFirst();
    }

    /** The hash of an item: of its files' names and contents, in name order. */
    String hash(Disk.Item item) {
        return Dataset.hash(disk.files(item).stream().map(f -> f + "\n" + disk.read(f)).collect(Collectors.joining("\n")));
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

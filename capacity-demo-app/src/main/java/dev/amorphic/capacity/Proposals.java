package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What the governor proposes when the disk is running out, one thing at a time and the cheapest first: delete what
 * needn't be kept, then move what needn't be quick to read. After each there is a new forecast, so nothing more is
 * proposed than is needed. A person approves each one, or has approved its kind in advance ({@link Standing}), and what
 * came of it is recorded.
 */
final class Proposals {

    static final String DELETE = "delete";
    static final String MOVE = "move";
    static final String UNDO = "undo";
    /** Who must agree to a move, which loses nothing: whoever is in charge of the system. A deletion needs the owner. */
    static final String IN_CHARGE = "in-charge";

    private final Holdings holdings;
    private final Governor governor;
    private final Store store;
    private final Deletions deletions;
    private final Moves moves;
    private final Standing standing;
    private final Lines<Shown> shown;
    private final Lines<Decision> decisions;

    Proposals(Holdings holdings, Governor governor, Store store, Deletions deletions, Moves moves, Standing standing,
            Path records) {
        this.holdings = holdings;
        this.governor = governor;
        this.store = store;
        this.deletions = deletions;
        this.moves = moves;
        this.standing = standing;
        this.shown = new Lines<>(records.resolve("proposed.jsonl"), Shown.class);
        this.decisions = new Lines<>(records.resolve("decisions.jsonl"), Decision.class);
    }

    /** What a proposal covered when it was first made. It may shrink after that, and never grows: see {@link Proposal}. */
    record Shown(String id, List<String> items) {}

    /** Where a move would take the data: how much longer each file takes to come from there, and what it costs a month. */
    record To(String place, long delayMillis, BigDecimal monthly, String currency) {}

    /**
     * A change the governor proposes. Its id names the last night it covers, and what it covers is fixed when it is
     * first made, so approving it never does more than was shown: a night released since waits for the next proposal.
     *
     * @param action   delete or move
     * @param approver who must approve it: the data's owner for a deletion, or {@link #IN_CHARGE}
     * @param items    the nights it covers, oldest first
     * @param spared   those old enough to delete that something still uses, and what does
     * @param rebuild  the kinds of data a deleted one can be made again from; none if it can't be
     * @param fullOn   the first night that wouldn't fit afterwards, if it is heading there
     * @param to       for a move, where to
     */
    record Proposal(String id, String action, String dataset, String approver, List<String> items, long bytes,
            List<Uses.Use> spared, List<String> rebuild, LocalDate fullOn, To to) {
        private Proposal leaving(LocalDate fullOn) {
            return new Proposal(id, action, dataset, approver, items, bytes, spared, rebuild, fullOn, to);
        }
    }

    /**
     * An approval, or a move undone, and what came of it.
     *
     * @param items        how many nights it did, which is fewer than it covered if it {@code stopped}
     * @param promised     the room it should have made; below nothing for a move undone, which takes room
     * @param made         the room the disk then had that it hadn't before
     * @param stopped      what stopped it part of the way, or null
     * @param fullOnBefore counting what is approved in advance, as {@code fullOnAfter} does, the night the disk would have been full, or null if it already was or wasn't heading there
     * @param fullOnAfter  the night it would be now, or null if it isn't heading there
     * @param standing     whether it was done under an approval given in advance, by the same person
     */
    record Decision(LocalDate after, String action, String proposal, String by, String as, String dataset, int items,
            long promised, long made, List<Uses.Use> spared, String stopped, LocalDate fullOnBefore,
            LocalDate fullOnAfter, boolean standing) {}

    /** Keeps a proposal to what it covered when it was first made for somebody to see. */
    final class Fixed {
        private final boolean seen;

        private Fixed(boolean seen) {
            this.seen = seen;
        }

        List<Disk.Item> among(String id, List<Disk.Item> items) {
            Optional<Shown> first = shown.all().stream().filter(s -> s.id().equals(id)).findFirst();
            if (first.isEmpty()) {
                if (seen && !items.isEmpty()) {
                    shown.add(new Shown(id, items.stream().map(Disk.Item::name).toList()));
                }
                return items;
            }
            Set<String> names = Set.copyOf(first.get().items());
            return items.stream().filter(i -> names.contains(i.name())).toList();
        }
    }

    /**
     * What the governor proposes now, if anything: nothing unless the disk is running out, and nothing new to ask for
     * while what is approved in advance will keep it clear.
     */
    synchronized Optional<Proposal> now() {
        return next(true).filter(p -> standing.covers(p).isPresent() || !standing.view().enough())
                .map(p -> p.leaving(standing.fullOnIf(p.bytes())));
    }

    /** After a night, carries out what is proposed for as long as it was approved in advance. */
    synchronized void afterNight() {
        for (Optional<Proposal> p = next(false); p.isPresent(); p = next(false)) {
            Standing.Given given = standing.covers(p.get()).orElse(null);
            if (given == null) {
                return; // somebody has to be asked
            }
            Decision d = carryOut(p.get(), given.by(), true);
            if (d.stopped() != null || d.made() <= 0) {
                return; // it is proposed again after the next night
            }
        }
    }

    private Optional<Proposal> next(boolean seen) {
        Governor.Outlook now = governor.now().filter(Governor::speaksUp).orElse(null);
        if (now == null) {
            return Optional.empty();
        }
        List<Holdings.Kind> kinds = holdings.view(now.night()).kinds();
        return first(kinds, k -> k.delete().items() > 0, k -> deletions.proposal(k, now.night(), new Fixed(seen)))
                .or(() -> first(kinds, k -> k.move().items() > 0, k -> moves.proposal(k, now.night(), new Fixed(seen))));
    }

    private Optional<Proposal> first(List<Holdings.Kind> kinds, Predicate<Holdings.Kind> some,
            Function<Holdings.Kind, Optional<Proposal>> propose) {
        return kinds.stream().filter(some).flatMap(k -> propose.apply(k).stream()).findFirst();
    }

    /**
     * Carries out the proposal {@code id}, if it is still what is proposed and {@code as} is who must agree to it. With
     * {@code always}, the same kind of change to the same data is approved from now on.
     */
    synchronized Decision approve(String id, String by, String as, boolean always) {
        Proposal p = now().filter(q -> q.id().equals(id)).orElseThrow(
                () -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
        Address dataset = Address.parse(p.dataset());
        if (!p.approver().equals(as)) {
            throw new IllegalArgumentException(p.action().equals(DELETE)
                    ? "the " + dataset.name() + " belong to " + p.approver() + ", who must approve deleting them; " + as + " can't"
                    : "whoever is in charge must approve a move; " + as + " can't");
        }
        LocalDate night = governor.now().orElseThrow().night();
        Decision d = carryOut(p, by, false);
        if (always && d.stopped() == null) {
            standing.give(p, by, night);
        }
        return d;
    }

    private Decision carryOut(Proposal p, String by, boolean inAdvance) {
        Address dataset = Address.parse(p.dataset());
        Governor.Outlook before = governor.now().orElseThrow();
        LocalDate heading = heading(before);
        long used = store.disk().usage().used();
        String stopped = null;
        if (p.action().equals(DELETE)) {
            deletions.delete(p, before.night(), by, p.approver());
        } else {
            stopped = moves.move(dataset, p.items(), Address.parse(p.to().place()), p.id(), by);
        }
        int done = (int) p.items().stream().filter(i -> store.disk().item(dataset.name(), i).isEmpty()).count();
        return record(before, p.action(), p.id(), by, p.approver(), p.dataset(), done, p.bytes(), used, p.spared(), stopped,
                heading, inAdvance);
    }

    /**
     * Brings back to the disk everything the move {@code id} took to slower storage, if it fits. If such moves
     * were approved in advance, that is taken back, or the next night would move them again.
     */
    synchronized Decision undo(String id, String by) {
        List<Store.Place> places = store.movedBy(id);
        if (places.isEmpty()) {
            throw new IllegalArgumentException("nothing that " + id + " moved is on slower storage"
                    + (id.startsWith(DELETE) ? "; a deletion can't be undone" : ""));
        }
        Address dataset = Address.of("dataset", Address.parse(places.get(0).item()).name());
        List<String> items = places.stream().map(p -> Address.parse(p.item()).qualifiers().get("id")).toList();
        long bytes = items.stream().flatMap(i -> store.item(dataset, i).stream()).mapToLong(Disk.Item::bytes).sum();
        Disk.Usage usage = store.disk().usage();
        if (bytes > usage.free()) {
            throw new IllegalArgumentException("they need " + Disk.kb(bytes) + " and the disk has " + Disk.kb(usage.free())
                    + " free, so they stay where they are");
        }
        Governor.Outlook before = governor.now().orElseThrow();
        LocalDate heading = heading(before);
        String stopped = moves.move(dataset, items, Store.DISK, id, by);
        int done = items.size() - store.movedBy(id).size();
        String kind = Standing.id(MOVE, dataset);
        if (standing.given(kind)) {
            standing.takeBack(kind, by, before.night());
        }
        return record(before, UNDO, id, by, IN_CHARGE, dataset.toString(), done, -bytes, usage.used(), List.of(), stopped,
                heading, false);
    }

    private LocalDate heading(Governor.Outlook before) {
        return before.state() == Governor.State.FULL ? null : standing.fullOnIf(0);
    }

    private Decision record(Governor.Outlook before, String action, String id, String by, String as, String dataset,
            int items, long promised, long usedBefore, List<Uses.Use> spared, String stopped,
            LocalDate heading, boolean inAdvance) {
        Decision d = new Decision(before.night(), action, id, by, as, dataset, items, promised,
                usedBefore - store.disk().usage().used(), spared, stopped, heading, standing.fullOnIf(0), inAdvance);
        decisions.add(d);
        return d;
    }

    /** Every decision so far, oldest first. */
    List<Decision> decisions() {
        return decisions.all();
    }
}

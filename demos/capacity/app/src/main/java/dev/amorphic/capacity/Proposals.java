package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import dev.amorphic.catalogue.Entry;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.delivery.Retention;
import dev.amorphic.delivery.Storage;
import dev.amorphic.records.JsonLines;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What the governor proposes when the disk is running out, one thing at a time and the cheapest first: delete what
 * needn't be kept, then move what needn't be quick to read, then ask about data nobody has described, and buy storage
 * last, when even all of that leaves too little free. After each there is a new forecast, so nothing more is
 * proposed than is needed. A person approves each one, or has approved its kind in advance ({@link Standing}), and what
 * came of it is recorded.
 */
final class Proposals {

    static final String DELETE = "delete";
    static final String MOVE = "move";
    static final String UNDO = "undo";
    static final String BUY = "buy";
    static final String ANSWER = "answer";
    /** Who writes to the catalogue, for whoever answered or approved. */
    static final String GOVERNOR = "governor";
    /** Who must agree to a move, which loses nothing, or a purchase: whoever is in charge. A deletion needs the owner. */
    static final String IN_CHARGE = "in-charge";

    private final Holdings holdings;
    private final Governor governor;
    private final Store store;
    private final Deletions deletions;
    private final Moves moves;
    private final Standing standing;
    private final Ahead ahead;
    private final FileCatalogue catalogue;
    private final JsonLines<Shown> shown;
    private final Decisions log;
    private final Approvals approvals;

    Proposals(Holdings holdings, Governor governor, Store store, Deletions deletions, Moves moves, Standing standing,
            Ahead ahead, FileCatalogue catalogue, Path records) {
        this.holdings = holdings;
        this.governor = governor;
        this.store = store;
        this.deletions = deletions;
        this.moves = moves;
        this.standing = standing;
        this.ahead = ahead;
        this.catalogue = catalogue;
        this.shown = new JsonLines<>(records.resolve("proposed.jsonl"), Shown.class);
        this.log = DecisionLog.open(records);
        this.approvals = new Approvals(log, Clock.systemUTC(), null);
    }

    /** What a proposal covered when it was first made. It may shrink after that, and never grows: see {@link Proposal}. */
    record Shown(String id, List<String> items) {}

    /** Where a move would take the data: how much longer each file takes to come from there, and what it costs a month. */
    record To(String place, long delayMillis, BigDecimal monthly, String currency) {}

    /**
     * More storage: the smallest there is to buy that keeps enough free for a year, with all that the specifications
     * allow deleted or moved as it comes of age.
     *
     * @param needed  how much the disk would have to hold for that, if it could be had in any size
     * @param size    how much it would hold
     * @param step    how much is sold at a time
     * @param before  what the disk costs a month now
     * @param monthly what it would cost
     */
    record Purchase(long needed, long size, long step, BigDecimal before, BigDecimal monthly, String currency) {}

    /**
     * What the governor has to ask, because nobody has said: what a kind of data is, whose, and what it needs.
     *
     * @param owner whose it is, if that much is known, or null
     */
    record Question(String dataset, String owner, int items, long bytes) {}

    /**
     * A change the governor proposes. Its id names the last night it covers, and what it covers is fixed when it is
     * first made, so approving it never does more than was shown: a night released since waits for the next proposal.
     *
     * @param action   delete, move or buy
     * @param dataset  the kind of data, or for a purchase, the storage
     * @param approver who must approve it: the data's owner for a deletion, or {@link #IN_CHARGE}
     * @param items    the nights it covers, oldest first; none for a purchase
     * @param bytes    the room it makes
     * @param spared   those old enough to delete that something still uses, and what does
     * @param rebuild  the kinds of data a deleted one can be made again from; none if it can't be
     * @param fullOn   the first night that wouldn't fit afterwards, if it is heading there
     * @param to       for a move, where to
     * @param purchase for a purchase, what is bought
     * @param undated  whether its items' names don't say which night they are for
     */
    record Proposal(String id, String action, String dataset, String approver, List<String> items, long bytes,
            List<Uses.Use> spared, List<String> rebuild, LocalDate fullOn, To to, Purchase purchase,
            boolean undated) {
        private Proposal leaving(LocalDate fullOn) {
            return new Proposal(id, action, dataset, approver, items, bytes, spared, rebuild, fullOn, to,
                    purchase, undated);
        }
    }

    /**
     * An approval, a move undone or a question answered, and what came of it.
     *
     * @param items        how many nights it did, which is fewer than it covered if it {@code stopped}
     * @param promised     the room it should have made; below nothing for a move undone, which takes room
     * @param made         the room the disk then had that it hadn't before
     * @param stopped      what stopped it part of the way, or null
     * @param fullOnBefore counting what is approved in advance, as {@code fullOnAfter} does, the night the disk would have
     *                     been full, or null if it already was or wasn't heading there
     * @param fullOnAfter  the night it would be now, or null if it isn't heading there
     * @param standing     whether it was done under an approval given in advance, by the same person
     * @param undated      whether the items' names don't say which night they are for
     * @param alreadyFull  whether the disk was already full
     * @param needs        for an answer, what the data needs, as the catalogue now has it
     */
    record Decision(LocalDate after, String action, String proposal, String by, String as, String dataset, int items,
            long promised, long made, List<Uses.Use> spared, String stopped, LocalDate fullOnBefore,
            LocalDate fullOnAfter, boolean standing, boolean undated, boolean alreadyFull, Object needs) {}

    static boolean undated(List<Disk.Item> items) {
        return items.stream().anyMatch(i -> Holdings.made(i).isEmpty());
    }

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
        Standing.View view = standing.view();
        return next(true).filter(p -> standing.covers(p).isPresent() || !view.enough() || view.tight() != null)
                .or(this::purchase)
                .map(p -> p.leaving(standing.fullOnIf(p.bytes())));
    }

    /**
     * What the governor has to ask, if anything: nothing while there is something left to delete or move, or while that
     * leaves enough free. The largest kind that nobody has described comes first.
     */
    synchronized Optional<Question> question() {
        if (ahead.tight().isEmpty() || next(true).isPresent()) {
            return Optional.empty();
        }
        return holdings.view(governor.now().orElseThrow().night()).kinds().stream().filter(Holdings.Kind::ask).findFirst()
                .map(k -> new Question(k.dataset(), k.owner(), k.all().items(), k.all().bytes()));
    }

    /**
     * Records what {@code owner} says a kind of data is and needs, as its entry in the catalogue, so nobody is asked
     * again. It can be said before it is asked, and only where nobody has said it yet.
     */
    synchronized Decision answer(Address dataset, String by, String owner, String keep, String quick, String description) {
        Governor.Outlook before = governor.now().orElseThrow(
                () -> new IllegalStateException("no night has run yet, so there is nothing to answer"));
        Holdings.Kind kind = holdings.view(before.night()).kinds().stream()
                .filter(k -> k.dataset().equals(dataset.toString())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("there is no " + dataset.name() + " on the disk"));
        if (!kind.ask()) {
            throw new IllegalArgumentException("the catalogue already says what the " + dataset.name() + " need");
        }
        if (kind.owner() != null && !kind.owner().equals(owner)) {
            throw new IllegalArgumentException("the " + dataset.name() + " belong to " + kind.owner() + ", who must say; "
                    + owner + " can't");
        }
        ObjectNode retention = JsonNodeFactory.instance.objectNode().put("keep", keep);
        if (quick != null) {
            retention.put("quick", quick);
        }
        Retention.read(retention); // in its own words, if it makes no sense
        LocalDate heading = heading(before);
        add(dataset, Map.of("about", JsonNodeFactory.instance.objectNode().put("description", description)
                .put("owner", owner), "retention", retention), "Said by " + by + " for " + owner + ", after the night of "
                + before.night() + ".");
        Decision d = new Decision(before.night(), ANSWER, ANSWER + "-" + dataset.name(), by, owner, dataset.toString(),
                kind.all().items(), 0, 0, List.of(), null, heading, standing.fullOnIf(0), false, false,
                before.state() == Governor.State.FULL, retention);
        dev.amorphic.approval.Proposal asked = new dev.amorphic.approval.Proposal(d.proposal(), ANSWER, dataset,
                "Nobody had said what the " + dataset.name() + " are, whose they are, or what they need.", List.of(),
                Approvers.named(owner), null, null, false);
        return made(before.night(), asked, by, owner, () -> d);
    }

    /** Starts the customers' report, which the catalogue describes and nobody has asked for yet, from {@code night} on. */
    synchronized void startCustomers(String by, LocalDate night) {
        Entry outcome = catalogue.current().entries().stream().filter(e -> e.address().equals(Memory.FIRST))
                .findFirst().orElseThrow(() -> new IllegalStateException("the catalogue has no customers' report"));
        if (catalogue.current().entries().stream().anyMatch(e -> Nights.CUSTOMERS.matches(e.address()) && Nights.started(e))) {
            throw new IllegalStateException("the customers' report has already started");
        }
        add(outcome.address(), Map.of("visibility", JsonNodeFactory.instance.objectNode().put("stage", "everyone")),
                "Started by " + by + ", from the night of " + night + ".");
    }

    private void add(Address entry, Map<String, JsonNode> aspects, String note) {
        if (catalogue.append(GOVERNOR, entry, aspects, note) instanceof FileCatalogue.Refused r) {
            throw new IllegalStateException("nothing has changed: " + r.reason());
        }
    }

    /**
     * Storage, last of all: when all that the specifications allow still leaves too little free. It waits for an answer
     * if somebody has to be asked, unless the disk would fill meanwhile. Then what nobody described is taken to stay.
     */
    private Optional<Proposal> purchase() {
        Ahead.Tight tight = ahead.tight().orElse(null);
        if (tight == null || (!tight.full() && question().isPresent())) {
            return Optional.empty();
        }
        Storage now = CapacityConfig.storage(catalogue.current(), Store.DISK);
        long needed = ahead.needed();
        return now.holding(needed).filter(s -> s.size() > now.size()).map(s -> new Proposal(
                BUY + "-" + Store.DISK.name() + "-of-" + s.size() / 1_000_000 + "-mb", BUY, Store.DISK.toString(), IN_CHARGE,
                List.of(), s.size() - now.size(), List.of(), List.of(), null, null,
                new Purchase(needed, s.size(), s.step(), now.monthly(), s.monthly(), s.currency()), false));
    }

    /**
     * Buys it: the catalogue says the disk holds more from now on, and so it does. Nothing is paid, since the disk is a
     * folder and the prices are invented.
     */
    private void buy(Purchase bought, String proposal, String by) {
        Storage now = CapacityConfig.storage(catalogue.current(), Store.DISK);
        add(Store.DISK, Map.of("storage", now.holding(bought.size()).orElseThrow().json()),
                proposal + ", approved by " + by + ".");
        store.disk().resize(bought.size());
    }

    /** After a night, carries out what is proposed for as long as it was approved in advance. */
    synchronized void afterNight() {
        holdings.notice(governor.now().orElseThrow().night());
        for (Optional<Proposal> p = next(false); p.isPresent(); p = next(false)) {
            Standing.Given given = standing.covers(p.get()).orElse(null);
            if (given == null) {
                return; // somebody has to be asked
            }
            Proposal q = p.get();
            Decision d = made(governor.now().orElseThrow().night(), shared(q), given.by(), q.approver(),
                    () -> carryOut(q, given.by(), true));
            if (d.stopped() != null || d.made() <= 0) {
                return; // it is proposed again after the next night
            }
        }
    }

    private Optional<Proposal> next(boolean seen) {
        Governor.Outlook now = governor.now().orElse(null);
        if (now == null || (!Governor.speaksUp(now) && ahead.tight().isEmpty())) {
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
                    : "whoever is in charge must approve a " + (p.action().equals(BUY) ? "purchase" : "move") + "; " + as + " can't");
        }
        if (always && p.action().equals(BUY)) {
            throw new IllegalArgumentException("a purchase is approved one at a time, so without --always");
        }
        LocalDate night = governor.now().orElseThrow().night();
        Decision d = made(night, shared(p), by, as, () -> carryOut(p, by, false));
        if (always && d.stopped() == null) {
            standing.give(p, by, night);
        }
        return d;
    }

    private Decision carryOut(Proposal p, String by, boolean inAdvance) {
        Address dataset = Address.parse(p.dataset());
        Governor.Outlook before = governor.now().orElseThrow();
        LocalDate heading = heading(before);
        long free = store.disk().usage().free();
        String stopped = null;
        if (p.action().equals(DELETE)) {
            deletions.delete(p, before.night(), by, p.approver());
        } else if (p.action().equals(BUY)) {
            buy(p.purchase(), p.id(), by);
        } else {
            stopped = moves.move(dataset, p.items(), Address.parse(p.to().place()), p.id(), by);
        }
        int done = (int) p.items().stream().filter(i -> store.disk().item(dataset.name(), i).isEmpty()).count();
        return record(before, p.action(), p.id(), by, p.approver(), p.dataset(), done, p.bytes(), free, p.spared(), stopped,
                heading, inAdvance, p.undated());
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
        Decision d = record(before, UNDO, id, by, IN_CHARGE, dataset.toString(), done, -bytes, usage.free(), List.of(), stopped,
                heading, false, items.stream().anyMatch(i -> !i.matches("\\d{4}-\\d\\d-\\d\\d")));
        approvals.on(before.night().toString()).byHand(by, UNDO, dataset, "Brings back to the disk what " + id
                + " moved to slower storage.", List.of(), List.of(), DecisionLog.details(d), false);
        return d;
    }

    private LocalDate heading(Governor.Outlook before) {
        return before.state() == Governor.State.FULL ? null : standing.fullOnIf(0);
    }

    private Decision record(Governor.Outlook before, String action, String id, String by, String as, String dataset,
            int items, long promised, long freeBefore, List<Uses.Use> spared, String stopped,
            LocalDate heading, boolean inAdvance, boolean undated) {
        return new Decision(before.night(), action, id, by, as, dataset, items, promised,
                store.disk().usage().free() - freeBefore, spared, stopped, heading, standing.fullOnIf(0), inAdvance, undated,
                before.state() == Governor.State.FULL, null);
    }

    /** Carries out {@code p} through the shared governor, which records it with this demo's record of what was done. */
    private Decision made(LocalDate night, dev.amorphic.approval.Proposal p, String by, String as,
            java.util.function.Supplier<Decision> doing) {
        Decision[] done = new Decision[1];
        Approvals.Answer answer = approvals.on(night.toString()).carryingOut(p.id(), List.of(p), by, as, x -> {
            done[0] = doing.get();
            return new Approvals.Done(List.of(), DecisionLog.details(done[0]));
        });
        if (answer instanceof Approvals.Answer.Refused refused) {
            throw new IllegalArgumentException(refused.why());
        }
        return done[0];
    }

    /** A proposal as the shared governor knows it: who must approve it, and what it is about. */
    private static dev.amorphic.approval.Proposal shared(Proposal p) {
        String name = Address.parse(p.dataset()).name();
        String why = switch (p.action()) {
            case DELETE -> "The " + name + " for " + p.items().size() + " nights needn't be kept, and the disk is running out.";
            case MOVE -> "The " + name + " for " + p.items().size() + " nights needn't be quick to read, and the disk is running out.";
            default -> "Even all that may be deleted or moved leaves too little free.";
        };
        return new dev.amorphic.approval.Proposal(p.id(), p.action(), Address.parse(p.dataset()), why, List.of(),
                Approvers.named(p.approver()), null, null, false);
    }

    /** Every decision about room on the disk so far, oldest first. */
    List<Decision> decisions() {
        return log.all().stream().filter(DecisionLog::room)
                .map(d -> DecisionLog.own(d, Decision.class)).toList();
    }
}

package dev.amorphic.lens;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.Proposal;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The lenses there are, who has agreed to them, and the only way to look through one (spec 08).
 *
 * <p>An agreement is for one lens over one item. The lens's owner gives one, and whoever speaks for the item the other,
 * and they have to be two people. Each can take it back.
 *
 * <p>Items that come and go, and that one person speaks for, can be a {@link Item.Group}. A lens is then agreed once, for
 * all of them.
 */
public final class Lenses {

    private final Map<Address, Lens> lenses = new LinkedHashMap<>();
    private final Function<Address, Optional<Item>> items;
    private final Approvals approvals;
    private final Path looks;
    private final Clock clock;

    /**
     * @param items     finds what is recorded about an address
     * @param decisions where agreements are kept
     * @param looks     the file every look is kept in, one line each
     * @param clock     the time, and the place whose days count when an age is worked out
     */
    public Lenses(Collection<Lens> lenses, Function<Address, Optional<Item>> items, Decisions decisions, Path looks,
            Clock clock) {
        for (Lens lens : lenses) {
            if (this.lenses.put(lens.address(), lens) != null) {
                throw new IllegalArgumentException("there are two lenses called " + lens);
            }
        }
        this.items = Objects.requireNonNull(items);
        this.approvals = new Approvals(Objects.requireNonNull(decisions), clock, null);
        this.looks = Objects.requireNonNull(looks);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Agrees to {@code lens} being used on {@code item}, on this evidence. Evidence that doesn't pass is refused, whoever
     * asks.
     *
     * @param by who is agreeing
     * @param as whom they answer for: the lens's owner, or whoever speaks for the item
     */
    public synchronized Approvals.Answer agree(Address lens, Address item, Evidence evidence, String by, String as) {
        return agree(lens, alone(item(item)), evidence, by, as);
    }

    /**
     * Agrees to {@code lens} being used on everything in {@code group}, whatever comes to be in it.
     *
     * @param as whom they answer for: the lens's owner, or whoever speaks for the group
     */
    public synchronized Approvals.Answer agreeForAll(Address lens, Item.Group group, Evidence evidence, String by, String as) {
        return agree(lens, group, evidence, by, as);
    }

    private Approvals.Answer agree(Address lens, Item.Group over, Evidence evidence, String by, String as) {
        Lens found = lens(lens);
        List<String> faults = evidence.faults(found);
        if (!faults.isEmpty()) {
            return new Approvals.Answer.Refused(String.join("; ", faults));
        }
        Proposal proposal = proposal(found, over, evidence.inWords());
        if (by == null || by.isBlank()) {
            return new Approvals.Answer.Refused("an agreement needs the name of whoever gives it");
        }
        if (approvals.standing(proposal).given().stream().anyMatch(g -> by.equals(g.by()))) {
            return new Approvals.Answer.Refused(by + " has already agreed, and somebody else has to as well");
        }
        return approvals.approve(proposal.id(), List.of(proposal), by, as, null);
    }

    /** Takes an agreement back, for {@code why}. From then on nobody sees {@code item} through {@code lens}. */
    public synchronized Approvals.Answer takeBack(Address lens, Address item, String by, String as, String why) {
        return takeBackForAll(lens, alone(item(item)), by, as, why);
    }

    /** Takes back what was agreed for everything in {@code group}. */
    public synchronized Approvals.Answer takeBackForAll(Address lens, Item.Group group, String by, String as, String why) {
        Proposal proposal = proposal(lens(lens), group, List.of());
        return approvals.withdraw(proposal.id(), List.of(proposal), by, as, why, null);
    }

    /**
     * Looks at {@code item} as {@code viewer}, for {@code purpose}. The lens isn't asked for: it follows from what the
     * viewer is to the item, and what they are doing. A look that can't be recorded shows nothing.
     */
    public View look(String viewer, Address item, String purpose) {
        Instant now = clock.instant();
        Look look = through(viewer, item, purpose, now);
        return kept(now, viewer, item, purpose, List.of(look), look.cameTo()) ? look.view() : UNKEPT;
    }

    /**
     * Looks at each of {@code items}, all of them in {@code group}, at one moment. It is recorded as one look at the group:
     * how many were seen, and not which. One that isn't in the group isn't seen.
     */
    public Map<Address, View> lookAtEach(String viewer, Item.Group group, Collection<Address> items, String purpose) {
        Instant now = clock.instant();
        Map<Address, Look> found = new LinkedHashMap<>();
        for (Address item : items) {
            boolean inIt = this.items.apply(item).map(i -> group.equals(i.group())).orElse(false);
            found.put(item, inIt ? through(viewer, item, purpose, now) : Look.nothing("not one of " + group));
        }
        Map<String, Long> cameTo = found.values().stream()
                .collect(Collectors.groupingBy(Look::cameTo, java.util.TreeMap::new, Collectors.counting()));
        boolean kept = kept(now, viewer, group.address(), purpose, found.values(), cameTo.isEmpty() ? "there were none"
                : cameTo.entrySet().stream().map(e -> e.getValue() + ": " + e.getKey()).collect(Collectors.joining("; ")));
        Map<Address, View> views = new LinkedHashMap<>();
        found.forEach((item, look) -> views.put(item, kept ? look.view() : UNKEPT));
        return views;
    }

    private static final View UNKEPT = new View.Nothing("this look couldn't be recorded, so nothing is shown");

    /** Records a look, and says whether that worked. */
    private boolean kept(Instant now, String viewer, Address at, String purpose, Collection<Look> found, String cameTo) {
        String through = found.stream().filter(l -> l.view() instanceof View.Through)
                .map(l -> ((View.Through) l.view()).lens().toString()).distinct().sorted().collect(Collectors.joining(", "));
        try {
            JsonLines.append(looks, new Looked(Looked.SCHEMA, now, viewer, at.toString(), purpose,
                    through.isEmpty() ? null : through, cameTo));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Every look so far, oldest first. */
    public List<Looked> looks() {
        return new JsonLines<>(looks, Looked.class).all();
    }

    private record Look(View view, String cameTo) {
        static Look nothing(String why) {
            return new Look(View.Nothing.NO_LENS, why);
        }
    }

    private Look through(String viewer, Address address, String purpose, Instant now) {
        Optional<Item> found = items.apply(address);
        if (found.isEmpty()) {
            return Look.nothing("no such item");
        }
        Item item = found.get();
        Set<String> relationships = item.relationshipsOf(viewer);
        if (relationships.isEmpty()) {
            return Look.nothing("the viewer has no relationship with it");
        }
        // The newest version of each lens that is agreed.
        Collection<Lens> fit = lenses.values().stream()
                .filter(l -> relationships.contains(l.relationship()) && l.purpose().equals(purpose))
                .filter(l -> !l.owner().equals(item.speaker()))
                .filter(l -> approvals.standing(proposal(l, over(item), List.of())).complete())
                .collect(Collectors.toMap(l -> l.address().name(), l -> l, BinaryOperator.maxBy(
                        Comparator.comparing(l -> l.address().version().orElseThrow()))))
                .values();
        if (fit.isEmpty()) {
            return Look.nothing("no lens is agreed for " + String.join(" or ", relationships) + " and this purpose");
        }
        if (fit.size() > 1) {
            return Look.nothing("more than one lens fits, and they can't be put together: "
                    + fit.stream().map(Lens::toString).sorted().collect(Collectors.joining(", ")));
        }
        Lens lens = fit.iterator().next();
        Map<String, View.Seen> seen = lens.see(item, LocalDate.ofInstant(now, clock.getZone()));
        View.Through view = new View.Through(address, lens.address(), now, seen, lens.missing(seen));
        return new Look(view, view.enough() ? "seen" : "seen, but not enough");
    }

    /** What a lens over {@code item} is agreed for: everything in its group, or only itself. */
    private static Item.Group over(Item item) {
        return item.group() != null ? item.group() : new Item.Group(item.address(), item.speaker());
    }

    /** Only {@code item}, which can't be done for one of many: it would be agreed for all of them unasked. */
    private static Item.Group alone(Item item) {
        if (item.group() != null) {
            throw new IllegalArgumentException(item + " is one of " + item.group() + ", so a lens is agreed for all of them");
        }
        return over(item);
    }

    /** One lens over one item, or over all of a group. Its name holds the lens's fingerprint, so an edited lens has to be agreed to again. */
    private static Proposal proposal(Lens lens, Item.Group item, List<String> evidence) {
        if (lens.owner().equals(item.speaker())) {
            throw new IllegalArgumentException(lens.owner() + " owns " + lens + " and speaks for " + item
                    + ", so nobody else would have to agree");
        }
        return new Proposal(lens + " over " + item + " as written in " + lens.fingerprint(), "lens", lens.address(),
                lens.description(), evidence, Approvers.every(List.of(new Approvers.Owner(lens.owner(), List.of("the lens")),
                        new Approvers.Owner(item.speaker(), List.of("the item")))), List.of(), null, false);
    }

    private Lens lens(Address address) {
        return Optional.ofNullable(lenses.get(address))
                .orElseThrow(() -> new IllegalArgumentException("there is no lens called " + address));
    }

    private Item item(Address address) {
        return items.apply(address)
                .orElseThrow(() -> new IllegalArgumentException("nothing is recorded about " + address));
    }
}

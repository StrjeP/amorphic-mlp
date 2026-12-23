package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.Decisions;
import dev.amorphic.approval.InAdvance;
import dev.amorphic.delivery.Retention.Allows;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * What has been approved in advance: one kind of change to one kind of data, from then on. It is given by whoever would
 * have to approve each change, while approving one, so they have seen what they are agreeing to. It changes who is
 * asked and nothing else: everything that is checked before a change is still checked.
 *
 * <p>Each is kept in the demo's one decision log through the shared governor ({@link InAdvance}); those given before
 * that are still read from their own file.
 *
 * <p>It is an approval of what the data's specification said at the time. If that changes, or the data has another
 * owner, it no longer holds and the governor asks again.
 */
final class Standing {

    private final Holdings holdings;
    private final Governor governor;
    private final Ahead ahead;
    private final Decisions log;
    private final InAdvance inAdvance;
    /** Those kept before the one log, as the shared governor reads them. */
    private final List<Decision> before;

    Standing(Holdings holdings, Governor governor, Ahead ahead, Path records) {
        this.holdings = holdings;
        this.governor = governor;
        this.ahead = ahead;
        this.log = DecisionLog.open(records);
        this.inAdvance = new InAdvance(log, Clock.systemUTC(), null);
        this.before = DecisionLog.before(records, DecisionLog.STANDING_BEFORE, Given.class).stream()
                .map(g -> InAdvance.decision(shared(g), null)).toList();
    }

    /**
     * An approval in advance, or one taken back.
     *
     * @param id    what kind of change to what data, such as {@code delete-working-copies}
     * @param as    who {@code by} answered for: the data's owner, or in-charge
     * @param needs what the data's specification said when it was given
     * @param since the night after which it was given
     * @param held  false when this takes it back
     */
    record Given(String id, String action, String dataset, String by, String as, String needs, LocalDate since,
            boolean held) {}

    /** One approval in advance, and whether it still holds: not if the specification or the owner has changed. */
    record Held(Given given, boolean holds) {}

    /**
     * What is approved in advance, and where the disk is heading with it.
     *
     * @param enough  whether the disk keeps free what the rules say for longer than the governor needs to act, so nobody
     *                is asked for more
     * @param shortOn the first night that leaves less free than that, or null if there is none within a year
     * @param fullOn  the first night that won't fit even so, or null if there is none within a year
     * @param tight   when too little will be free whatever is approved, or null if that isn't coming soon
     */
    record View(List<Held> approvals, boolean enough, LocalDate shortOn, Integer shortIn, LocalDate fullOn, Integer nights,
            Ahead.Tight tight) {}

    static String id(String action, Address dataset) {
        return action + "-" + dataset.name();
    }

    synchronized void give(Proposals.Proposal p, String by, LocalDate since) {
        Address dataset = Address.parse(p.dataset());
        inAdvance.on(since.toString()).give(p.action(), dataset, by, p.approver(), needs(dataset),
                "The same kind of change to the same data is approved from now on.");
    }

    /** Takes back {@code id}, so the governor asks again each time. Anyone may: it only means more is asked. */
    synchronized Given takeBack(String id, String by, LocalDate after) {
        Given g = all().get(id);
        if (g == null) {
            throw new IllegalArgumentException("nothing called " + id + " is approved in advance");
        }
        Given back = new Given(id, g.action(), g.dataset(), by, g.as(), g.needs(), after, false);
        InAdvance.Given taken = shared(back);
        log.add(InAdvance.decision(new InAdvance.Given(taken.kind(), taken.subject(), by, g.as(), g.needs(),
                Clock.systemUTC().instant(), taken.on(), false), "Taken back, so each change is asked for again."));
        return back;
    }

    /** The approval in advance that covers {@code p}, if there is one and it still holds. */
    synchronized Optional<Given> covers(Proposals.Proposal p) {
        return Optional.ofNullable(all().get(id(p.action(), Address.parse(p.dataset())))).filter(this::holds);
    }

    boolean given(String id) {
        return all().containsKey(id);
    }

    private Map<String, Given> all() {
        Map<String, Given> held = new LinkedHashMap<>();
        for (InAdvance.Given g : InAdvance.held(Stream.concat(before.stream(), log.all().stream()).toList())) {
            Given own = own(g);
            held.put(own.id(), own);
        }
        return held;
    }

    /** One as the shared governor keeps it. */
    static InAdvance.Given shared(Given g) {
        return new InAdvance.Given(g.action(), Address.parse(g.dataset()), g.by(), g.as(), g.needs(), null,
                g.since().toString(), g.held());
    }

    static Given own(InAdvance.Given g) {
        return new Given(id(g.kind(), g.subject()), g.kind(), g.subject().toString(), g.by(), g.as(), g.needs(),
                LocalDate.parse(g.on()), g.held());
    }

    /** It holds while the data needs what it did, and whoever approved it still would: in-charge, or the owner. */
    private boolean holds(Given g) {
        Address dataset = Address.parse(g.dataset());
        java.util.List<String> approvers = new java.util.ArrayList<>(List.of(Proposals.IN_CHARGE));
        holdings.owner(dataset).ifPresent(approvers::add);
        return shared(g).holds(needs(dataset), approvers);
    }

    private String needs(Address dataset) {
        return holdings.retention(dataset).map(r -> r.json().toString()).orElse("");
    }

    synchronized View view() {
        List<Held> approvals = all().values().stream().map(g -> new Held(g, holds(g))).toList();
        Governor.Outlook now = governor.now().orElse(null);
        Ahead.Tight tight = ahead.tight().orElse(null);
        if (now == null || governor.line().isEmpty() || now.state() == Governor.State.FULL
                || approvals.stream().noneMatch(Held::holds)) {
            return new View(approvals, false, null, null, null, null, tight);
        }
        LocalDate fullOn = fullOnIf(0);
        LocalDate shortOn = fullOnIf(-ahead.keep());
        Integer shortIn = away(now.night(), shortOn);
        return new View(approvals, shortIn == null || shortIn > governor.actWithin(), shortOn, shortIn, fullOn,
                away(now.night(), fullOn), tight);
    }

    private static Integer away(LocalDate night, LocalDate then) {
        return then == null ? null : (int) ChronoUnit.DAYS.between(night, then);
    }

    /**
     * The first night that won't fit if {@code room} bytes were made now, counting what is approved in advance, or null
     * if the disk isn't heading there.
     */
    synchronized LocalDate fullOnIf(long room) {
        Map<String, Set<Allows>> covered = new HashMap<>();
        all().values().stream().filter(this::holds).forEach(g -> covered
                .computeIfAbsent(Address.parse(g.dataset()).name(), k -> new HashSet<>())
                .add(g.action().equals(Proposals.DELETE) ? Allows.DELETE : Allows.MOVE));
        if (covered.isEmpty()) {
            return governor.fullOnIf(room).orElse(null);
        }
        long size = ahead.size() + room;
        return ahead.walk(covered).stream().filter(p -> p.used() > size).map(Governor.Point::night).findFirst().orElse(null);
    }
}

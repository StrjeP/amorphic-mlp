package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Retention;
import dev.amorphic.delivery.Retention.Allows;
import dev.amorphic.measure.Forecast;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What has been approved in advance: one kind of change to one kind of data, from then on. It is given by whoever would
 * have to approve each change, while approving one, so they have seen what they are agreeing to. It changes who is
 * asked and nothing else: everything that is checked before a change is still checked.
 *
 * <p>It is an approval of what the data's specification said at the time. If that changes, or the data has another
 * owner, it no longer holds and the governor asks again.
 */
final class Standing {

    private static final int HORIZON = 365;
    private static final int SAMPLE = 7;

    private final Holdings holdings;
    private final Governor governor;
    private final Disk disk;
    private final Uses uses;
    private final Lines<Given> lines;

    Standing(Holdings holdings, Governor governor, Disk disk, Uses uses, Path records) {
        this.holdings = holdings;
        this.governor = governor;
        this.disk = disk;
        this.uses = uses;
        this.lines = new Lines<>(records.resolve("standing.jsonl"), Given.class);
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
     * @param enough whether the disk stays clear of full for longer than the governor needs to act, so nobody is asked
     *               for more
     * @param fullOn the first night that won't fit even so, or null if there is none within a year
     */
    record View(List<Held> approvals, boolean enough, LocalDate fullOn, Integer nights) {}

    static String id(String action, Address dataset) {
        return action + "-" + dataset.name();
    }

    synchronized void give(Proposals.Proposal p, String by, LocalDate since) {
        Address dataset = Address.parse(p.dataset());
        lines.add(new Given(id(p.action(), dataset), p.action(), p.dataset(), by, p.approver(), needs(dataset), since, true));
    }

    /** Takes back {@code id}, so the governor asks again each time. Anyone may: it only means more is asked. */
    synchronized Given takeBack(String id, String by, LocalDate after) {
        Given g = all().get(id);
        if (g == null) {
            throw new IllegalArgumentException("nothing called " + id + " is approved in advance");
        }
        Given back = new Given(id, g.action(), g.dataset(), by, g.as(), g.needs(), after, false);
        lines.add(back);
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
        for (Given g : lines.all()) {
            if (g.held()) {
                held.put(g.id(), g);
            } else {
                held.remove(g.id());
            }
        }
        return held;
    }

    private boolean holds(Given g) {
        Address dataset = Address.parse(g.dataset());
        return g.needs().equals(needs(dataset)) && (g.as().equals(Proposals.IN_CHARGE)
                || g.as().equals(holdings.owner(dataset).orElse(null)));
    }

    private String needs(Address dataset) {
        return holdings.retention(dataset).map(r -> r.json().toString()).orElse("");
    }

    synchronized View view() {
        List<Held> approvals = all().values().stream().map(g -> new Held(g, holds(g))).toList();
        Governor.Outlook now = governor.now().orElse(null);
        Forecast line = governor.line().orElse(null);
        if (now == null || line == null || now.state() == Governor.State.FULL || approvals.stream().noneMatch(Held::holds)) {
            return new View(approvals, false, null, null);
        }
        LocalDate fullOn = fullOn(now.night(), Math.max(0, line.perDay()), approvals, 0);
        Integer nights = fullOn == null ? null : (int) ChronoUnit.DAYS.between(now.night(), fullOn);
        return new View(approvals, nights == null || nights > governor.actWithin(), fullOn, nights);
    }

    /**
     * The first night that won't fit if {@code room} bytes were made now, counting what is approved in advance, or null
     * if the disk isn't heading there.
     */
    synchronized LocalDate fullOnIf(long room) {
        List<Held> approvals = all().values().stream().map(g -> new Held(g, holds(g))).filter(Held::holds).toList();
        if (approvals.isEmpty()) {
            return governor.fullOnIf(room).orElse(null);
        }
        return governor.line().map(f -> fullOn(governor.now().orElseThrow().night(), Math.max(0, f.perDay()), approvals,
                room)).orElse(null);
    }

    /** One night's item of a kind some approval covers: what it takes, and what may be done with it without asking. */
    private record Going(Retention retention, Set<Allows> covered, LocalDate made, double bytes) {}

    /**
     * The first night that won't fit if each night adds {@code perNight} and, after it, whatever an approval covers
     * goes as it comes of age. A coming night's items are taken to be the same share of it as in the last few nights.
     */
    private LocalDate fullOn(LocalDate night, double perNight, List<Held> approvals, long room) {
        Map<String, Set<Allows>> covered = new HashMap<>();
        approvals.stream().filter(Held::holds).map(Held::given).forEach(g -> covered
                .computeIfAbsent(Address.parse(g.dataset()).name(), k -> new HashSet<>())
                .add(g.action().equals(Proposals.DELETE) ? Allows.DELETE : Allows.MOVE));
        Map<String, Retention> retention = new HashMap<>();
        Map<String, Set<String>> reserved = new HashMap<>();
        covered.keySet().forEach(folder -> {
            Address dataset = Address.of("dataset", folder);
            retention.put(folder, holdings.retention(dataset).orElseThrow());
            reserved.put(folder, uses.reservedItems(dataset));
        });

        List<Going> going = new ArrayList<>();
        Map<String, Long> recent = new HashMap<>();
        long all = 0;
        for (Disk.Item i : disk.items()) {
            LocalDate made = Holdings.made(i).orElse(null);
            if (made == null) {
                continue;
            }
            if (made.isAfter(night.minusDays(SAMPLE))) {
                recent.merge(i.folder(), i.bytes(), Long::sum);
                all += i.bytes();
            }
            if (covered.containsKey(i.folder()) && !reserved.get(i.folder()).contains(i.name())) {
                going.add(new Going(retention.get(i.folder()), covered.get(i.folder()), made, i.bytes()));
            }
        }
        double used = disk.usage().used() - room;
        long size = disk.usage().size();
        for (LocalDate d = night.plusDays(1); !d.isAfter(night.plusDays(HORIZON)); d = d.plusDays(1)) {
            used += perNight;
            if (used > size) {
                return d;
            }
            for (String folder : covered.keySet()) {
                double share = all == 0 ? 0 : (double) recent.getOrDefault(folder, 0L) / all;
                going.add(new Going(retention.get(folder), covered.get(folder), d, share * perNight));
            }
            LocalDate today = d;
            List<Going> now = going.stream().filter(g -> g.covered().contains(g.retention().allows(g.made(), today))).toList();
            used -= now.stream().mapToDouble(Going::bytes).sum();
            going.removeIf(g -> g.covered().contains(g.retention().allows(g.made(), today)));
        }
        return null;
    }
}

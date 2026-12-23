package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import dev.amorphic.delivery.Retention;
import dev.amorphic.delivery.Retention.Allows;
import dev.amorphic.measure.Forecast;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A year ahead, night by night: each night adds what the governor's line says, and then what may go without asking
 * goes as it comes of age. What may go is either what somebody has approved in advance ({@link Standing}), or
 * everything the data's specifications allow. The second says whether there is enough storage at all, since nothing
 * more can be had from the data itself.
 */
final class Ahead {

    /** How many nights it looks ahead, and so how long storage that is bought has to last. */
    static final int NIGHTS = 365;
    private static final int SAMPLE = 7;

    private final Holdings holdings;
    private final Governor governor;
    private final Disk disk;
    private final Uses uses;

    Ahead(Holdings holdings, Governor governor, Disk disk, Uses uses) {
        this.holdings = holdings;
        this.governor = governor;
        this.disk = disk;
        this.uses = uses;
    }

    /**
     * The night from which less of the disk is free than the rules keep free, though everything the specifications
     * allow is deleted or moved as it comes of age.
     *
     * @param nights how many nights away that is
     * @param keep   how much the rules keep free, in bytes
     * @param full   whether the disk would fill as well, as soon as the governor acts on
     */
    record Tight(LocalDate on, int nights, long keep, boolean full) {}

    /** How much the disk holds. */
    long size() {
        return disk.usage().size();
    }

    /** How much of it the rules keep free. */
    long keep() {
        return size() * governor.keepFree() / 100;
    }

    /** Whether the storage there is will be too little, soon enough to act on. Nothing with too few nights to tell. */
    Optional<Tight> tight() {
        Governor.Outlook now = governor.now().orElse(null);
        if (now == null) {
            return Optional.empty();
        }
        long size = size();
        long keep = keep();
        if (now.state() == Governor.State.FULL) {
            return Optional.of(new Tight(now.night(), 0, keep, true));
        }
        List<Governor.Point> soon = walk(allowed()).stream().limit(governor.actWithin()).toList();
        return soon.stream().filter(p -> p.used() > size - keep).findFirst().map(p -> new Tight(p.night(),
                (int) ChronoUnit.DAYS.between(now.night(), p.night()), keep,
                soon.stream().anyMatch(q -> q.used() > size)));
    }

    /** The smallest disk that keeps free what the rules say for the whole year ahead, in bytes. */
    long needed() {
        long most = walk(allowed()).stream().mapToLong(Governor.Point::used).max().orElse(disk.usage().used());
        return (long) Math.ceil(most * 100.0 / (100 - governor.keepFree()));
    }

    /**
     * What the specifications allow of each kind of data on the disk, by folder. Deleting isn't counted on where nobody
     * could approve it, or nobody has said who reads the data.
     */
    private Map<String, Set<Allows>> allowed() {
        Map<String, Set<Allows>> out = new HashMap<>();
        disk.usage().held().forEach(h -> {
            Address dataset = Address.of("dataset", h.folder());
            if (holdings.retention(dataset).isPresent()) {
                out.put(h.folder(), uses.known(dataset) && holdings.owner(dataset).isPresent()
                        ? Set.of(Allows.MOVE, Allows.DELETE) : Set.of(Allows.MOVE));
            }
        });
        return out;
    }

    /**
     * The most on the disk each night for a year, if the kinds of data in {@code going} are deleted or moved, as it
     * says, as they come of age. That is while the night is being written, before anything goes. A coming night's items
     * are taken to be the same share of it as in the last few nights, and what somebody reserved stays.
     */
    List<Governor.Point> walk(Map<String, Set<Allows>> going) {
        Forecast line = governor.line().orElse(null);
        if (line == null) {
            return List.of();
        }
        LocalDate night = governor.now().orElseThrow().night();
        double perNight = Math.max(0, line.perDay());
        Map<String, Retention> retention = new HashMap<>();
        Map<String, Set<String>> reserved = new HashMap<>();
        going.keySet().forEach(folder -> {
            Address dataset = Address.of("dataset", folder);
            retention.put(folder, holdings.retention(dataset).orElseThrow());
            reserved.put(folder, uses.reservedItems(dataset));
        });

        Map<LocalDate, Double> leaving = new HashMap<>();
        Map<String, Long> recent = new HashMap<>();
        long all = 0;
        for (Disk.Item i : disk.items()) {
            LocalDate since = holdings.since(i).orElse(null);
            if (since == null) {
                continue;
            }
            if (Holdings.made(i).isPresent() && since.isAfter(night.minusDays(SAMPLE))) {
                recent.merge(i.folder(), i.bytes(), Long::sum);
                all += i.bytes();
            }
            if (going.containsKey(i.folder()) && !reserved.get(i.folder()).contains(i.name())) {
                leaves(retention.get(i.folder()), going.get(i.folder()), since, night.plusDays(1))
                        .ifPresent(d -> leaving.merge(d, (double) i.bytes(), Double::sum));
            }
        }
        double used = disk.usage().used();
        List<Governor.Point> out = new ArrayList<>();
        for (LocalDate d = night.plusDays(1); !d.isAfter(night.plusDays(NIGHTS)); d = d.plusDays(1)) {
            used += perNight;
            out.add(new Governor.Point(d, Math.round(used)));
            for (String folder : going.keySet()) {
                double bytes = all == 0 ? 0 : perNight * recent.getOrDefault(folder, 0L) / all;
                leaves(retention.get(folder), going.get(folder), d, d)
                        .ifPresent(on -> leaving.merge(on, bytes, Double::sum));
            }
            used -= leaving.getOrDefault(d, 0.0);
        }
        return out;
    }

    /** The first night, from {@code first} on, on which an item made on {@code made} may go. */
    private static Optional<LocalDate> leaves(Retention retention, Set<Allows> going, LocalDate made, LocalDate first) {
        List<LocalDate> on = new ArrayList<>();
        if (going.contains(Allows.MOVE)) {
            after(retention.quick(), made, first).filter(d -> retention.allows(made, d) == Allows.MOVE).ifPresent(on::add);
        }
        if (going.contains(Allows.DELETE)) {
            after(retention.keep(), made, first).ifPresent(on::add);
        }
        return on.stream().min(LocalDate::compareTo);
    }

    private static Optional<LocalDate> after(Period period, LocalDate made, LocalDate first) {
        return Optional.ofNullable(period).map(made::plus).map(d -> d.isBefore(first) ? first : d);
    }
}

package dev.amorphic.pipeline;

import dev.amorphic.delivery.Delivery;
import dev.amorphic.delivery.DeliveryLog;
import dev.amorphic.envelope.Quality;
import dev.amorphic.planner.Clause;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * What a month's sales by book amount to, read from the delivery log: which nights are there, and what is known of all of
 * them. It is how data already made becomes something the planner can start from (act 2, slice 5).
 */
final class KeptSales {

    private final DeliveryLog log;

    KeptSales(DeliveryLog log) {
        this.log = log;
    }

    /** Each night's latest delivered sales by book in {@code month}. */
    Map<LocalDate, Delivery> nights(YearMonth month) {
        Map<LocalDate, Delivery> out = new TreeMap<>();
        log.deliveries().stream().filter(d -> d.location().equals(Books.LOCATION) && d.environment().equals(Delivery.LIVE)
                && d.cycle().startsWith(month.toString())).forEach(d -> out.put(LocalDate.parse(d.cycle()), d));
        return out;
    }

    /** The nights of {@code month} with no sales added up. */
    List<String> missing(YearMonth month) {
        Map<LocalDate, Delivery> nights = nights(month);
        return month.atDay(1).datesUntil(month.plusMonths(1).atDay(1)).filter(d -> !nights.containsKey(d))
                .map(LocalDate::toString).toList();
    }

    /**
     * What is held of {@code nights} as the planner reads it: the schema they were delivered as, and every condition that
     * was found to hold on each of them. Empty when there are none, or they aren't all of one schema.
     */
    static Optional<Clause> held(Collection<Delivery> nights) {
        if (nights.isEmpty() || nights.stream().map(d -> d.dataset().realises()).distinct().count() != 1) {
            return Optional.empty();
        }
        Set<String> all = null;
        for (Delivery d : nights) {
            Set<String> held = d.quality().facts().stream().map(Quality.Fact::condition).collect(Collectors.toSet());
            d.quality().failed().forEach(f -> held.remove(f.condition()));
            if (all == null) {
                all = new TreeSet<>(held);
            } else {
                all.retainAll(held);
            }
        }
        return Optional.of(Clause.of(nights.iterator().next().dataset().realises(), all));
    }
}

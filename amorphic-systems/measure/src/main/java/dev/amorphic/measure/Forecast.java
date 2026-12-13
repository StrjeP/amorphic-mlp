package dev.amorphic.measure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Where an amount is heading: a straight line, sloped as the latest measurements rise or fall ({@code perDay}, by least
 * squares) and drawn on from the last of them. Anyone can check it with a ruler, and it claims no more than that:
 * it can't know of a season or a sudden jump, and corrects itself as the measurements after one come in.
 *
 * @param from   the last measurement, where the line starts
 * @param perDay how much is added each day (negative when it falls)
 * @param over   how many measurements the slope rests on
 */
public record Forecast(Measurement from, double perDay, int over) {

    /** How far ahead a straight line is followed, in days: ten years. Past that, it says never. */
    private static final int FURTHEST = 3650;

    /**
     * The forecast from the latest {@code window} of {@code measurements} (one thing, one measure, oldest first), or
     * nothing when there are fewer than {@code least} to judge by.
     */
    public static Optional<Forecast> of(List<Measurement> measurements, int window, int least) {
        if (least < 2 || window < least) {
            throw new IllegalArgumentException("a line needs at least two measurements, and a window that holds them;"
                    + " got a window of " + window + " and at least " + least);
        }
        if (measurements.size() < least) {
            return Optional.empty();
        }
        List<Measurement> latest = measurements.subList(Math.max(0, measurements.size() - window), measurements.size());
        long start = latest.get(0).on().toEpochDay();
        double days = latest.stream().mapToLong(m -> m.on().toEpochDay() - start).average().orElseThrow();
        double amount = latest.stream().mapToLong(Measurement::amount).average().orElseThrow();
        double together = 0;
        double spread = 0;
        for (Measurement m : latest) {
            double day = m.on().toEpochDay() - start - days;
            together += day * (m.amount() - amount);
            spread += day * day;
        }
        return Optional.of(new Forecast(latest.get(latest.size() - 1), together / spread, latest.size()));
    }

    /** The same rise, drawn on from {@code now}: for when the latest measurements say nothing of the rise. */
    public Forecast startingAt(Measurement now) {
        return new Forecast(now, perDay, over);
    }

    /** The amount on {@code day}, if the line holds. */
    public long on(LocalDate day) {
        return Math.round(from.amount() + perDay * (day.toEpochDay() - from.on().toEpochDay()));
    }

    /** The first day after the last measurement on which the amount would be over {@code limit}, if it is heading there. */
    public Optional<LocalDate> passes(long limit) {
        if (perDay <= 0) {
            return Optional.empty();
        }
        double days = Math.max(1, Math.floor((limit - from.amount()) / perDay) + 1);
        return days > FURTHEST ? Optional.empty() : Optional.of(from.on().plusDays((long) days));
    }
}

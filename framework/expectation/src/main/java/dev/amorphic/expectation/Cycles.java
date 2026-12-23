package dev.amorphic.expectation;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The cycles a day belongs to: every day is {@value #DAILY}; a Sunday ends a week ({@value #WEEKLY}); the last day of
 * a month ends it ({@value #MONTH_END}), and of March, June, September and December a quarter ({@value #QUARTER_END}).
 * An outcome with cycles proves each separately: what goes right on an ordinary day says little about a quarter end.
 */
public final class Cycles {

    public static final String DAILY = "daily";
    public static final String WEEKLY = "weekly";
    public static final String MONTH_END = "month-end";
    public static final String QUARTER_END = "quarter-end";

    /** Every cycle, shortest first. */
    public static final List<String> ALL = List.of(DAILY, WEEKLY, MONTH_END, QUARTER_END);

    private Cycles() {}

    /** The cycles {@code day} belongs to, shortest first. */
    public static Set<String> of(LocalDate day) {
        Set<String> out = new LinkedHashSet<>();
        out.add(DAILY);
        if (day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            out.add(WEEKLY);
        }
        if (day.equals(day.with(TemporalAdjusters.lastDayOfMonth()))) {
            out.add(MONTH_END);
            if (day.getMonthValue() % 3 == 0) {
                out.add(QUARTER_END);
            }
        }
        return out;
    }

    /** Checks {@code name} is a cycle. */
    public static String check(String name) {
        if (!ALL.contains(name)) {
            throw new IllegalArgumentException("'" + name + "' isn't a cycle; the cycles are " + String.join(", ", ALL));
        }
        return name;
    }
}

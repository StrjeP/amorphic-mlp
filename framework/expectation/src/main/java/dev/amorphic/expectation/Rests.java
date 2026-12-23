package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What an outcome rests on: the body of its {@code rests} aspect,
 *
 * <pre>{ "needs": "PT2H", "on": [ { "outcome": "pkg:outcome/shopping-is-in", "cycles": "same" } ] }</pre>
 *
 * <p>It names only those it rests on itself, and says nothing of what they rest on, or of what rests on it.
 *
 * @param needs how long it takes once all of them are there
 */
public record Rests(Duration needs, List<On> on) {

    /** Which cycles of the other are meant, for a cycle of this one. */
    public enum Cycles {
        /** The one of the same name. */
        SAME,
        /** Every day of the month this one is for. */
        EACH_DAY
    }

    /**
     * One it rests on.
     *
     * @param outcome at any rung: usually the capability alone, whichever version serves it
     * @param goesOn  what it goes on with if this isn't there, or null where it can't be done without
     */
    public record On(Address outcome, Cycles cycles, String goesOn) {

        /** The cycles of the other that {@code cycle} of this one rests on. */
        public List<String> cyclesFor(String cycle) {
            if (cycles == Cycles.SAME) {
                return List.of(cycle);
            }
            try {
                YearMonth month = YearMonth.parse(cycle);
                return month.atDay(1).datesUntil(month.plusMonths(1).atDay(1)).map(LocalDate::toString).toList();
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("each day of '" + cycle + "' can't be worked out: it isn't a month, such as 2027-02");
            }
        }

        /** Whether it can't be done without this one. */
        public boolean needed() {
            return goesOn == null;
        }
    }

    public Rests {
        if (needs.isNegative()) {
            throw new IllegalArgumentException("nothing needs less than no time, as " + needs + " says");
        }
        on = List.copyOf(on);
    }

    /**
     * The latest that what it rests on will do, for one given up at {@code giveUp}: worked back from it by what this one
     * needs, in days of the calendar.
     */
    public Instant latest(Instant giveUp, ZoneId zone) {
        return giveUp.atZone(zone).minusDays(needs.toDays()).minus(needs.minusDays(needs.toDays())).toInstant();
    }

    /**
     * What of {@code late} this one can't absorb, given up at {@code giveUp}: the longest of them, if it lasts past the
     * latest that will do. Empty while there is time, so that nothing is passed on to those that rest on this one.
     */
    public Optional<Delay> heldUp(Instant giveUp, ZoneId zone, List<Delay> late) {
        return Delay.worst(late).filter(d -> d.until() == null || d.until().isAfter(latest(giveUp, zone)));
    }

    /** {@code delay}, as those that rest on this one hear of it: this one still needs its time once it is over. */
    public Delay passedOn(Delay delay, ZoneId zone) {
        return delay.until() == null ? delay : new Delay(delay.expectation(), delay.what(), delay.says(), delay.until()
                .atZone(zone).plusDays(needs.toDays()).plus(needs.minusDays(needs.toDays())).toInstant());
    }

    public static Rests read(JsonNode n) {
        List<On> on = new ArrayList<>();
        n.path("on").forEach(o -> on.add(new On(Address.parse(o.path("outcome").asText()),
                switch (o.path("cycles").asText("same")) {
                    case "same" -> Cycles.SAME;
                    case "each-day" -> Cycles.EACH_DAY;
                    default -> throw new IllegalArgumentException("'" + o.path("cycles").asText()
                            + "' isn't a word for cycles: use same or each-day");
                }, o.path("goes-on").asText(null))));
        return new Rests(Duration.parse(n.path("needs").asText()), on);
    }
}

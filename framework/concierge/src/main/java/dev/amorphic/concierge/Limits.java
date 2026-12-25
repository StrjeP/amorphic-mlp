package dev.amorphic.concierge;

import dev.amorphic.catalogue.Room;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The most a caller will allow for something that has to be started or made for it (spec 09, section 3). What runs already
 * takes nothing more, so there is nothing to compare.
 *
 * <p>Only what somebody has recorded can be compared: how much room a recipe needs, and how long it may take to start. Nobody
 * records a price or how quickly something answers, so there is no limit for those.
 *
 * @param memory     in bytes, or null for one that doesn't mind
 * @param processors such as 0.5, or null
 * @param start      how long it may take to start, or null
 */
public record Limits(Long memory, BigDecimal processors, Duration start) {

    /** From a caller that doesn't mind. */
    public static final Limits NONE = new Limits(null, null, null);

    private static final Pattern TIME = Pattern.compile("([1-9][0-9]{0,5})([hms])");

    public Limits {
        if (memory != null && memory <= 0 || processors != null && processors.signum() <= 0
                || start != null && start.compareTo(Duration.ofSeconds(1)) < 0) {
            throw new IllegalArgumentException("nothing can be made within a limit of nothing");
        }
    }

    /** As a person writes them: {@code 100 MB}, {@code 0.5} and {@code 2m}. Each may be null. */
    public static Limits of(String memory, String processors, String start) {
        return new Limits(memory == null ? null : Room.memory(memory), processors == null ? null : number(processors),
                start == null ? null : time(start));
    }

    private static BigDecimal number(String processors) {
        if (!processors.matches("[0-9]{1,6}(\\.[0-9]{1,6})?")) {
            throw new IllegalArgumentException("'" + processors + "' isn't a number of processors, such as 0.5");
        }
        return new BigDecimal(processors);
    }

    private static Duration time(String start) {
        if (!TIME.matcher(start).matches()) {
            throw new IllegalArgumentException("'" + start + "' isn't a length of time, such as 90s, 2m or 1h");
        }
        return Duration.parse("PT" + start.toUpperCase(java.util.Locale.ROOT));
    }

    /** The same, for something that somebody else would own: only the wait is the caller's. */
    public Limits ofWaiting() {
        return new Limits(null, null, start);
    }

    /**
     * What is past the limit, each in words to put after a name; empty if nothing is.
     *
     * @param needs  how much room it needs
     * @param starts how long it may take to start. If nobody has said, it can't be known to be within a limit, so it isn't
     */
    public List<String> over(Room needs, Optional<Duration> starts) {
        List<String> over = new ArrayList<>();
        if (memory != null && needs.memory() > memory) {
            over.add("needs " + Math.ceilDiv(needs.memory(), 1_000_000L) + " MB of memory, and you will allow " + memory / 1_000_000 + " MB");
        }
        if (processors != null && needs.processors().compareTo(processors) > 0) {
            over.add("needs " + Room.processors(needs.processors()) + ", and you will allow " + processors.stripTrailingZeros().toPlainString());
        }
        if (start != null && starts.isEmpty()) {
            over.add("may take any time to start, since nobody has said how long, and you will allow " + inWords(start));
        } else if (start != null && starts.get().compareTo(start) > 0) {
            over.add("may take up to " + inWords(starts.get()) + " to start, and you will allow " + inWords(start));
        }
        return over;
    }

    /** {@code 100 MB of memory, 0.5 of a processor, 2 minutes to start}; empty if there are none. */
    public String inWords() {
        List<String> words = new ArrayList<>();
        if (memory != null) {
            words.add(memory / 1_000_000 + " MB of memory");
        }
        if (processors != null) {
            words.add(Room.processors(processors));
        }
        if (start != null) {
            words.add(inWords(start) + " to start");
        }
        return String.join(", ", words);
    }

    /** {@code 1 hour and 30 minutes}. */
    public static String inWords(Duration d) {
        List<String> words = new ArrayList<>();
        count(d.toHours(), "hour", words);
        count(d.toMinutesPart(), "minute", words);
        count(d.toSecondsPart(), "second", words);
        return String.join(" and ", words);
    }

    private static void count(long how, String many, List<String> into) {
        if (how > 0) {
            into.add(how + " " + many + (how == 1 ? "" : "s"));
        }
    }
}

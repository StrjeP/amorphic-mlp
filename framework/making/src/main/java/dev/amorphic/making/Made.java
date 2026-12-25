package dev.amorphic.making;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One line in the record of what was started from a recipe, handed over or stopped. The settings it was given aren't kept, since some
 * may be private.
 *
 * @param happened {@link #STARTED}, {@link #HANDED_OVER} or {@link #STOPPED}
 * @param instance its address, {@code pkg:instance/<name>}
 * @param recipe   the filled recipe that it was made from
 * @param owner    who asked for it or took it over, and answers for it
 * @param by       who started it, took it over or stopped it, by name
 * @param where    the web address it is reached at
 * @param pid      its number on this computer; another program may be given the same number later
 * @param began    when the computer says that program began, which tells the two apart
 * @param why      why it was stopped; null otherwise
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Made(String schema, Instant at, String happened, String instance, String recipe, String owner, String by,
        String where, long pid, Instant began, String why) {

    static final String SCHEMA = "pkg:schema/made@1.0";
    public static final String STARTED = "started";
    public static final String HANDED_OVER = "handed-over";
    public static final String STOPPED = "stopped";

    /** Every line in the record kept in {@code dir}, oldest first. */
    static List<Made> lines(Path dir) {
        return new JsonLines<>(dir.resolve("made.jsonl"), Made.class).all();
    }

    /** The last line about each thing that nobody has stopped, oldest first, whether or not it is still there. */
    static List<Made> all(Path dir) {
        Map<String, Made> last = new LinkedHashMap<>();
        lines(dir).forEach(m -> last.put(m.instance(), m));
        return last.values().stream().filter(m -> !STOPPED.equals(m.happened())).toList();
    }

    static void add(Path dir, Made line) {
        JsonLines.append(dir.resolve("made.jsonl"), line);
    }

    Made handedTo(String team, String who, Instant when) {
        return new Made(SCHEMA, when, HANDED_OVER, instance, recipe, team, who, where, pid, began, null);
    }

    Made stopped(Instant when, String who, String because) {
        return new Made(SCHEMA, when, STOPPED, instance, recipe, owner, who, where, pid, began, because);
    }
}

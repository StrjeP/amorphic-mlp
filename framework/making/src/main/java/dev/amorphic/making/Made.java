package dev.amorphic.making;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * One line in the record of what was started from a recipe, or stopped. The settings it was given aren't kept, since some
 * may be private.
 *
 * @param happened {@link #STARTED} or {@link #STOPPED}
 * @param instance its address, {@code pkg:instance/<name>}
 * @param recipe   the filled recipe that it was made from
 * @param owner    who asked for it, and answers for it
 * @param by       who started or stopped it, by name
 * @param where    the web address it is reached at
 * @param pid      its number on this computer; another program may be given the same number later
 * @param began    when the computer says that program began, which tells the two apart
 * @param why      why it was stopped; null when it started
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Made(String schema, Instant at, String happened, String instance, String recipe, String owner, String by,
        String where, long pid, Instant began, String why) {

    static final String SCHEMA = "pkg:schema/made@1.0";
    public static final String STARTED = "started";
    public static final String STOPPED = "stopped";

    Made stopped(Instant when, String who, String because) {
        return new Made(SCHEMA, when, STOPPED, instance, recipe, owner, who, where, pid, began, because);
    }
}

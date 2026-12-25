package dev.amorphic.concierge;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Objects;

/**
 * One answer the Concierge gave, as it is kept (spec 07, section 8): who asked, for what, and where they were sent.
 * Before an old version is stopped, this shows who has been relying on it.
 *
 * @param caller  who asked, or null if they didn't say
 * @param wanted  what they asked for
 * @param speaks  how they said they would ask, or null if they didn't say
 * @param near    where they said they were, or null if they didn't
 * @param only    where they said it had to be, or null if they didn't mind
 * @param accept  how far the system could go: known or new, or single; null if they didn't say, which is running
 * @param limits  the most they would allow, in words; null if they didn't say
 * @param version the version they were sent to, or null if there was none
 * @param where   where it is; null inside the program, or if there was none
 * @param through the recipe of parts that what is there was made from; null if there was none
 * @param why     why that one, or why none
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Asked(String schema, Instant at, String caller, String wanted, String speaks, String near, String only,
        String accept, String limits, String version, String where, String through, String why) {

    static final String SCHEMA = "pkg:schema/concierge-answer@1.0";

    static Asked of(Answer answer, Instant at) {
        String wanted = answer.request().wanted().toString();
        String speaks = answer.request().speaks();
        String caller = answer.request().caller();
        String near = Objects.toString(answer.request().near(), null);
        String only = Objects.toString(answer.request().only(), null);
        String accept = answer.request().accept() == Accept.RUNNING ? null : answer.request().accept().word();
        String limits = answer.request().limits().equals(Limits.NONE) ? null : answer.request().limits().inWords();
        return switch (answer) {
            case Answer.Directions d -> new Asked(SCHEMA, at, caller, wanted, speaks, near, only, accept, limits, d.version().toString(),
                    d.where(), Objects.toString(d.through(), null), d.why());
            case Answer.NoMatch n -> new Asked(SCHEMA, at, caller, wanted, speaks, near, only, accept, limits, null, null, null, n.why());
            case Answer.CannotTell c -> new Asked(SCHEMA, at, caller, wanted, speaks, near, only, accept, limits, null, null, null, c.why());
        };
    }
}

package dev.amorphic.concierge;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * One answer the Concierge gave, as it is kept (spec 07, section 8): who asked, for what, and where they were sent.
 * Before an old version is stopped, this shows who has been relying on it.
 *
 * @param caller  who asked, or null if they didn't say
 * @param wanted  what they asked for
 * @param speaks  how they said they would ask, or null if they didn't say
 * @param version the version they were sent to, or null if there was none
 * @param where   where it is; null inside the program, or if there was none
 * @param why     why that one, or why none
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Asked(String schema, Instant at, String caller, String wanted, String speaks, String version, String where,
        String why) {

    static final String SCHEMA = "pkg:schema/concierge-answer@1.0";

    static Asked of(Answer answer, Instant at) {
        String wanted = answer.request().wanted().toString();
        String speaks = answer.request().speaks();
        String caller = answer.request().caller();
        return switch (answer) {
            case Answer.Directions d -> new Asked(SCHEMA, at, caller, wanted, speaks, d.version().toString(), d.where(),
                    d.why());
            case Answer.NoMatch n -> new Asked(SCHEMA, at, caller, wanted, speaks, null, null, n.why());
            case Answer.CannotTell c -> new Asked(SCHEMA, at, caller, wanted, speaks, null, null, c.why());
        };
    }
}

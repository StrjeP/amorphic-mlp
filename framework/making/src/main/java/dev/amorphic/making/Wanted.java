package dev.amorphic.making;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Something new that somebody asked for, as it is kept: what it would be, and what was shown to the people who decide. It is
 * written once, after the test has passed. Where it stands is in the record of decisions, and never here.
 *
 * @param by     who asked, and would own it
 * @param wanted what they asked for
 * @param why    why it is proposed, in words
 * @param instead the filled recipe that this would take the place of, or null if it is new
 * @param asked  how they will ask it
 * @param name   what the filled recipe would be called
 * @param recipe the recipe it fills
 * @param with   what fills it
 * @param access how what is made would be called, as its entry will say it
 * @param called the same, in words
 * @param owner  who has to agree besides the one who asked
 * @param needs  how much room it takes, in words
 * @param starts how long it may take to start, or that nobody has said, in words
 * @param tested what the test found
 * @param untold what the caller won't be told
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record Wanted(String schema, Instant at, String by, String wanted, String why, String instead, String asked, String name,
        String recipe, Map<String, String> with, JsonNode access, String called, String owner, String needs, String starts, String tested, List<String> untold) {

    static final String SCHEMA = "pkg:schema/wanted@1.0";

    /** The same thing, which would be {@code team}'s. */
    Wanted wantedBy(String team) {
        return new Wanted(schema, at, team, wanted, why, instead, asked, name, recipe, with, access, called, owner, needs, starts,
                tested, untold);
    }

    /** Whether it would still be made of the same things, and still cost the same and concern the same people. */
    boolean sameTerms(Terms now) {
        return owner.equals(now.owner()) && needs.equals(now.needs()) && starts.equals(now.starts());
    }

    /** What the catalogue says now that the people who decide are shown. */
    record Terms(String owner, String needs, String starts) {}
}

package dev.amorphic.governor;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

/**
 * Where an approved catalogue change goes (spec 05, sections 41 and 42): appended to the catalogue it names, the
 * workshop or the published one, as the governor. In-process it appends directly; as a separate service it POSTs to
 * the app ({@link HttpCatalogueSink}).
 */
@FunctionalInterface
public interface CatalogueSink {

    Result append(String catalogue, String entry, Map<String, JsonNode> aspects, String note);

    sealed interface Result permits Accepted, Refused {}

    /** Appended: the catalogue is now at {@code changeNumber}. */
    record Accepted(String changeNumber) implements Result {}

    record Refused(String reason) implements Result {}
}

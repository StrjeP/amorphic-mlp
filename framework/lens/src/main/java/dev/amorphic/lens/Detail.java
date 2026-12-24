package dev.amorphic.lens;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

/** One detail as it is seen: what it is and when it was recorded, or why it can't be shown. Never a guess. */
public sealed interface Detail {

    /** Nothing is written down. That is not the same as knowing that there is none. */
    NotShown NOT_RECORDED = new NotShown("not recorded");

    /** @param recordedAt when what it comes from was recorded */
    record Shown(JsonNode value, Instant recordedAt) implements Detail {}

    record NotShown(String why) implements Detail {}
}

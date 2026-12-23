package dev.amorphic.composer;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Quality;
import java.util.stream.Stream;

/**
 * A step that can run inside one pass over its data with others: the steps of a bundle ({@link Recipe#bundles()})
 * hand each row on as it comes, so the data is read once and nothing is staged between them. The router gives one
 * for a leg that runs in the caller's own process ({@link Router.Routing#fusible}); a step it can't give one for runs
 * on its own, as usual.
 *
 * <p>Rows are whatever the steps of a pass agree on: the composer only hands them on, from the first part's
 * {@link Part#read} through each part to the last part's {@link Part#end}, where the pass runs.
 */
public interface Fusible {

    /** This step inside a pass, sent {@code request}: its primary aspect, less the rows the part before hands on. */
    Part open(JsonNode request);

    interface Part {

        /** As the first part of a pass: the rows its request names, read once, lazily. */
        Stream<?> read();

        /** Row by row: the rows after this part, given the rows before it, lazily (nothing runs until the end). */
        Stream<?> through(Stream<?> rows);

        /** As the last part of a pass: does its work on the rows before it and ends the pass (writes or gathers). */
        void end(Stream<?> rows);

        /** What it would have replied on its own, once the pass is over: its primary aspect. */
        Aspect reply();

        /** What it measured on the data, once the pass is over (asked after {@link #reply}), or as far as it got. */
        default Quality quality() {
            return Quality.NONE;
        }
    }
}

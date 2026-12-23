package dev.amorphic.builds;

import dev.amorphic.addressing.Address;
import java.util.List;

/**
 * A change to source code, written once and applied many times: it takes code that uses one version of a library to
 * code that uses another. Whoever or whatever wrote it is named, with what that cost.
 *
 * @param address the rewrite, such as {@code pkg:rewrite/phrasebook-upgrade@1.0}
 * @param from    the library version it reads code for
 * @param to      the library version it writes code for
 * @param text    the rewrite itself, in the form the tool applying it reads
 * @param made    who wrote it and what it cost
 * @param examples what the writer said it does: code before and the same code after
 */
public record Rewrite(Address address, Address from, Address to, String text, Made made, List<Example> examples) {

    /** @param by the model or person; the counts are zero for a person */
    public record Made(String by, int tokensIn, int tokensOut) {

        public int tokens() {
            return tokensIn + tokensOut;
        }
    }

    /** Code before and after; {@code after} is null when the rewrite must leave it alone. */
    public record Example(String before, String after) {
    }

    public Rewrite {
        examples = List.copyOf(examples);
    }
}

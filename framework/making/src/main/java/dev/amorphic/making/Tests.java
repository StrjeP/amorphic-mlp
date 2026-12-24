package dev.amorphic.making;

import dev.amorphic.catalogue.FilledRecipe;
import java.util.Set;
import java.util.TreeSet;

/**
 * Says whether what a recipe makes is right (spec 09, section 6). It is kept apart from {@link Making}, because whoever
 * proposes a recipe can't be the one who passes it.
 */
@FunctionalInterface
public interface Tests {

    Tested run(FilledRecipe recipe);

    /**
     * @param words  what was tried and what came of it, for the people who decide
     * @param untold what the module says besides its answer, that the caller won't be told
     */
    record Tested(boolean passed, String words, Set<String> untold) {

        public Tested {
            untold = java.util.Collections.unmodifiableSet(new TreeSet<>(untold));
        }

        static Tested failed(String why) {
            return new Tested(false, why, Set.of());
        }
    }
}

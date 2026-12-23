package dev.amorphic.planner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import java.util.Objects;

/**
 * How a version can run inside one pass over its data with others (a version's {@code fusion} aspect, which a
 * catalogue adds with its own schema, as it adds {@code cost}). {@code over} is the field of its request that holds
 * the rows, and of its reply that gives them back. {@code as} says how it works: {@code row-by-row} (each row in
 * turn, so the next step can take each row as it comes) or {@code aggregate} (it gathers the rows, so it can only
 * end a pass). {@code cost} is what one step of it costs inside a pass, where nothing is staged between steps.
 *
 * <p>The planner fuses such versions where a plan places them one after another on the same rows, in-process
 * ({@link Bundle}).
 */
public record Fusion(String over, As as, Cost cost) {

    public enum As {
        ROW_BY_ROW, AGGREGATE;

        @JsonCreator
        public static As of(String text) {
            return switch (text.strip().toLowerCase(Locale.ROOT)) {
                case "row-by-row" -> ROW_BY_ROW;
                case "aggregate" -> AGGREGATE;
                default -> throw new IllegalArgumentException("a fusion is row-by-row or aggregate, not '" + text + "'");
            };
        }

        @JsonValue
        public String text() {
            return this == ROW_BY_ROW ? "row-by-row" : "aggregate";
        }
    }

    public Fusion {
        if (over == null || over.isBlank()) {
            throw new IllegalArgumentException("a fusion names the field that holds the rows ('over')");
        }
        Objects.requireNonNull(as, "a fusion says how it works ('as'): row-by-row or aggregate");
        cost = cost == null ? Cost.NONE : cost;
    }
}

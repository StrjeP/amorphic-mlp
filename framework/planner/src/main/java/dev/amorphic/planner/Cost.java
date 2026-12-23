package dev.amorphic.planner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a step costs, as named measures: {@code { minutes: 5, pans: 1 }}. The framework gives the names no meaning; a
 * problem says which matter and in what order ({@link #weighed}): the first decides, the next breaks a tie, and so
 * on, with no weights to tune. A measure a cost doesn't name is zero.
 */
public record Cost(Map<String, Long> measures) {

    public static final Cost NONE = new Cost(Map.of());

    /** Reads from, and writes as, a plain map of measure to amount. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public Cost {
        TreeMap<String, Long> m = new TreeMap<>();
        (measures == null ? Map.<String, Long>of() : measures).forEach((name, n) -> {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a cost's measure needs a name");
            }
            if (n == null || n < 0) {
                throw new IllegalArgumentException("a cost can't be negative: " + name + " is " + n);
            }
            if (n > 0) {
                m.put(name, n);
            }
        });
        measures = Collections.unmodifiableMap(m);
    }

    public static Cost of(Map<String, Long> measures) {
        return new Cost(measures);
    }

    @JsonValue
    public Map<String, Long> json() {
        return measures;
    }

    public long get(String measure) {
        return measures.getOrDefault(measure, 0L);
    }

    public Cost plus(Cost other) {
        TreeMap<String, Long> m = new TreeMap<>(measures);
        other.measures.forEach((name, n) -> m.merge(name, n, Long::sum));
        return new Cost(m);
    }

    /** Measure by measure, the larger of the two: what steps sharing one pass cost together, for now. */
    public Cost max(Cost other) {
        TreeMap<String, Long> m = new TreeMap<>(measures);
        other.measures.forEach((name, n) -> m.merge(name, n, Math::max));
        return new Cost(m);
    }

    public boolean isNone() {
        return measures.isEmpty();
    }

    /** Orders costs by {@code order}: the first measure decides, the next breaks a tie, and so on. */
    public static Comparator<Cost> weighed(List<String> order) {
        Comparator<Cost> c = (a, b) -> 0;
        for (String measure : order) {
            c = c.thenComparingLong(x -> x.get(measure));
        }
        return c;
    }

    @Override
    public String toString() {
        return measures.toString();
    }
}

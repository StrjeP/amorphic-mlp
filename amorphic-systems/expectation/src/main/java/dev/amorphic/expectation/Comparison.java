package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.addressing.Address;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * How two answers of one schema are compared: the body of a schema's {@code comparison} aspect. Some fields must be
 * equal. One may be judged instead, where two good answers are seldom the same text:
 *
 * <pre>{ "exact": ["to"], "judged": { "field": "words", "by": "pkg:demo/ear@1.0", "agree": 0.9, "catch": 0.8 } }</pre>
 *
 * <p>The judge is asked about one answer at a time, whether it is fit to give, and never which of two is better: so it
 * can't favour the first it reads, or the longer.
 *
 * @param judged null when every field that matters is exact
 */
public record Comparison(List<String> exact, Judged judged) {

    /**
     * @param by  the judge, a catalogued version like any other
     * @param bar what its {@link Agreement} with a person must show before its verdicts count
     */
    public record Judged(String field, Address by, Agreement.Bar bar) {

        public Judged {
            if (field == null || field.isBlank() || !by.isPinned()) {
                throw new IllegalArgumentException("a judged field names the field, and the judge at one version; got "
                        + field + " and " + by);
            }
        }
    }

    /** How the new answer stands to the old one. */
    public enum Result {
        /** The same in every field. */
        SAME,
        /** An exact field differs, so there is nothing to judge. */
        DIFFERENT,
        /** The judged field differs, and both answers are fit. */
        BOTH_FIT,
        /** The old answer was fit and the new one isn't. */
        LOST,
        /** The new answer is fit and the old one wasn't. */
        GAINED,
        NEITHER_FIT,
        /** The judge has not answered about one of them, or about either. */
        NOT_JUDGED
    }

    public Comparison {
        exact = exact == null ? List.of() : List.copyOf(exact);
        if (exact.isEmpty() && judged == null) {
            throw new IllegalArgumentException("a comparison compares at least one field");
        }
        if (judged != null && exact.contains(judged.field())) {
            throw new IllegalArgumentException("'" + judged.field() + "' is either exact or judged, not both");
        }
    }

    /** The exact fields on which the two differ. */
    public List<String> differing(JsonNode was, JsonNode now) {
        return exact.stream().filter(f -> !Objects.equals(value(was, f), value(now, f))).toList();
    }

    /** @param fit the judge's word on one answer, or empty if it has not given it. It is asked only when it must be */
    public Result compare(JsonNode was, JsonNode now, Function<JsonNode, Optional<Boolean>> fit) {
        if (!differing(was, now).isEmpty()) {
            return Result.DIFFERENT;
        }
        if (judged == null || Objects.equals(value(was, judged.field()), value(now, judged.field()))) {
            return Result.SAME;
        }
        Optional<Boolean> before = fit.apply(was);
        Optional<Boolean> after = fit.apply(now);
        if (before.isEmpty() || after.isEmpty()) {
            return Result.NOT_JUDGED;
        }
        return before.get() ? (after.get() ? Result.BOTH_FIT : Result.LOST) : (after.get() ? Result.GAINED : Result.NEITHER_FIT);
    }

    /** A field left out and a field that is null are the same. */
    private static JsonNode value(JsonNode answer, String field) {
        JsonNode v = answer.path(field);
        return v.isMissingNode() || v.isNull() ? null : v;
    }

    /** Reads a {@code comparison} aspect's body. */
    public static Comparison read(JsonNode n) {
        List<String> exact = new ArrayList<>();
        n.path("exact").forEach(f -> exact.add(f.asText()));
        JsonNode j = n.path("judged");
        return new Comparison(exact, j.isMissingNode() ? null
                : new Judged(j.path("field").asText(null), Address.parse(j.path("by").asText()), Agreement.Bar.read(j)));
    }
}

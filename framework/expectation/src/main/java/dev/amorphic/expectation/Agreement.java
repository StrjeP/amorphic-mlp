package dev.amorphic.expectation;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * Whether a judge can be trusted: its word on answers a person has marked too. Each case is one answer, and both said
 * whether it is fit to give. This is the judge's own evidence, and it belongs to the instance that judged.
 */
public record Agreement(List<Case> cases) {

    /**
     * One answer, marked by both.
     *
     * @param person whether the person would give it
     * @param judge  whether the judge would
     */
    public record Case(String id, boolean person, boolean judge) {}

    /**
     * What a judge must do before its verdicts count.
     *
     * <pre>{ "agree": 0.9, "catch": 0.8 }</pre>
     *
     * @param agree  the share of all the answers on which it says what the person said
     * @param caught the share of the answers the person would not give that it would not give either. Agreement alone
     *               isn't enough: where nearly every answer is fit, a judge that passes everything agrees nearly always
     */
    public record Bar(double agree, double caught) {

        public Bar {
            if (!(agree > 0 && agree <= 1) || !(caught > 0 && caught <= 1)) {
                throw new IllegalArgumentException("a judge's bar is two shares, above 0 and up to 1; got " + agree + " and " + caught);
            }
        }

        static Bar read(JsonNode n) {
            return new Bar(n.path("agree").asDouble(), n.path("catch").asDouble());
        }

        /** The fewest of {@code n} cases that make the share. */
        static int least(double share, int n) {
            return (int) Math.ceil(share * n - 1e-9);
        }
    }

    public Agreement {
        cases = List.copyOf(cases);
    }

    public int agreed() {
        return (int) cases.stream().filter(c -> c.person() == c.judge()).count();
    }

    /** How many the person would not give. */
    public int unfit() {
        return (int) cases.stream().filter(c -> !c.person()).count();
    }

    /** How many of those the judge would not give either. */
    public int caught() {
        return (int) cases.stream().filter(c -> !c.person() && !c.judge()).count();
    }

    /** The cases they differ on. */
    public List<Case> differ() {
        return cases.stream().filter(c -> c.person() != c.judge()).toList();
    }

    /** Whether the judge meets {@code bar}. With nothing unfit among the cases, nothing shows that it catches any. */
    public boolean meets(Bar bar) {
        return unfit() > 0 && agreed() >= Bar.least(bar.agree(), cases.size()) && caught() >= Bar.least(bar.caught(), unfit());
    }
}

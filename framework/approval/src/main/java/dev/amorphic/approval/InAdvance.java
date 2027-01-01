package dev.amorphic.approval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import dev.amorphic.addressing.Address;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Approvals given in advance: one kind of change to one subject, from then on. Whoever would approve each change gives
 * it, so it changes who is asked and nothing else. It approves what the subject's specification said when it was given,
 * so it no longer holds once that changes, or once somebody else would have to approve. Where what was approved has an
 * end, the governor takes it back itself when that is reached.
 *
 * <p>Each is a decision in the demo's log, {@link Decision#IN_ADVANCE}, and where they stand is read back from the log.
 */
public final class InAdvance {

    private static final String NEEDS = "needs";
    private static final String HELD = "held";

    private final Decisions log;
    private final Clock clock;
    private final Supplier<String> day;

    /**
     * @param log   the demo's decision log
     * @param clock the real moment of each decision
     * @param day   the demo's own day, or a supplier of null where it has none
     */
    public InAdvance(Decisions log, Clock clock, Supplier<String> day) {
        this.log = log;
        this.clock = clock;
        this.day = day == null ? () -> null : day;
    }

    /** The same, recording each decision as made on {@code day}. */
    public InAdvance on(String day) {
        return new InAdvance(log, clock, () -> day);
    }

    /**
     * One approval in advance, as it stands.
     *
     * @param needs what the subject's specification said when it was given
     * @param on    the demo's day it was given, or taken back
     * @param held  false once it has been taken back
     */
    public record Given(String kind, Address subject, String by, String as, String needs, Instant at, String on,
            boolean held) {

        /** Whether it still holds, with the specification as it is {@code now} and those who would approve it now. */
        public boolean holds(String now, Collection<String> approvers) {
            return held && needs.equals(now) && approvers.contains(as);
        }
    }

    /** Gives an approval in advance of {@code kind} changes to {@code subject}, by {@code by} for {@code as}. */
    public synchronized Decision give(String kind, Address subject, String by, String as, String needs, String why) {
        return record(kind, subject, by, as, needs, why, true);
    }

    /**
     * Takes back the approval in advance of {@code kind} changes to {@code subject}, so each is asked for again. Anyone
     * may, since it only means more is asked.
     *
     * @throws IllegalArgumentException if there is none
     */
    public synchronized Decision takeBack(String kind, Address subject, String by, String why) {
        Given g = given(kind, subject).orElseThrow(() -> new IllegalArgumentException("nothing is approved in advance as "
                + kind + " of " + subject));
        return record(kind, subject, by, g.as(), g.needs(), why, false);
    }

    /** The approval in advance of {@code kind} changes to {@code subject}, if one is given, whether or not it holds. */
    public synchronized Optional<Given> given(String kind, Address subject) {
        return held(log.all()).stream().filter(g -> g.kind().equals(kind) && g.subject().equals(subject)).findFirst();
    }

    /** Every approval in advance given and not taken back, in the order they were first given. */
    public synchronized List<Given> held() {
        return held(log.all());
    }

    /** The approvals in advance that {@code decisions} leave given, in the order they were first given. */
    public static List<Given> held(List<Decision> decisions) {
        Map<String, Given> held = new LinkedHashMap<>();
        for (Decision d : decisions) {
            if (!Decision.IN_ADVANCE.equals(d.how())) {
                continue;
            }
            Given g = given(d);
            String key = d.kind() + " " + d.subject();
            if (g.held()) {
                held.put(key, g);
            } else {
                held.remove(key);
            }
        }
        return List.copyOf(held.values());
    }

    /** An approval in advance, or its taking back, as a decision. */
    public static Decision decision(Given g, String why) {
        return new Decision(Decision.SCHEMA, g.at(), g.on(), g.by(), g.as(), Decision.IN_ADVANCE, null, g.kind(),
                g.subject(), why, List.of(), List.of(), JsonNodeFactory.instance.objectNode().put(NEEDS, g.needs())
                        .put(HELD, g.held()), null);
    }

    /** What an {@link Decision#IN_ADVANCE} decision gave, or took back. */
    public static Given given(Decision d) {
        JsonNode details = d.details();
        return new Given(d.kind(), d.subject(), d.by(), d.as(), details.path(NEEDS).asText(), d.at(), d.on(),
                details.path(HELD).asBoolean());
    }

    private Decision record(String kind, Address subject, String by, String as, String needs, String why, boolean held) {
        Decision d = decision(new Given(kind, subject, by, as, needs, clock.instant(), day.get(), held), why);
        log.add(d);
        return d;
    }
}

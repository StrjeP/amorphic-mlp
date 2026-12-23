package dev.amorphic.approval;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Approving what a governor proposes, and where each proposal stands.
 *
 * <p>The demo works out what it proposes now and passes it in, so approving re-checks the world: a proposal no longer
 * proposed can't be approved. Where each proposal stands is read back from the decision log every time, never held
 * apart from it.
 *
 * <p>A <em>round</em> is the decisions about one proposal since a proposal that {@link Proposal#closes() closes} was
 * last made on its subject. Within a round, an approval counts until it is withdrawn, or until the governor stops a
 * wait, when it becomes <em>earlier</em> and must be given again.
 */
public final class Approvals {

    /** Who the governor itself is, in the record. */
    public static final String GOVERNOR = "governor";

    private final Decisions log;
    private final Clock clock;
    private final Supplier<String> day;

    /**
     * @param log   the demo's decision log
     * @param clock the real moment of each decision
     * @param day   the demo's own day, or a supplier of null where it has none
     */
    public Approvals(Decisions log, Clock clock, Supplier<String> day) {
        this.log = log;
        this.clock = clock;
        this.day = day == null ? () -> null : day;
    }

    /** The same approvals, recording each decision as made on {@code day}: a night run after the latest, say. */
    public Approvals on(String day) {
        return new Approvals(log, clock, () -> day);
    }

    /** What an approval, a withdrawal or a refusal came to. */
    public sealed interface Answer {
        /** Nothing was recorded, and why. */
        record Refused(String why) implements Answer {}

        /** Recorded, and still waiting for those {@code left}. */
        record Waiting(Proposal proposal, List<String> left, Decision recorded) implements Answer {}

        /** Recorded, and every approval needed is in: the demo may carry it out. */
        record Complete(Proposal proposal, Decision recorded) implements Answer {}

        /** Recorded as turned down. */
        record Declined(Proposal proposal, Decision recorded) implements Answer {}
    }

    /**
     * Where a proposal stands in its round.
     *
     * @param given    the approvals that count, oldest first
     * @param left     who must still approve; empty once every approval needed is in
     * @param earlier  approvals given before the governor stopped a wait, to be given again
     * @param declined whether it has been turned down in this round
     */
    public record Standing(List<Given> given, List<String> left, List<Given> earlier, boolean declined) {

        /** Whether every approval needed is in. */
        public boolean complete() {
            return left.isEmpty() && !declined;
        }
    }

    /** An approval: who gave it, for whom, and when. */
    public record Given(String by, String as, Instant at, String on) {}

    /** What carrying a proposal out did: the changes in words, and the demo's own record of it, or null. */
    public record Done(List<String> changes, JsonNode details) {}

    /**
     * Records {@code by}'s approval, as {@code as}, of the proposal called {@code id} among those proposed {@code now}.
     *
     * @param as  whom {@code by} answers for; null to answer for themselves
     * @param why what is recorded as the reason; null to repeat the proposal's
     */
    public synchronized Answer approve(String id, List<Proposal> now, String by, String as, String why) {
        Optional<Proposal> found = find(id, now);
        if (found.isEmpty()) {
            return new Answer.Refused("nothing is proposed as " + id + " now");
        }
        Proposal p = found.get();
        String approver = as != null ? as : by;
        Standing standing = standing(p);
        Optional<Answer.Refused> refused = mayNot(p, approver);
        if (refused.isPresent()) {
            return refused.get();
        }
        if (standing.given().stream().anyMatch(g -> approver.equals(g.as() != null ? g.as() : g.by()))) {
            return new Answer.Refused(approver + " has already approved " + id);
        }
        Decision d = record(p, by, as, Decision.APPROVED, why != null ? why : p.why(), null, List.of(), null);
        Standing after = standing(p);
        return after.complete() ? new Answer.Complete(p, d) : new Answer.Waiting(p, after.left(), d);
    }

    /**
     * Approves {@code id} and carries it out at once, for a proposal that one approval settles. It is recorded as one
     * decision, {@link Decision#MADE}, and only once {@code doing} has returned: if that throws, nothing is recorded, so
     * the proposal can be approved again.
     *
     * @param as    whom {@code by} answers for; null to answer for themselves
     * @param doing carries the proposal out, and says what it changed, in words
     */
    public synchronized Answer carryOut(String id, List<Proposal> now, String by, String as,
            Function<Proposal, List<String>> doing) {
        return carryingOut(id, now, by, as, p -> new Done(doing.apply(p), null));
    }

    /** As {@link #carryOut}, keeping the demo's own record of what was done in the decision's details. */
    public synchronized Answer carryingOut(String id, List<Proposal> now, String by, String as, Function<Proposal, Done> doing) {
        Optional<Proposal> found = find(id, now);
        if (found.isEmpty()) {
            return new Answer.Refused("nothing is proposed as " + id + " now");
        }
        Proposal p = found.get();
        Optional<Answer.Refused> refused = mayNot(p, as != null ? as : by);
        if (refused.isPresent()) {
            return refused.get();
        }
        if (p.approvers() instanceof Approvers.Every every && every.owners().size() > 1) {
            return new Answer.Refused(id + " needs the approval of " + and(every.names())
                    + ", so one approval can't carry it out");
        }
        Done done = doing.apply(p);
        return new Answer.Complete(p, record(p, by, as, Decision.MADE, p.why(), null, done.changes(), done.details()));
    }

    /**
     * Takes back {@code approver}'s approval of {@code id}, for {@code why}; refused if they haven't approved it.
     *
     * @param evidence what the withdrawal rests on; null to repeat the proposal's
     */
    public synchronized Answer withdraw(String id, List<Proposal> now, String by, String as, String why,
            List<String> evidence) {
        Optional<Proposal> found = find(id, now);
        String approver = as != null ? as : by;
        if (found.isEmpty() || standing(found.get()).given().stream()
                .noneMatch(g -> approver.equals(g.as() != null ? g.as() : g.by()))) {
            return new Answer.Refused(approver + " hasn't approved " + id + ", so has nothing to withdraw");
        }
        Decision d = record(found.get(), by, as, Decision.WITHDRAWN, why, evidence, List.of(), null);
        return new Answer.Waiting(found.get(), standing(found.get()).left(), d);
    }

    /** Turns down {@code id}, for {@code why}. */
    public synchronized Answer decline(String id, List<Proposal> now, String by, String as, String why) {
        return decline(id, now, by, as, why, null);
    }

    /** Turns down {@code id}, for {@code why}, keeping the demo's own record in the decision's details. */
    public synchronized Answer decline(String id, List<Proposal> now, String by, String as, String why, JsonNode details) {
        Optional<Proposal> found = find(id, now);
        if (found.isEmpty()) {
            return new Answer.Refused("nothing is proposed as " + id + " now");
        }
        return new Answer.Declined(found.get(), record(found.get(), by, as, Decision.DECLINED, why, null, List.of(), details));
    }

    /**
     * Records that {@code p} was carried out by {@code by}, doing {@code changes}.
     *
     * @param evidence what it rested on; null to repeat the proposal's
     */
    public synchronized Decision made(Proposal p, String by, String why, List<String> evidence, List<String> changes,
            JsonNode details) {
        return record(p, by, null, Decision.MADE, why != null ? why : p.why(), evidence, changes, details);
    }

    /**
     * Records that the governor stopped {@code p} itself: the approvals so far become earlier.
     *
     * @param evidence what it stopped on; null to repeat the proposal's
     */
    public synchronized Decision stopped(Proposal p, String why, List<String> evidence) {
        return stopped(p, why, evidence, null);
    }

    /** As {@link #stopped(Proposal, String, List)}, keeping the demo's own record in the decision's details. */
    public synchronized Decision stopped(Proposal p, String why, List<String> evidence, JsonNode details) {
        return record(p, GOVERNOR, null, Decision.STOPPED, why, evidence, List.of(), details);
    }

    /**
     * Records a change nobody proposed, made by {@code by}: falling back, say. If it {@code closes}, every round on its
     * subject starts afresh.
     */
    public synchronized Decision byHand(String by, String kind, dev.amorphic.addressing.Address subject, String why,
            List<String> evidence, List<String> changes, JsonNode details, boolean closes) {
        Decision d = new Decision(Decision.SCHEMA, clock.instant(), day.get(), by, null, Decision.BY_HAND, null, kind,
                subject, why, evidence, changes, details, closes);
        log.add(d);
        return d;
    }

    /** Where {@code p} stands in its round, read from the log. */
    public synchronized Standing standing(Proposal p) {
        Map<String, Given> current = new LinkedHashMap<>();
        Map<String, Given> earlier = new LinkedHashMap<>();
        boolean declined = false;
        for (Decision d : round(p)) {
            switch (d.how()) {
                case Decision.APPROVED -> {
                    current.put(d.approver(), new Given(d.by(), d.as(), d.at(), d.on()));
                    earlier.remove(d.approver());
                }
                case Decision.WITHDRAWN -> current.remove(d.approver());
                case Decision.STOPPED -> {
                    earlier.putAll(current);
                    current.clear();
                }
                case Decision.DECLINED -> declined = true;
                default -> { }
            }
        }
        List<String> left = switch (p.approvers()) {
            case Approvers.Anyone anyone -> current.isEmpty() ? List.of("anyone") : List.of();
            case Approvers.Named named -> current.containsKey(named.name()) ? List.of() : List.of(named.name());
            case Approvers.Every every -> every.names().stream().filter(n -> !current.containsKey(n)).toList();
        };
        return new Standing(List.copyOf(current.values()), left, List.copyOf(earlier.values()), declined);
    }

    /** The decisions about {@code p} since a proposal that closes was last made on its subject, oldest first. */
    public synchronized List<Decision> round(Proposal p) {
        List<Decision> all = log.all();
        int from = 0;
        for (int i = 0; i < all.size(); i++) {
            Decision d = all.get(i);
            if (Boolean.TRUE.equals(d.closes()) && p.subject() != null && p.subject().equals(d.subject())) {
                from = i + 1;
            }
        }
        return all.subList(from, all.size()).stream().filter(d -> p.id().equals(d.proposal())).toList();
    }

    private Decision record(Proposal p, String by, String as, String how, String why, List<String> evidence,
            List<String> changes, JsonNode details) {
        Decision d = new Decision(Decision.SCHEMA, clock.instant(), day.get(), by, as, how, p.id(), p.kind(),
                p.subject(), why, evidence != null ? evidence : p.evidence(), changes, details,
                how.equals(Decision.MADE) && p.closes());
        log.add(d);
        return d;
    }

    /** Why {@code approver} may not approve {@code p}, if they may not. */
    private static Optional<Answer.Refused> mayNot(Proposal p, String approver) {
        return switch (p.approvers()) {
            case Approvers.Anyone anyone -> Optional.empty();
            case Approvers.Named named -> named.name().equals(approver) ? Optional.empty()
                    : Optional.of(new Answer.Refused(p.id() + " is for " + named.name() + " to approve"
                            + (approver == null ? "" : ", not " + approver)));
            case Approvers.Every every -> every.names().contains(approver) ? Optional.empty()
                    : Optional.of(new Answer.Refused(p.id() + " is approved by the owners it concerns, "
                            + and(every.names()) + "; " + approver + " isn't one of them"));
        };
    }

    private static Optional<Proposal> find(String id, List<Proposal> now) {
        return now.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    private static String and(List<String> names) {
        if (names.size() <= 1) {
            return String.join("", names);
        }
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }
}

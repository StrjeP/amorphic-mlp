package dev.amorphic.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.approval.Approvals;
import dev.amorphic.approval.Approvers;
import dev.amorphic.approval.Decisions;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.expectation.Expectation;
import dev.amorphic.records.JsonLines;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The ways out when the customers' report's program runs short of memory, the cheapest first: a leaner program that
 * makes the same report, then the same program with more memory. Memory can't be added to a running program, so each is
 * a replacement. It first runs beside the one in use, night by night, and takes over once its reports have matched and
 * a person has approved it.
 *
 * <p>Each is another version of the outcome in the catalogue: private until it is tried, at stage shadow while it is,
 * so the composer runs it beside the one serving, and everyone's once it takes over.
 */
final class Programs {

    private static final int MEGABYTE = 1_000_000;

    /** What can take over, in the order the governor offers them. */
    enum Option {
        LEANER, BIGGER;

        Address recipe() {
            return this == LEANER ? Memory.BY_ROW : Memory.LARGE;
        }

        String word() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    enum Action { TRY, SWITCH, DECLINE, STOP }

    private final FileCatalogue catalogue;
    private final Memory memory;
    private final JsonLines<Compared> compared;
    private final Decisions log;
    private final Approvals approvals;
    /** Those kept before the one log, in their own file. */
    private final List<Decision> before;

    Programs(FileCatalogue catalogue, Memory memory, Path records) {
        this.catalogue = catalogue;
        this.memory = memory;
        this.compared = new JsonLines<>(records.resolve("program-trials.jsonl"), Compared.class);
        this.log = DecisionLog.open(records);
        this.approvals = new Approvals(log, Clock.systemUTC(), null);
        this.before = DecisionLog.before(records, DecisionLog.PROGRAMS_BEFORE, Decision.class);
    }

    /**
     * One night of a trial.
     *
     * @param same    whether the two reports are the same, or null if the one on trial made none
     * @param failure why it made none, or null
     * @param held    the most memory the one on trial held, or null
     * @param current the most the one in use held
     */
    record Compared(LocalDate night, Option option, Boolean same, String failure, Long held, Long current) {}

    /**
     * How a trial has gone so far: nights on which both made the report and it was the same, out of those it needs.
     *
     * @param held    the most memory the one on trial has held, or null before its first night
     * @param current the most the one in use has held on the same nights, or null
     */
    record Trial(Option option, LocalDate since, int matched, int needs, Long held, Long current) {}

    /**
     * What the governor proposes.
     *
     * @param id      {@code try-leaner-program} or {@code switch-to-leaner-program}, or the same of the bigger one
     * @param limit   what the program may use
     * @param needed  for the bigger one, the memory that leaves free what the rules keep free, or null
     * @param before  what the memory in use costs each month
     * @param monthly what the proposed one's costs
     * @param trial   how its trial went, or null before there is one
     */
    record Proposal(String id, Action action, Option option, long limit, Long needed, BigDecimal before,
            BigDecimal monthly, String currency, Trial trial) {}

    /** What was decided, by whom, after which night, and how the trial stood. {@code why} may be null. */
    record Decision(LocalDate after, Action action, Option option, String by, String why, long limit, Trial trial) {}

    /**
     * How it all stands.
     *
     * @param serving  the option in use, or null for the program the report started with
     * @param trial    the trial under way, or null
     * @param declined the proposals a person said no to, which can still be approved while memory is short
     * @param stopped  the last trial the governor stopped, if nothing has been decided since, or null
     */
    record View(Option serving, Trial trial, List<Proposal> proposals, List<Proposal> declined, Decision stopped) {}

    /** Notes how the customers' report went on {@code night}, and stops a trial that has gone wrong. */
    synchronized void after(LocalDate night, Nights.Customers run) {
        memory.after(night, run);
        Option option = onTrial().orElse(null);
        if (option == null || run.trial() == null) {
            return;
        }
        Nights.Beside beside = run.trial();
        memory.measured(option.recipe(), night, beside.held());
        compared.add(new Compared(night, option, beside.same(), beside.failure(), beside.held(), run.held()));
        long limit = memory.limit(option.recipe());
        String wrong = beside.failure() != null ? "it made no report: " + beside.failure()
                : !beside.same() ? "its report wasn't the same"
                : beside.held() > limit - memory.keep(limit)
                        ? "it left less than it must free: it held " + mb(beside.held()) + " of " + mb(limit) : null;
        if (wrong != null) {
            Trial trial = trial(option);
            stage(option.recipe(), "private", "Its trial was stopped after the night of " + night + ": " + wrong + ".");
            Decision d = new Decision(night, Action.STOP, option, Proposals.GOVERNOR, wrong, limit, trial);
            approvals.on(night.toString()).stopped(shared("try-" + option.word() + "-program", Action.STOP, option, wrong),
                    wrong, List.of(), DecisionLog.details(d));
        }
    }

    synchronized View view() {
        Option trial = onTrial().orElse(null);
        List<Proposal> all = possible();
        List<Decision> decided = decisions();
        Decision last = decided.isEmpty() ? null : decided.get(decided.size() - 1);
        return new View(serving(), trial == null ? null : trial(trial), all.stream().filter(p -> !last(p.option(), Action.DECLINE))
                .limit(1).toList(), all.stream().filter(p -> last(p.option(), Action.DECLINE)).toList(),
                last != null && last.action() == Action.STOP ? last : null);
    }

    /** Every decision about the program, oldest first: those kept before the one log, then those in it. */
    List<Decision> decisions() {
        return Stream.concat(before.stream(), log.all().stream().filter(d -> PROGRAM.contains(d.kind()) && !dev.amorphic.approval.Decision.IN_ADVANCE.equals(d.how()))
                .map(d -> DecisionLog.own(d, Decision.class))).toList();
    }

    /** The kinds of decision about the program, in the one log. */
    private static final java.util.Set<String> PROGRAM = java.util.Set.of("try", "switch", "decline", "stop");

    /** A proposal as the shared governor knows it: anyone may approve it. */
    private static dev.amorphic.approval.Proposal shared(String id, Action action, Option option, String why) {
        return new dev.amorphic.approval.Proposal(id, action.name().toLowerCase(java.util.Locale.ROOT), option.recipe(), why,
                List.of(), Approvers.anyone(), null, null, false);
    }

    private static dev.amorphic.approval.Proposal shared(Proposal p) {
        return shared(p.id(), p.action(), p.option(), p.action() == Action.TRY
                ? "Memory is running short, and the " + p.option().word() + " program may make the same report."
                : "Its trial has gone as it must, or the program in use no longer makes the report.");
    }

    /** Approves a proposal: starts a trial, or lets the one on trial take over. */
    synchronized Decision approve(String id, String by) {
        Proposal p = find(id);
        LocalDate night = memory.now().orElseThrow().night();
        Address recipe = p.option().recipe();
        if (p.option() == Option.BIGGER && p.trial() == null) {
            ObjectNode bigger = memory.aspect(Memory.PROGRAM).deepCopy();
            add(Memory.LARGE_PROGRAM, "memory", bigger.put("limit", p.limit()), "Approved by " + by + ", after the night of " + night + ".");
        }
        if (p.action() == Action.TRY) {
            stage(recipe, "shadow", "On trial beside the one in use, approved by " + by + ", after the night of " + night + ".");
        } else {
            // The new one first: if the second change can't be made, the higher version serves, and the report goes on.
            Address before = memory.serving().orElseThrow();
            stage(recipe, "everyone", "Takes over, approved by " + by + ", after the night of " + night + ".");
            stage(before, "private", "Replaced by " + recipe + ", after the night of " + night + ".");
        }
        Decision d = new Decision(night, p.action(), p.option(), by, null, p.limit(), p.trial());
        Approvals.Answer answer = approvals.on(night.toString()).carryingOut(id, List.of(shared(p)), by, null,
                x -> new Approvals.Done(List.of(), DecisionLog.details(d)));
        if (answer instanceof Approvals.Answer.Refused refused) {
            throw new IllegalArgumentException(refused.why());
        }
        return d;
    }

    /** Turns a proposal down. A trial under way stops, and the next way out is offered, if there is one. */
    synchronized Decision decline(String id, String by, String why) {
        Proposal p = find(id);
        if (last(p.option(), Action.DECLINE)) {
            throw new IllegalArgumentException(id + " has already been turned down");
        }
        LocalDate night = memory.now().orElseThrow().night();
        if (onTrial().filter(p.option()::equals).isPresent()) {
            stage(p.option().recipe(), "private", "Turned down by " + by + ", after the night of " + night + ".");
        }
        Decision d = new Decision(night, Action.DECLINE, p.option(), by, why == null || why.isBlank() ? null : why,
                p.limit(), p.trial());
        approvals.on(night.toString()).decline(id, List.of(shared(p.id(), Action.DECLINE, p.option(), d.why())), by, null,
                d.why(), DecisionLog.details(d));
        return d;
    }

    /** A proposal by its id: the one made now, or one turned down earlier. The next way out waits until it is offered. */
    private Proposal find(String id) {
        View now = view();
        return Stream.concat(now.proposals().stream(), now.declined().stream()).filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("nothing called " + id + " is proposed now"));
    }

    /**
     * Everything that could be done now. While one is on trial that is only its taking over, once it has matched often
     * enough. Otherwise, while memory is short, it is to try each of the others. Where the program in use no longer makes
     * a report there is nothing to compare with, so a trial would say nothing, and taking over is all there is.
     */
    private List<Proposal> possible() {
        Memory.Outlook now = memory.now().orElse(null);
        if (now == null) {
            return List.of();
        }
        boolean out = now.state() == Memory.State.OUT;
        Option trying = onTrial().orElse(null);
        if (trying != null) {
            Trial t = trial(trying);
            return out || t.matched() >= t.needs() ? List.of(proposal(trying, Action.SWITCH, t)) : List.of();
        }
        if (!now.speaksUp()) {
            return List.of();
        }
        return Stream.of(Option.values()).filter(o -> o != serving() && !last(o, Action.STOP))
                .map(o -> proposal(o, out ? Action.SWITCH : Action.TRY, null)).toList();
    }

    private Proposal proposal(Option option, Action action, Trial trial) {
        JsonNode now = memory.aspect(memory.program(memory.serving().orElseThrow()));
        Long needed = null;
        long limit;
        if (option == Option.BIGGER && trial == null) {
            needed = needed();
            long size = now.path("limit").asLong();
            long step = now.path("step").asLong();
            limit = size + Math.max(1, Math.ceilDiv(needed - size, step)) * step;
        } else {
            limit = memory.limit(option.recipe());
        }
        String id = (action == Action.TRY ? "try-" : "switch-to-") + option.word() + "-program";
        return new Proposal(id, action, option, limit, needed, monthly(now, now.path("limit").asLong()),
                monthly(now, limit), now.path("price").path("currency").asText(), trial);
    }

    private static BigDecimal monthly(JsonNode memory, long limit) {
        return memory.path("price").path("amount").decimalValue().multiply(BigDecimal.valueOf(limit))
                .divide(BigDecimal.valueOf(MEGABYTE)).stripTrailingZeros();
    }

    /** The smallest limit that would leave free what the rules keep free, once the orders are all as they are now. */
    private long needed() {
        Address serving = memory.serving().orElseThrow();
        // If it has never run to the end, all that is known is that what it has is too little.
        return memory.most(serving).map(m -> Math.ceilDiv(m * 100, 100L - memory.keepFree())).orElse(memory.limit(serving) + 1);
    }

    private Option serving() {
        Address serving = memory.serving().orElse(null);
        return Stream.of(Option.values()).filter(o -> o.recipe().equals(serving)).findFirst().orElse(null);
    }

    private Optional<Option> onTrial() {
        return Stream.of(Option.values()).filter(o -> "shadow".equals(memory.stage(o.recipe()))).findFirst();
    }

    private Trial trial(Option option) {
        LocalDate since = decisions().stream().filter(d -> d.option() == option && d.action() == Action.TRY)
                .reduce((a, b) -> b).orElseThrow().after();
        List<Compared> nights = compared.all().stream().filter(c -> c.option() == option && c.night().isAfter(since)).toList();
        return new Trial(option, since, (int) nights.stream().filter(c -> Boolean.TRUE.equals(c.same())).count(),
                needs(option), most(nights.stream().map(Compared::held)), most(nights.stream().map(Compared::current)));
    }

    private static Long most(Stream<Long> held) {
        return held.filter(h -> h != null).max(Long::compare).orElse(null);
    }

    /** How many nights its reports must match, from its own expectation. */
    private int needs(Option option) {
        return Expectation.read(memory.entry(option.recipe()).aspects().get("expectation").body()).match().runs();
    }

    /** Whether the last thing decided about {@code option} was {@code action}. */
    private boolean last(Option option, Action action) {
        return decisions().stream().filter(d -> d.option() == option).reduce((a, b) -> b)
                .filter(d -> d.action() == action).isPresent();
    }

    private void stage(Address outcome, String stage, String note) {
        ObjectNode visibility = JsonNodeFactory.instance.objectNode().put("stage", stage);
        if (stage.equals("private")) {
            visibility.putArray("callers").add(Proposals.GOVERNOR);
        }
        add(outcome, "visibility", visibility, note);
    }

    private void add(Address entry, String aspect, JsonNode body, String note) {
        if (catalogue.append(Proposals.GOVERNOR, entry, Map.of(aspect, body), note) instanceof FileCatalogue.Refused r) {
            throw new IllegalStateException("nothing has changed: " + r.reason());
        }
    }

    private static String mb(long bytes) {
        return Math.round(bytes / 100_000.0) / 10.0 + " MB";
    }
}

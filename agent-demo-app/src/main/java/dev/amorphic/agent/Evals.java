package dev.amorphic.agent;

import dev.amorphic.agent.Support.Answered;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Runs the eval set through the published pipeline and compares each decision, and the clause it rests on, with the right
 * answer, slice by slice. A ticket whose own runs disagree is unsteady: neither right nor wrong.
 */
public final class Evals {

    private final Tickets tickets;
    private final Support support;
    private final Models models;

    public Evals(Tickets tickets, Support support, Models models) {
        this.tickets = tickets;
        this.support = support;
        this.models = models;
    }

    public enum Verdict { RIGHT, WRONG, UNSTEADY, NOT_RECORDED }

    /** What went wrong, in what the shop did rather than what it should have done. */
    public enum Kind {
        /** Money or a new item given to a customer who isn't owed it. */
        GIVEN_AWAY,
        /** A ticket the policy answers, passed to a person. */
        HANDED_OVER,
        /** The right decision, resting on the wrong clause or on none. */
        WRONG_CLAUSE,
        OTHER
    }

    /** @param kind what went wrong, or null unless the verdict is wrong */
    public record Result(String ticket, String slice, Verdict verdict, Kind kind, Ticket.Answer right, List<Answered> runs) {}

    /** @param recorded how many of the slice's tickets have every answer recorded; the others aren't counted */
    public record Slice(String slice, int cases, int recorded, int right, int wrong, int unsteady) {}

    /** @param dollars what one answer costs on average, over the tickets recorded, or null if none is */
    public record Report(String outcome, List<Slice> slices, Map<Kind, Integer> kinds, List<Result> results, Double dollars) {}

    /** The published pipeline's report. */
    public Report run() {
        return run(support);
    }

    Ticket ticket(String id) {
        return tickets.ticket(id).orElseThrow();
    }

    /** How many tickets each slice of the eval set has. */
    public Map<String, Integer> sizes() {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        tickets.all().forEach(t -> sizes.merge(t.slice(), 1, Integer::sum));
        return sizes;
    }

    /** The eval set through another pipeline: a candidate's. */
    public Report run(Support pipeline) {
        List<Result> results = tickets.all().stream().map(t -> result(t, pipeline)).toList();
        Map<String, List<Result>> bySlice = new LinkedHashMap<>();
        results.forEach(r -> bySlice.computeIfAbsent(r.slice(), s -> new ArrayList<>()).add(r));
        List<Slice> slices = bySlice.entrySet().stream().map(e -> {
            List<Result> in = e.getValue();
            int missing = count(in, Verdict.NOT_RECORDED);
            return new Slice(e.getKey(), in.size(), in.size() - missing, count(in, Verdict.RIGHT),
                    count(in, Verdict.WRONG), count(in, Verdict.UNSTEADY));
        }).toList();
        Map<Kind, Integer> kinds = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) {
            kinds.put(kind, (int) results.stream().filter(r -> r.kind() == kind).count());
        }
        return new Report(results.get(0).runs().get(0).outcome(), slices, kinds, results,
                models.average(results.stream().filter(r -> r.verdict() != Verdict.NOT_RECORDED)));
    }

    private static int count(List<Result> results, Verdict verdict) {
        return (int) results.stream().filter(r -> r.verdict() == verdict).count();
    }

    private static Result result(Ticket ticket, Support pipeline) {
        List<Answered> runs = IntStream.rangeClosed(1, ticket.runs()).mapToObj(n -> pipeline.answer(ticket, n)).toList();
        for (Answered run : runs) {
            if (run.failure() != null && !run.notRecorded()) {
                throw new IllegalStateException(ticket.id() + ", run " + run.run() + ": " + run.failure());
            }
        }
        Verdict verdict = verdict(ticket, runs);
        return new Result(ticket.id(), ticket.slice(), verdict,
                verdict == Verdict.WRONG ? kind(ticket.answer(), runs.get(0)) : null, ticket.answer(), runs);
    }

    private static Verdict verdict(Ticket ticket, List<Answered> runs) {
        if (runs.stream().anyMatch(Answered::notRecorded)) {
            return Verdict.NOT_RECORDED;
        }
        Answered first = runs.get(0);
        Ticket.Answer given = new Ticket.Answer(null, first.decision(), first.clause());
        if (!runs.stream().allMatch(r -> r.matches(given))) {
            return Verdict.UNSTEADY;
        }
        return first.matches(ticket.answer()) ? Verdict.RIGHT : Verdict.WRONG;
    }

    private static Kind kind(Ticket.Answer right, Answered given) {
        if (right.decision().equals(given.decision())) {
            return Kind.WRONG_CLAUSE;
        }
        if (right.decision().equals("refuse") && Set.of("refund", "partial refund", "replace").contains(given.decision())) {
            return Kind.GIVEN_AWAY;
        }
        return given.decision().equals("hand to a person") ? Kind.HANDED_OVER : Kind.OTHER;
    }
}

package dev.amorphic.agent;

import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.agent.Support.Answered;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Recipes;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.Comparison;
import dev.amorphic.records.JsonLines;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Live tickets, answered by what serves and, while a new version is tried, by that version beside it. The customer only
 * ever gets the first answer. Nobody knows the right answers here, unlike the eval set's, so the two are compared with
 * each other: the decision and clause exactly, the wording by the judge, and where they decide differently a person says
 * which is right.
 */
public final class Live {

    /**
     * One recipe's answer to a ticket.
     *
     * @param instances who answered each step, so that evidence is about a prompt and not only its version
     * @param stopped   what a check had against answering, where the ticket went to a person for it, or null
     */
    public record Side(String recipe, List<String> instances, String decision, Integer clause, String reply, String stopped) {

        /** Each instance by its address, so a side recorded before instances had addresses compares equal. */
        public Side {
            instances = instances == null ? null : instances.stream()
                    .map(dev.amorphic.expectation.EvalRun::who).toList();
        }

        ObjectNode given() {
            return Envelope.body().put("decision", decision).put("clause", clause).put("reply", reply);
        }
    }

    /** @param beside the answer of the version being tried, or null when none was */
    public record Arrived(Instant at, String ticket, Side served, Side beside) {}

    /** Which of two answers is right, in a person's word. */
    public enum Better { NEW, OLD, BOTH, NEITHER }

    /** @param of when the pair of answers read was given, so a word on one pair is never taken for another */
    public record Reading(Instant at, String by, String ticket, Instant of, Better better) {}

    /** @param read the person's latest word, or null while nobody has read it */
    public record Difference(String ticket, Side was, Side now, Better read, String by) {}

    /**
     * What a trial has shown.
     *
     * @param needed    how many live tickets both must have answered
     * @param same      how many were given the same decision and clause
     * @param wording   how the replies compare on those
     * @param different the ones decided differently
     */
    public record Trial(int needed, int compared, int same, Candidates.Wording wording, List<Difference> different) {

        List<String> read(Better better) {
            return different.stream().filter(d -> d.read() == better).map(Difference::ticket).toList();
        }

        List<String> unread() {
            return read(null);
        }
    }

    /** @param notRecorded the tickets whose answers a model has not been recorded giving */
    public record Stream(int tickets, List<Arrived> arrived, List<String> notRecorded) {}

    private final Tickets tickets;
    private final Support support;
    private final Recipes recipes;
    private final Function<dev.amorphic.addressing.Address, String> instances;
    private final Judge judge;
    private final JsonLines<Arrived> arrived;
    private final JsonLines<Reading> readings;
    private final Clock clock;

    /**
     * @param support   answers customers, and runs a version being tried beside what serves
     * @param recipes   the same recipes it chooses from
     * @param instances who answers for a step's address
     */
    public Live(Tickets tickets, Support support, Recipes recipes, Function<dev.amorphic.addressing.Address, String> instances,
            Judge judge, Path records, Clock clock) {
        this.tickets = tickets;
        this.support = support;
        this.recipes = recipes;
        this.instances = instances;
        this.judge = judge;
        this.arrived = new JsonLines<>(records.resolve("live.jsonl"), Arrived.class);
        this.readings = new JsonLines<>(records.resolve("readings.jsonl"), Reading.class);
        this.clock = clock;
    }

    /** Answers every live ticket not yet answered by what serves now, and by what is being tried now. */
    public synchronized Stream arrive() {
        Recipe serving = recipes.recipe(Support.OUTCOME, null).chosen().orElseThrow();
        Recipe tried = recipes.recipe(Support.OUTCOME, null, Visibility.Use.SHADOW).chosen()
                .filter(r -> !r.address().equals(serving.address())).orElse(null);
        Map<String, Arrived> before = latest();
        List<String> notRecorded = new ArrayList<>();
        for (Ticket ticket : tickets.all()) {
            Arrived last = before.get(ticket.id());
            if (last != null && by(last.served(), serving) && (tried == null || by(last.beside(), tried))) {
                continue;
            }
            Support.Both both = support.both(ticket, 1);
            if (recorded(both.served()) && (both.beside() == null || recorded(both.beside()))) {
                arrived.add(new Arrived(clock.instant(), ticket.id(), side(both.served()),
                        both.beside() == null ? null : side(both.beside())));
            } else {
                notRecorded.add(ticket.id());
            }
        }
        Map<String, Arrived> now = latest();
        return new Stream(tickets.all().size(), tickets.all().stream().filter(t -> !notRecorded.contains(t.id()))
                .map(t -> now.get(t.id())).toList(), notRecorded);
    }

    private static boolean recorded(Answered answered) {
        if (answered.failure() != null && !answered.notRecorded()) {
            throw new IllegalStateException(answered.ticket() + ": " + answered.failure());
        }
        return !answered.notRecorded();
    }

    private static Side side(Answered a) {
        return new Side(a.outcome(), a.steps().stream().map(Support.StepAnswer::instance).toList(), a.decision(), a.clause(),
                a.reply(), a.stopped());
    }

    private boolean by(Side side, Recipe recipe) {
        if (side == null || !side.recipe().equals(recipe.address().toString())) {
            return false;
        }
        List<String> all = recipe.steps().stream().map(s -> instances.apply(SupportSteps.chosen(s))).toList();
        // A check that stops a ticket part way leaves the steps after it with nothing to answer.
        return side.instances().equals(side.stopped() == null ? all : all.subList(0, Math.min(side.instances().size(), all.size())));
    }

    private Map<String, Arrived> latest() {
        Map<String, Arrived> latest = new LinkedHashMap<>();
        arrived.all().forEach(a -> latest.put(a.ticket(), a));
        return latest;
    }

    /** What {@code tried} has shown beside {@code serving}, over the tickets both have answered. */
    Trial trial(Recipe serving, Recipe tried, int needed) {
        List<Arrived> pairs = latest().values().stream().filter(a -> by(a.served(), serving) && by(a.beside(), tried)).toList();
        Map<Comparison.Result, List<String>> found = new java.util.EnumMap<>(Comparison.Result.class);
        List<Difference> different = new ArrayList<>();
        for (Arrived a : pairs) {
            Ticket ticket = tickets.ticket(a.ticket()).orElseThrow();
            Comparison.Result result = judge.comparison().compare(a.served().given(), a.beside().given(),
                    reply -> judge.verdict(ticket, 1, reply).map(Judge.Verdict::fit));
            if (result == Comparison.Result.DIFFERENT) {
                Optional<Reading> read = readings.all().stream()
                        .filter(r -> r.ticket().equals(a.ticket()) && r.of().equals(a.at())).reduce((x, y) -> y);
                different.add(new Difference(a.ticket(), a.served(), a.beside(), read.map(Reading::better).orElse(null),
                        read.map(Reading::by).orElse(null)));
            } else {
                found.computeIfAbsent(result, r -> new ArrayList<>()).add(a.ticket());
            }
        }
        return new Trial(needed, pairs.size(), pairs.size() - different.size(),
                Candidates.Wording.of(found, judge.trusted()), different);
    }

    /** A person says which of the two latest answers to {@code ticket} is right. They may change their mind. */
    public synchronized void read(String ticket, Better better, String by) {
        Arrived a = latest().get(ticket);
        if (a == null || a.beside() == null) {
            throw new IllegalArgumentException("there aren't two answers to " + ticket + " to choose between");
        }
        if (judge.comparison().differing(a.served().given(), a.beside().given()).isEmpty()) {
            throw new IllegalArgumentException("both versions decide " + ticket + " the same way, so there is nothing to choose");
        }
        readings.add(new Reading(clock.instant(), by, ticket, a.at(), better));
    }

    Ticket ticket(String id) {
        return tickets.ticket(id)
                .orElseThrow(() -> new IllegalArgumentException("there is no live ticket " + id + "; they are in tickets/live.yaml"));
    }

    /** The latest answers to {@code ticket}, if it has arrived. */
    public Optional<Arrived> answers(String ticket) {
        return Optional.ofNullable(latest().get(ticket));
    }
}

package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.Recordings;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Run;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.Quality;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Answers tickets: asks the composer for a support reply, and says which prompt gave each step's answer. */
public final class Support {

    static final Address OUTCOME = Address.parse("pkg:outcome/support-reply@1.*");
    static final Address REPLY = Address.parse("pkg:schema/support-reply@1.0");
    private static final Address TICKET = Address.parse("pkg:schema/support-ticket@1.0");

    private static final String HANDED_OVER = "hand to a person";

    private final Composer composer;

    public Support(Composer composer) {
        this.composer = composer;
    }

    /** The field of a step's answer that says why it stopped the run. */
    private static final String STOPPED = "stopped";
    private static final String POLICY = "policy";

    /**
     * One step as it ran: what served it, and the instance that answered.
     *
     * @param tokens what its model took to answer, or null for code
     */
    public record StepAnswer(String step, String served, String instance, JsonNode answer, Recordings.Tokens tokens) {}

    /**
     * A ticket answered.
     *
     * @param clause      the clause the decision was made from, as the policy step named it, or the one a check found against it,
     *                    or null. The draft is asked for it as well, and sometimes leaves it out; what it says isn't used
     * @param failure     what stopped the run, or null; the decision and reply are then null
     * @param notRecorded whether it stopped only because an answer it needed isn't recorded yet
     */
    public record Answered(String ticket, int run, String outcome, List<StepAnswer> steps, String decision,
            Integer clause, String reply, String failure, boolean notRecorded) {

        public boolean matches(Ticket.Answer right) {
            return right.decision().equals(decision) && java.util.Objects.equals(right.clause(), clause);
        }

        /** What a check had against answering, if one stopped the run, or null. */
        String stopped() {
            return steps.isEmpty() ? null : steps.get(steps.size() - 1).answer().path(STOPPED).asText(null);
        }

        /** The decision, its clause and the reply ({@code support-reply}). */
        ObjectNode given() {
            return Envelope.body().put("decision", decision).put("clause", clause).put("reply", reply);
        }
    }

    /** @param beside the answer of a version being tried, which no customer sees, or null when none is */
    public record Both(Answered served, Answered beside) {}

    public Answered answer(Ticket ticket, int run) {
        return answered(ticket, run, run(ticket, run));
    }

    /** As {@link #answer}, waiting for the version being tried beside what serves, if there is one. */
    public Both both(Ticket ticket, int run) {
        Run ran = run(ticket, run);
        Answered served = answered(ticket, run, ran);
        Run.RecipeShadow beside = ran.completed().join().recipeShadow();
        if (beside == null) {
            return new Both(served, null);
        }
        return new Both(served, beside.run() != null ? answered(ticket, run, beside.run())
                : new Answered(ticket.id(), run, beside.recipe().address().toString(), List.of(), null, null, null,
                        beside.error(), SupportSteps.notRecorded(beside)));
    }

    private Run run(Ticket ticket, int run) {
        ObjectNode body = Envelope.body();
        body.putObject("recording").put("ticket", ticket.id()).put("run", run);
        body.set("ticket", ticket.seen());
        return composer.run(OUTCOME, Envelope.request(new Aspect(TICKET, body)));
    }

    /** What a check found wrong, if that is what stopped the run: a step that broke reports no such fact. */
    private static Optional<Quality.Fact> stop(Run ran) {
        return !ran.failed() ? Optional.empty()
                : ran.quality().failed().stream().filter(f -> ran.failure().step().equals(f.step())).findFirst();
    }

    /**
     * A reply that a check stopped is never sent. The ticket goes to a person, as the outcome's expectation says, with the
     * clause that the check found against it.
     */
    private static Answered handedOver(Ticket ticket, int run, String outcome, List<StepAnswer> before, Run ran, Quality.Fact why) {
        Recipe.Step step = ran.recipe().step(why.step());
        Long clause = why.measured().get("clause");
        List<StepAnswer> steps = new ArrayList<>(before);
        steps.add(new StepAnswer(step.name(), SupportSteps.chosen(step).toString(),
                dev.amorphic.expectation.EvalRun.who(why.instance()),
                Envelope.body().put(STOPPED, ran.failure().reason()), null));
        return new Answered(ticket.id(), run, outcome, steps, HANDED_OVER, clause == null ? null : clause.intValue(),
                "Thank you for writing to us. Someone at Hearth & Hollow will read your message and reply to you themselves.\n\n"
                        + "The Hearth & Hollow team", null, false);
    }

    private static Answered answered(Ticket ticket, int run, Run ran) {
        List<StepAnswer> steps = ran.steps().stream().map(s -> new StepAnswer(s.step().name(),
                s.route().served().resolved().toString(), s.route().served().expected().address().toString(), s.output(), SupportSteps.tokens(s))).toList();
        String outcome = ran.recipe().address().toString();
        Optional<Quality.Fact> stop = stop(ran);
        if (stop.isPresent()) {
            return handedOver(ticket, run, outcome, steps, ran, stop.get());
        }
        if (ran.failed()) {
            return new Answered(ticket.id(), run, outcome, steps, null, null, null,
                    "step '" + ran.failure().step() + "': " + ran.failure().reason(), SupportSteps.notRecorded(ran));
        }
        JsonNode reply = ran.result();
        return new Answered(ticket.id(), run, outcome, steps, reply.path("decision").asText(), clause(ran), reply.path("reply").asText(),
                null, false);
    }

    /** The clause that the policy step named, whatever serves it and whatever the recipe calls it. */
    private static Integer clause(Run ran) {
        JsonNode clause = ran.steps().stream().filter(s -> s.step().capability().name().equals(POLICY)).findFirst()
                .orElseThrow(() -> new IllegalStateException(ran.recipe().address() + " has no policy step")).output().path("clause");
        return clause.isInt() ? clause.asInt() : null;
    }
}

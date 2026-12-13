package dev.amorphic.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Run;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.util.List;

/** Answers tickets: asks the composer for a support reply, and says which prompt gave each step's answer. */
public final class Support {

    static final Address OUTCOME = Address.parse("pkg:outcome/support-reply@1.*");
    static final Address REPLY = Address.parse("pkg:schema/support-reply@1.0");
    private static final Address TICKET = Address.parse("pkg:schema/support-ticket@1.0");

    private final Composer composer;

    public Support(Composer composer) {
        this.composer = composer;
    }

    /** One step as it ran: what served it, and the instance that answered. */
    public record StepAnswer(String step, String served, String instance, JsonNode answer) {}

    /**
     * A ticket answered.
     *
     * @param clause      the clause the decision rests on, or null
     * @param failure     what stopped the run, or null; the decision and reply are then null
     * @param notRecorded whether it stopped only because an answer it needed isn't recorded yet
     */
    public record Answered(String ticket, int run, String outcome, List<StepAnswer> steps, String decision,
            Integer clause, String reply, String failure, boolean notRecorded) {

        public boolean matches(Ticket.Answer right) {
            return right.decision().equals(decision) && java.util.Objects.equals(right.clause(), clause);
        }

        /** The decision, its clause and the reply, as the pipeline gave them ({@code support-reply}). */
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
        return new Both(served, beside.ok() ? answered(ticket, run, beside.run())
                : new Answered(ticket.id(), run, beside.recipe().address().toString(), List.of(), null, null, null,
                        beside.error(), SupportSteps.notRecorded(beside)));
    }

    private Run run(Ticket ticket, int run) {
        ObjectNode body = Envelope.body();
        body.putObject("recording").put("ticket", ticket.id()).put("run", run);
        body.set("ticket", ticket.seen());
        return composer.run(OUTCOME, Envelope.request(new Aspect(TICKET, body)));
    }

    private static Answered answered(Ticket ticket, int run, Run ran) {
        List<StepAnswer> steps = ran.steps().stream().map(s -> new StepAnswer(s.step().name(),
                s.route().served().resolved().toString(), s.route().served().expected().identity(), s.output())).toList();
        String outcome = ran.recipe().address().toString();
        if (ran.failed()) {
            return new Answered(ticket.id(), run, outcome, steps, null, null, null,
                    "step '" + ran.failure().step() + "': " + ran.failure().reason(), SupportSteps.notRecorded(ran));
        }
        JsonNode reply = ran.result();
        return new Answered(ticket.id(), run, outcome, steps, reply.path("decision").asText(),
                reply.path("clause").isInt() ? reply.path("clause").asInt() : null, reply.path("reply").asText(), null,
                false);
    }
}

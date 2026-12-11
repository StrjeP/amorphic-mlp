package dev.amorphic.demo.compose;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.access.Reply;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Run;
import dev.amorphic.demo.evidence.EvidenceRecorder;
import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import java.math.BigDecimal;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where the app's endpoints ask for what they want (spec 04). Each asks for an outcome; the composer works out the
 * run and carries it out. Once a run's comparisons are in, its pricing calls and its shadow result go to evidence.
 */
public class Outcomes {

    private static final Logger LOG = LoggerFactory.getLogger(Outcomes.class);

    /** Callers ask for a major, so a newer recipe widened to everyone serves without them changing (spec 04, section 10). */
    public static final Address QUOTE = Address.parse("pkg:outcome/quote@1.*");
    public static final Address ACCOUNT_VALUE = Address.parse("pkg:outcome/account-value@1.*");
    static final Address QUOTE_REQUEST = Address.parse("pkg:schema/quote-request@1.0");
    static final Address ACCOUNT_VALUE_REQUEST = Address.parse("pkg:schema/account-value-request@1.0");

    private final Composer composer;
    private final EvidenceRecorder evidence;
    private final Clock clock;

    public Outcomes(Composer composer, EvidenceRecorder evidence, Clock clock) {
        this.composer = composer;
        this.evidence = evidence;
        this.clock = clock;
    }

    /** A quote: a run of one step, convert. */
    public Run quote(String requestId, BigDecimal amount, String from, String to) {
        return run(requestId, QUOTE, new Aspect(QUOTE_REQUEST, Envelope.body()
                .put("amount", amount.toPlainString()).put("from", from).put("to", to)));
    }

    /** An account's value: load its positions, convert each to {@code currency}, add them up. */
    public Run accountValue(String requestId, String account, String currency) {
        return run(requestId, ACCOUNT_VALUE, new Aspect(ACCOUNT_VALUE_REQUEST, Envelope.body()
                .put("account", account).put("currency", currency)));
    }

    private Run run(String requestId, Address outcome, Aspect input) {
        Run run = composer.run(outcome, Envelope.request(input, requestId));
        if (!run.failed()) {
            run.completed().whenComplete((done, e) -> {
                if (e != null) {
                    LOG.warn("couldn't finish recording {} (request {})", outcome, requestId, e);
                } else {
                    record(requestId, run, done);
                }
            });
        }
        return run;
    }

    /**
     * Every pricing call, compared or not; if anything was compared, the outcome's shadow result; for a recipe made
     * from a plan, each step served by another version than the plan chose; and, if a newer recipe ran beside this
     * one, its result against the served one, and its own departures from its plan.
     */
    private void record(String requestId, Run run, Run.Completed done) {
        String topology = done.topology() == null ? null : done.topology().toString();
        for (Run.StepRun s : run.steps()) {
            if (!ReloadableRouting.CAPABILITY.equals(s.step().capability().name())) {
                continue;
            }
            for (Run.Call c : s.calls()) {
                evidence.record(pricingCall(requestId, run.generation(), s, c, topology));
            }
        }
        if (done.compared()) {
            evidence.outcome(new EvidenceRecorder.OutcomeCall(run.generation(), clock.instant(), requestId,
                    run.recipe().address().toString(), run.result(), done.shadowResult(), done.shadowError(), topology));
        }
        departures(requestId, run, done, topology);
        Run.RecipeShadow beside = done.recipeShadow();
        if (beside != null) {
            String besideTopology = beside.completed() == null || beside.completed().topology() == null ? null
                    : beside.completed().topology().toString();
            evidence.outcome(new EvidenceRecorder.OutcomeCall(run.generation(), clock.instant(), requestId,
                    run.recipe().address().toString(), run.result(), beside.result(), beside.error(), besideTopology,
                    beside.recipe().address().toString(), cost(run), beside.run() == null ? null : cost(beside.run())));
            if (beside.run() != null) {
                departures(requestId, beside.run(), beside.completed(), besideTopology);
            }
        }
    }

    private static EvidenceRecorder.Cost cost(Run run) {
        return new EvidenceRecorder.Cost(run.calls(), run.took());
    }

    private void departures(String requestId, Run run, Run.Completed done, String topology) {
        for (Run.Departure d : done.departures()) {
            evidence.departure(new EvidenceRecorder.DepartureCall(run.generation(), clock.instant(), requestId,
                    run.recipe().plan().toString(), run.recipe().address().toString(), d.step(), d.planned().toString(),
                    d.resolved().toString(), d.role(), topology));
        }
    }

    private EvidenceRecorder.Call pricingCall(String requestId, long generation, Run.StepRun s, Run.Call c,
            String topology) {
        JsonNode in = c.request().primary().body();
        var served = s.route().served();
        var other = s.route().compared();
        Run.Compared compared = c.compared() == null ? null : c.compared().join();
        BigDecimal shadowValue = null;
        String shadowError = null;
        if (compared != null) {
            if (compared.ok()) {
                shadowValue = amount(compared.reply());
            } else {
                shadowError = compared.error();
            }
        }
        return new EvidenceRecorder.Call(generation, clock.instant(), requestId, new BigDecimal(in.path("amount").asText()),
                in.path("from").asText(), in.path("to").asText(), served.resolved().toString(), served.binding(),
                served.role(), amount(c.reply()), other == null ? null : other.resolved().toString(), shadowValue,
                shadowError, EvidenceRecorder.Timings.of(c.reply().timing()),
                compared == null || compared.reply() == null ? null : EvidenceRecorder.Timings.of(compared.reply().timing()),
                topology, identity(c.answered()), compared == null ? null : identity(compared.answered()));
    }

    private static BigDecimal amount(Reply reply) {
        return new BigDecimal(reply.envelope().primary().body().path("amount").asText());
    }

    private static String identity(InstanceRef i) {
        return i == null ? null : i.identity();
    }
}

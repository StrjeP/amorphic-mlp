package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.steps.PolicyRules;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The policy step as code: on facts taken by hand, and as a candidate on the real recordings. */
class PolicyRulesTest {

    static final Path ENV = Path.of(System.getProperty("agent.env"));
    static final Address RULES = Address.parse("pkg:support/policy@1.3?lang=java");
    static final Tickets TICKETS = new Tickets(ENV.resolve("tickets/eval.yaml"));

    @TempDir
    Path records;

    static ObjectNode asked(Ticket t) {
        ObjectNode asked = Envelope.body().put("category", t.answer().category()).put("received", t.received());
        asked.set("facts", Built.facts(t));
        asked.set("order", t.seen().get("order"));
        return asked;
    }

    static OptionalInt clause(String asks, String said, String received, String order) throws IOException {
        ObjectNode asked = Envelope.body().put("category", "delivery").put("received", received);
        asked.putObject("facts").put("asks", asks).put("mentions", "none").put("delivered_on", said).putArray("items");
        asked.set("order", new ObjectMapper().readTree(order));
        return PolicyRules.clause(asked);
    }

    @Test
    void givenTheRightFactsItNamesTheRightClauseOnEveryTicket() {
        assertThat(TICKETS.all()).hasSize(281).allSatisfy(t -> {
            Integer right = t.answer().clause();
            assertThat(PolicyRules.clause(asked(t))).as(t.id()).isEqualTo(right == null ? OptionalInt.empty() : OptionalInt.of(right));
        });
    }

    /** What the smaller model gave on T-0243, and the prompt then named no clause. */
    @Test
    void aDeliveryDateThatAgreesWithTheRecordChangesNothing() {
        Ticket t = TICKETS.ticket("T-0243").orElseThrow();
        ObjectNode asked = asked(t);
        OptionalInt without = PolicyRules.clause(asked);

        asked.withObject("facts").put("delivered_on", t.order().path("delivered").asText());

        assertThat(PolicyRules.clause(asked)).isEqualTo(without).isPresent();
    }

    @Test
    void theDeliveryFeeIsDecidedOnceTheOrderHasComeOrItsDayHasPassed() throws IOException {
        String order = "{\"promised\": \"2026-12-11\", \"items\": []}";
        assertThat(clause("delivery-fee", null, "2026-12-11", order)).isEmpty();
        assertThat(clause("delivery-fee", null, "2026-12-12", order)).hasValue(6);
        assertThat(clause("help", null, "2026-12-12", order)).isEmpty();
        assertThat(clause("delivery-fee", "2026-12-10", "2026-12-12", order.replace("\"items\"", "\"delivered\": \"2026-12-12\", \"items\"")))
                .as("the customer and the record disagree").hasValue(8);
    }

    @Test
    void itIsJudgedAsAnyVersionIsAndNeedsNoPermission() throws Exception {
        AgentConfig config = new AgentConfig();
        Instance self = config.self("agent-app-test");
        ExecutorService background = config.background();
        SupportSteps steps = config.steps(self, ENV, config.policy(ENV));
        try (FileCatalogue published = config.published(ENV, records); FileCatalogue workshop = config.workshop(ENV, records)) {
            Models models = config.models(published, steps);
            var recipes = config.recipes(published, workshop, models);
            Tickets tickets = config.tickets(ENV);
            Support support = config.support(recipes, steps, background, self, records);
            Evals evals = config.evals(tickets, published, steps, background, self, models);
            EvalRunLog runs = config.evalRuns(records);
            Judge judge = config.judge(published, steps, tickets, runs, ENV);
            Candidates candidates = config.candidates(published, tickets, evals, steps, background, self, judge, models, runs);
            Live live = config.live(ENV, support, recipes, steps, judge, records);
            Wants wants = config.wants(ENV, published, workshop, candidates, evals, steps, models);
            Governor governor = config.governor(published, workshop, candidates, live, wants, config.built(ENV, workshop, steps, tickets, runs),
                    models, ENV, records);

            Governor.Finding found = governor.look().stream().filter(f -> f.candidate().equals(RULES)).findFirst().orElseThrow();

            assertThat(found.added()).as("it takes the step's place as it is").isNull();
            assertThat(found.needs()).as("no model is sent anything").isNull();
            assertThat(found.judged().instance()).isEqualTo("pkg:instance/policy-1.3?host=agent-app-test");
            assertThat(found.judged().compared()).isGreaterThan(270);
            assertThat(found.judged().cost().after()).isLessThan(found.judged().cost().before());
        } finally {
            background.shutdown();
        }
    }

    /** New recordings may add lines to it, and {@code record.py} says when it needs them; what is there has to be so. */
    @Test
    void theRecordingScriptIsToldWhatTheRulesSay() throws IOException {
        assertThat(PolicyClauses.lines(ENV)).as("run ./gradlew :agent-demo-app:policyClauses")
                .containsAll(Files.readAllLines(ENV.resolve(PolicyClauses.FILE)));
    }
}

package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Router;
import dev.amorphic.demo.compose.Outcomes;
import dev.amorphic.demo.evidence.EvidenceRecorder;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.topology.TopologyLog;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A run of a recipe made from a plan, whose step the routing served with another version than the plan chose: the
 * departure goes to evidence, and the inventory reads it as it reads {@code /evidence}.
 */
class PlanDeparturesTest {

    /** The recipe's own address; callers ask for the major, Outcomes.QUOTE. */
    static final Address QUOTE_1_0 = Address.parse("pkg:outcome/quote@1.0");
    static final Address PLAN = Address.parse("pkg:plan/quote?hash=0123abcd");
    static final Address PLANNED = Address.parse("pkg:amorphic/pricing-calc@1.0?lang=java");
    static final Address SERVED = Address.parse("pkg:amorphic/pricing-calc@1.1?lang=java");
    static final Address REQUEST = Address.parse("pkg:schema/pricing-calc-convert-request@1.0");
    static final Address REPLY = Address.parse("pkg:schema/pricing-calc-convert-reply@1.0");
    static final InstanceRef APP = new InstanceRef("app-1", Address.parse("pkg:amorphic/app@1.0"), null);

    static final Recipe PLANNED_QUOTE = new Recipe(QUOTE_1_0, Address.parse("pkg:schema/quote-request@1.0"),
            "A quote, from a plan.", List.of(new Recipe.Step("convert", Address.parse("pkg:amorphic/pricing-calc@1.*?lang=java"),
                    REQUEST, null, null, Map.of("amount", "input.amount", "from", "input.from", "to", "input.to"), PLANNED)),
            PLAN);

    final LocalBinding pricing = new LocalBinding(r -> Envelope.reply(r,
            new Aspect(REPLY, Envelope.body().put("amount", "12.52").put("currency", "USD"))));

    final Router servesTheNewer = () -> new Router.Routing() {
        public long generation() {
            return 0;
        }

        public Router.Route route(Recipe.Step step) {
            return Router.Route.of(new Router.Leg("champion", SERVED, "local", null,
                    new InstanceRef("java-2", SERVED, null), false, pricing));
        }
    };

    @Test
    void aDepartureIsRecordedAndTheInventoryReadsIt() {
        EvidenceRecorder evidence = new EvidenceRecorder(new ObjectMapper());
        Outcomes outcomes = new Outcomes(new Composer(() -> List.of(PLANNED_QUOTE), servesTheNewer, Runnable::run,
                TopologyLog.inMemory(), APP, Clock.systemUTC()), evidence, Clock.systemUTC());

        outcomes.quote("r1", new BigDecimal("10.02"), "GBP", "USD").completed().join();
        outcomes.quote("r2", new BigDecimal("3.00"), "GBP", "USD").completed().join();

        EvidenceView view = InventoryConfig.evidenceView(evidence.summary());
        assertThat(view.departures()).singleElement().satisfies(d -> {
            assertThat(d.plan()).isEqualTo(PLAN.toString());
            assertThat(d.step()).isEqualTo("convert");
            assertThat(d.planned()).isEqualTo(PLANNED.toString());
            assertThat(d.resolved()).isEqualTo(SERVED.toString());
            assertThat(d.total()).isEqualTo(2);
            assertThat(d.topology()).startsWith("pkg:topology/quote?hash=");
        });
    }

    @Test
    void aHandWrittenRecipeRecordsNoDepartures() {
        EvidenceRecorder evidence = new EvidenceRecorder(new ObjectMapper());
        Recipe byHand = new Recipe(QUOTE_1_0, PLANNED_QUOTE.input(), "A quote, by hand.", List.of(new Recipe.Step(
                "convert", Address.parse("pkg:amorphic/pricing-calc"), REQUEST, null, null, PLANNED_QUOTE.steps().get(0).with())));
        Outcomes outcomes = new Outcomes(new Composer(() -> List.of(byHand), servesTheNewer, Runnable::run,
                TopologyLog.inMemory(), APP, Clock.systemUTC()), evidence, Clock.systemUTC());

        outcomes.quote("r1", new BigDecimal("10.02"), "GBP", "USD").completed().join();

        assertThat(InventoryConfig.evidenceView(evidence.summary()).departures()).isEmpty();
    }
}

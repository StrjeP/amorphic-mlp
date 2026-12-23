package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipe;
import dev.amorphic.composer.Recipes;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.planner.Action;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.PlanRecipe;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** From the real recordings: refunds the rules forbid call for a want, nothing meets it, and finance is asked for a check. */
class WantsTest {

    static final Path ENV = Path.of(System.getProperty("agent.env"));
    static final String WANT = "want-policy-checked";
    static final String BUILD = "build-refund-rule";

    @TempDir
    Path records;

    private final AgentConfig config = new AgentConfig();
    private final Instance self = config.self("agent-app-test");
    private final ExecutorService background = config.background();
    private final SupportSteps steps = config.steps(self, ENV, config.policy(ENV));
    private FileCatalogue published;
    private FileCatalogue workshop;
    private Support support;
    private Tickets tickets;
    private Wants wants;
    private Governor governor;

    @BeforeEach
    void start() throws IOException {
        published = config.published(ENV, records);
        workshop = config.workshop(ENV, records);
        Models models = config.models(published, steps);
        Recipes recipes = config.recipes(published, workshop, models);
        tickets = config.tickets(ENV);
        support = config.support(recipes, steps, background, self, records);
        Evals evals = config.evals(tickets, published, steps, background, self, models);
        EvalRunLog runs = config.evalRuns(records);
        Judge judge = config.judge(published, steps, tickets, runs, ENV);
        Candidates candidates = config.candidates(published, tickets, evals, steps, background, self, judge, models, runs);
        Live live = config.live(ENV, support, recipes, steps, judge, records);
        wants = config.wants(ENV, published, workshop, candidates, evals, steps, models);
        governor = config.governor(published, workshop, candidates, live, wants,
                config.built(ENV, workshop, steps, tickets, runs), models, ENV, records);
    }

    @AfterEach
    void close() throws Exception {
        published.close();
        workshop.close();
        background.shutdown();
    }

    private Wants.Want look() {
        List<Wants.Want> all = wants.look();
        assertThat(all).hasSize(1);
        return all.get(0);
    }

    @Test
    void refundsTheRulesForbidLeadToAWantAndThenToADemandEachOnAnApproval() throws IOException {
        Wants.Want seen = look();
        assertThat(seen.state()).isEqualTo(Wants.State.PROPOSED);
        assertThat(seen.mistakes()).isNotEmpty().allSatisfy(m -> {
            assertThat(m.decision()).isIn("refund", "partial refund", "replace");
            assertThat(m.right().decision()).isNotEqualTo(m.decision());
        });
        assertThat(seen.proposal().evidence()).singleElement().asString().contains("T-0202", "T-0601");
        // The demand isn't there to approve before the want is.
        assertThatThrownBy(() -> governor.approve(BUILD, "you", "finance")).hasMessageContaining("nothing called");

        governor.approve(WANT, "you", null);

        Wants.Want unmet = look();
        assertThat(unmet.state()).isEqualTo(Wants.State.UNMET);
        assertThat(unmet.missing()).containsExactly(Clause.parse("pkg:schema/support-reply@1.0 is policy-checked"));
        assertThat(unmet.demand().after()).contains(Address.parse("pkg:support/draft@1.0?model=gpt-oss-120b"));
        assertThat(unmet.demand().contract().requires()).containsOnlyKeys("support-reply", "ticket", "facts", "clause");

        assertThatThrownBy(() -> governor.approve(BUILD, "you", null)).hasMessageContaining("for finance to approve");
        assertThatThrownBy(() -> governor.approve(BUILD, "you", "support")).hasMessageContaining("not support");
        assertThat(governor.approve(BUILD, "you", "finance").as()).isEqualTo("finance");

        assertThat(look().state()).isEqualTo(Wants.State.DEMANDED);
        assertThat(look().proposal()).isNull();
        Catalogue.Version asked = workshop.current().catalogue().capabilities().get("refund-rule").versions().get(0);
        assertThat(asked.isPlanned()).isTrue();
        assertThat(asked.contract()).isEqualTo(unmet.demand().contract());
        // Nobody has built it, so there is nothing to judge, and customers are answered as before.
        assertThat(governor.look()).extracting(f -> f.candidate().name()).doesNotContain("refund-rule");
        assertThat(support.answer(tickets.ticket("T-0205").orElseThrow(), 1).outcome()).isEqualTo("pkg:outcome/support-reply@1.0");
        assertThat(governor.decisions()).extracting(Governor.Decision::move).containsExactly(Governor.Move.WANT, Governor.Move.DEMAND);
        assertThat(Files.readString(ENV.resolve("workshop.yaml"))).doesNotContain("refund-rule@1.0");
    }

    /** The contracts tell the truth: from them alone the planner draws today's pipeline, and it answers every ticket the same. */
    @Test
    void thePlannerDrawsTodaysPipelineFromTheContracts() {
        List<Action> actions = published.current().catalogue().actions();
        Problem problem = new Problem("support-reply", Map.of("recording", Clause.parse("pkg:schema/recording@1.0"),
                "ticket", Clause.parse("pkg:schema/ticket@1.0"), "ticket.received", Clause.parse("pkg:schema/received@1.0"),
                "ticket.order", Clause.parse("pkg:schema/order@1.0")), Set.of(Clause.parse("pkg:schema/support-reply@1.0")),
                actions, actions.stream().map(Action::address).collect(Collectors.toSet()), "1");
        Recipe planned = PlanRecipe.of(Address.parse("pkg:outcome/support-reply@1.9"), Address.parse("pkg:schema/support-ticket@1.0"),
                "As planned.", problem, ((PlanResult.Found) Planner.plan(problem)).plan());
        Support asPlanned = new Support(new Composer(Recipes.among(() -> List.of(new Recipe(planned.address(), planned.input(),
                planned.description(), planned.steps()))), steps, background, null, InstanceRef.of(self), Clock.systemUTC()));

        assertThat(planned.steps()).extracting(Recipe.Step::name).containsExactly("classify", "extract", "policy", "draft");
        assertThat(tickets.all()).allSatisfy(t -> {
            assertThat(asPlanned.answer(t, 1).failure()).isNull();
            assertThat(asPlanned.answer(t, 1).given()).isEqualTo(support.answer(t, 1).given());
        });
    }
}

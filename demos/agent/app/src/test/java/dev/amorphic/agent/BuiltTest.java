package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.Governor.Finding;
import dev.amorphic.agent.Governor.Stage;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Recipes;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** From the real recordings: the check finance asked for is delivered, tested, put in the recipe by the planner, and published. */
class BuiltTest {

    static final Path ENV = Path.of(System.getProperty("agent.env"));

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
    private Evals evals;
    private Live live;
    private Wants wants;
    private Built built;
    private Governor governor;

    @BeforeEach
    void start() throws IOException {
        published = config.published(ENV, records);
        workshop = config.workshop(ENV, records);
        Models models = config.models(published, steps);
        Recipes recipes = config.recipes(published, workshop, models);
        tickets = config.tickets(ENV);
        support = config.support(recipes, steps, background, self, records);
        evals = config.evals(tickets, published, steps, background, self, models);
        EvalRunLog runs = config.evalRuns(records);
        Judge judge = config.judge(published, steps, tickets, runs, ENV);
        Candidates candidates = config.candidates(published, tickets, evals, steps, background, self, judge, models, runs);
        live = config.live(ENV, support, recipes, steps, judge, records);
        wants = config.wants(ENV, published, workshop, candidates, evals, steps, models);
        built = config.built(ENV, workshop, steps, tickets, runs);
        governor = config.governor(published, workshop, candidates, live, wants, built, models, ENV, records);
    }

    @AfterEach
    void close() throws Exception {
        published.close();
        workshop.close();
        background.shutdown();
    }

    private Finding look(String version) {
        return governor.look().stream().filter(f -> f.candidate().toString().contains("refund-rule@" + version)).findFirst().orElseThrow();
    }

    private Ticket ticket(String id) {
        return tickets.ticket(id).orElseThrow();
    }

    @Test
    void aCheckIsDeliveredTestedAddedByThePlannerTriedAndPublished() {
        assertThatThrownBy(built::deliver).hasMessageContaining("nobody has asked");
        governor.approve("want-policy-checked", "you", null);
        governor.approve("build-refund-rule", "you", "finance");

        // The first delivery misses the 14 days that sale items have, and no recipe is made with it.
        built.deliver();
        assertThat(wants.look().get(0).state()).isEqualTo(Wants.State.BUILT);
        Finding first = look("1.0");
        assertThat(first.proof().stopped()).isEmpty();
        assertThat(first.proof().letThrough()).extracting(Built.Miss::ticket).contains("T-0202", "T-0219");
        assertThat(first.proof().letThrough()).allSatisfy(m -> assertThat(m.right().clause()).isEqualTo(5));
        assertThat(first.proposal()).isNull();
        assertThat(first.added()).isNull();

        // The second passes. The planner puts it after the draft, which nobody told it.
        built.deliver();
        assertThat(look("1.0").stage()).isEqualTo(Stage.WITHDRAWN);
        Finding second = look("1.1");
        assertThat(second.proof().passes()).isTrue();
        assertThat(second.added().steps()).containsExactly("classify", "extract", "policy", "draft", "refund-rule");
        assertThat(second.judged().state()).isEqualTo(Candidates.State.READY);
        assertThat(second.judged().slices()).allSatisfy(s -> assertThat(s.lost()).isEmpty());
        assertThat(second.added().before()).hasSize(24);
        assertThat(second.added().after()).hasSizeLessThan(5);
        assertThatThrownBy(built::deliver).hasMessageContaining("everything");

        // On trial, customers are answered as before, and it answers beside.
        governor.approve("try-refund-rule-1.1", "you", null);
        Support.Both both = support.both(ticket("T-0202"), 1);
        assertThat(both.served().decision()).isEqualTo("refund");
        assertThat(both.beside().decision()).isEqualTo("hand to a person");
        assertThat(both.beside().clause()).isEqualTo(5);
        assertThat(both.beside().steps()).extracting(Support.StepAnswer::step).endsWith("draft", "refund-rule");

        live.arrive();
        Finding trial = look("1.1");
        assertThat(trial.trial().compared()).isGreaterThanOrEqualTo(20);
        trial.trial().unread().forEach(t -> live.read(t, Live.Better.NEW, "you"));
        assertThat(look("1.1").proposal().owner()).isEqualTo("finance");
        assertThatThrownBy(() -> governor.approve("publish-refund-rule-1.1", "you", null)).hasMessageContaining("for finance");
        governor.approve("publish-refund-rule-1.1", "you", "finance");

        // Now it serves, the want is met, and a reply that passes is the draft's own.
        assertThat(look("1.1").stage()).isEqualTo(Stage.PUBLISHED);
        assertThat(wants.look().get(0).state()).isEqualTo(Wants.State.MET);
        Support.Answered stopped = support.answer(ticket("T-0202"), 1);
        assertThat(stopped.outcome()).isEqualTo("pkg:outcome/support-reply@1.1");
        assertThat(stopped.decision()).isEqualTo("hand to a person");
        Support.Answered passed = support.answer(ticket("T-0101"), 1);
        assertThat(passed.matches(ticket("T-0101").answer())).isTrue();
        assertThat(passed.reply()).isNotBlank();
        assertThat(published.current().catalogue().capabilities().get("refund-rule").versions()).extracting(v -> v.address())
                .containsExactly(Address.parse("pkg:support/refund-rule@1.1?lang=java"));
        // The versions waiting in the workshop are still judged, now in the recipe that has the check.
        assertThat(governor.look()).filteredOn(f -> List.of("policy", "draft").contains(f.candidate().name()))
                .allSatisfy(f -> assertThat(f.judged()).isNotNull());
    }
}

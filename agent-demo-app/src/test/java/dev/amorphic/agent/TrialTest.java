package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.Governor.Finding;
import dev.amorphic.agent.Governor.Move;
import dev.amorphic.agent.Governor.Stage;
import dev.amorphic.agent.Live.Better;
import dev.amorphic.agent.steps.MadeUp;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Recipes;
import dev.amorphic.expectation.EvalRunLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A new version's way from the workshop to customers. Every answer here is made up by the test: policy 1.0 names no clause on
 * two live tickets and one of the eval set, where 1.1 does.
 */
class TrialTest {

    static final String TRY = "try-policy-1.1";
    static final String PUBLISH = "publish-policy-1.1";
    static final String STOP = "stop-policy-1.1";
    static final String FIXED = "T-0201";
    static final Map<String, Integer> LATE = Map.of("L-002", 1, "L-008", 5);

    @TempDir
    Path dir;

    private final List<AutoCloseable> open = new ArrayList<>();

    /** The app's parts, put together as it does. */
    record App(Governor governor, Wants wants, Live live, Support support, Tickets tickets, FileCatalogue published, FileCatalogue workshop) {}

    @BeforeEach
    void environment() throws IOException {
        Path from = Path.of(System.getProperty("agent.env"));
        Path env = dir.resolve("env");
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.filter(f -> !from.relativize(f).startsWith(".run")).toList()) {
                Files.copy(p, env.resolve(from.relativize(p).toString()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        List<Ticket> all = new ArrayList<>(new Tickets(env.resolve("tickets/eval.yaml")).all());
        all.addAll(new Tickets(env.resolve("tickets/live.yaml")).all());
        Map<String, Function<Ticket, Integer>> policies = new HashMap<>();
        Function<Ticket, Integer> right = t -> t.answer() == null ? LATE.get(t.id()) : t.answer().clause();
        policies.put(identity(env, "policy-1.1-"), right);
        policies.put(identity(env, "policy-1.0-"), t -> t.id().equals(FIXED) || LATE.containsKey(t.id()) ? null : right.apply(t));
        MadeUp.write(env, all, identity(env, "classify-1.0-"), identity(env, "extract-1.0-"), identity(env, "draft-1.0-"), policies,
                (t, clause) -> t.answer() != null && java.util.Objects.equals(t.answer().clause(), clause) ? t.answer().decision()
                        : t.answer() == null && clause != null ? "refuse" : t.answer() == null && !LATE.containsKey(t.id())
                                ? "answer" : "refund");
    }

    private static String identity(Path env, String start) throws IOException {
        return Files.readString(env.resolve("instances.yaml")).lines().filter(l -> l.contains("identity: " + start)).findFirst()
                .orElseThrow().replaceAll(".*identity: ", "").strip();
    }

    private App start() throws IOException {
        Path env = dir.resolve("env");
        Path records = dir.resolve("records");
        AgentConfig config = new AgentConfig();
        Instance self = config.self("agent-app-test");
        ExecutorService background = config.background();
        FileCatalogue published = config.published(env, records);
        FileCatalogue workshop = config.workshop(env, records);
        open.addAll(List.<AutoCloseable>of(published, workshop, background));
        SupportSteps steps = config.steps(self, env, config.policy(env));
        Models models = config.models(published, steps);
        Recipes recipes = config.recipes(published, workshop, models);
        Tickets tickets = config.tickets(env);
        Support support = config.support(recipes, steps, background, self, records);
        Evals evals = config.evals(tickets, published, steps, background, self, models);
        EvalRunLog runs = config.evalRuns(records);
        Judge judge = config.judge(published, steps, tickets, runs, env);
        Candidates candidates = config.candidates(published, tickets, evals, steps, background, self, judge, models, runs);
        Live live = config.live(env, support, recipes, steps, judge, records);
        Wants wants = config.wants(env, published, workshop, candidates, evals, steps, models);
        return new App(config.governor(published, workshop, candidates, live, wants,
                config.built(env, workshop, steps, tickets, runs), models, records), wants, live, support, tickets, published, workshop);
    }

    @AfterEach
    void close() throws Exception {
        for (AutoCloseable c : open) {
            c.close();
        }
    }

    /** Where policy 1.1 stands; the workshop holds other versions too. */
    private static Finding look(App app) {
        List<Finding> found = app.governor().look().stream().filter(f -> f.candidate().toString().contains("policy@1.1")).toList();
        assertThat(found).hasSize(1);
        return found.get(0);
    }

    @Test
    void aVersionIsTriedReadByAPersonAndPublishedEachOnAnApproval() throws IOException {
        App app = start();

        // Nothing is tried before a person approves it, and the customer is answered as today.
        assertThat(app.live().arrive().arrived()).hasSize(21).allSatisfy(a -> assertThat(a.beside()).isNull());
        Finding ready = look(app);
        assertThat(ready.stage()).isEqualTo(Stage.PRIVATE);
        assertThat(ready.judged().state()).isEqualTo(Candidates.State.READY);
        assertThat(ready.proposal().id()).isEqualTo(TRY);
        assertThat(ready.proposal().evidence()).singleElement().asString().contains("281 of the 281", "gains 1 and loses 0");

        app.governor().approve(TRY, "you", null);
        assertThat(look(app).stage()).isEqualTo(Stage.ON_TRIAL);
        assertThat(look(app).proposal()).isNull();
        assertThat(look(app).reasons()).contains("0 of the 20 live tickets a trial needs have been answered by both");

        // Both answer now. The customer still gets today's answer.
        assertThat(app.live().arrive().arrived()).hasSize(21).allSatisfy(a -> {
            assertThat(a.served().recipe()).isEqualTo("pkg:outcome/support-reply@1.0");
            assertThat(a.beside().recipe()).isEqualTo("pkg:outcome/support-reply@1.1");
        });
        Finding trial = look(app);
        assertThat(trial.trial().compared()).isEqualTo(21);
        assertThat(trial.trial().unread()).containsExactlyInAnyOrderElementsOf(LATE.keySet());
        assertThat(trial.trial().wording().same()).isEqualTo(19);
        assertThat(trial.proposal()).isNull();

        // A person's word decides, and a restart forgets none of it.
        app.live().read("L-002", Better.NEW, "you");
        app.live().read("L-008", Better.OLD, "you");
        assertThat(look(app).proposal().id()).isEqualTo(STOP);
        assertThat(look(app).reasons()).containsExactly("a person says it would answer 1 live ticket worse (L-008)");
        App again = start();
        again.live().read("L-008", Better.NEW, "you");
        assertThat(look(again).proposal().id()).isEqualTo(PUBLISH);
        assertThatThrownBy(() -> again.governor().approve(STOP, "you", null)).hasMessageContaining("nothing called " + STOP);

        again.governor().approve(PUBLISH, "you", null);
        assertThat(look(again).stage()).isEqualTo(Stage.PUBLISHED);
        Ticket fixed = again.tickets().ticket(FIXED).orElseThrow();
        Support.Both both = again.support().both(fixed, 1);
        assertThat(both.served().outcome()).isEqualTo("pkg:outcome/support-reply@1.1");
        assertThat(both.served().matches(fixed.answer())).isTrue();
        assertThat(both.beside()).isNull();

        assertThat(again.governor().decisions()).extracting(Governor.Decision::move).containsExactly(Move.TRY, Move.PUBLISH);
        assertThat(again.governor().decisions().get(1).evidence()).hasSize(2).last().asString()
                .contains("the new answer is right on 2 (L-002, L-008)");
        assertThat(Files.readString(dir.resolve("env/catalogue.yaml"))).doesNotContain("support-reply@1.1\n");
    }

    @Test
    void aTrialAPersonCallsWorseIsStoppedAndItsVersionWithdrawn() throws IOException {
        App app = start();
        app.governor().approve(TRY, "you", null);
        app.live().arrive();
        app.live().read("L-002", Better.OLD, "you");

        app.governor().approve(STOP, "you", null);

        assertThat(look(app).stage()).isEqualTo(Stage.WITHDRAWN);
        assertThat(look(app).reasons()).singleElement().asString().contains("today's answer is right on 1 (L-002)");
        assertThat(app.support().both(app.tickets().ticket(FIXED).orElseThrow(), 1).beside()).isNull();
    }

    @Test
    void thereIsNothingToChooseWhereBothDecideTheSame() throws IOException {
        App app = start();
        app.live().arrive();
        assertThatThrownBy(() -> app.live().read("L-001", Better.NEW, "you")).hasMessageContaining("aren't two answers");
        app.governor().approve(TRY, "you", null);
        app.live().arrive();
        assertThatThrownBy(() -> app.live().read("L-001", Better.NEW, "you")).hasMessageContaining("the same way");
        assertThat(Set.of(app.live().answers("L-001").orElseThrow().beside().decision())).containsExactly("answer");
    }
}

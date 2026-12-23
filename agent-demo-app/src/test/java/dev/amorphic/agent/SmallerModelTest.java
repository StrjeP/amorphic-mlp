package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.agent.Governor.Finding;
import dev.amorphic.agent.Governor.Stage;
import dev.amorphic.agent.steps.MadeUp;
import dev.amorphic.composer.Recipe;
import dev.amorphic.planner.Permission.Use;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * A step on a smaller model, which may be sent no customer's details. What it says is made up here: the same as the larger model
 * was recorded saying.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SmallerModelTest {

    static final Address CLASSIFY = Address.parse("pkg:support/classify@1.0?model=gpt-oss-20b");
    static final Address EXTRACT = Address.parse("pkg:support/extract@1.0?model=gpt-oss-20b");
    static final String TRY = "try-classify-1.0-gpt-oss-20b";
    static final String PUBLISH = "publish-classify-1.0-gpt-oss-20b";

    @TempDir
    static Path dir;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("agent.env", () -> dir.resolve("env").toString());
        r.add("agent.records", () -> dir.resolve("records").toString());
    }

    @BeforeAll
    static void environment() throws IOException {
        Path from = Path.of(System.getProperty("agent.env"));
        Path env = dir.resolve("env");
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : files.filter(f -> !from.relativize(f).startsWith(".run")).toList()) {
                Files.copy(p, env.resolve(from.relativize(p).toString()), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        List<Ticket> all = new ArrayList<>(new Tickets(env.resolve("tickets/eval.yaml")).all());
        all.addAll(new Tickets(env.resolve("tickets/live.yaml")).all());
        MadeUp.sameOfAnonymised(env, all, "classify-1.0-3020b1ea5465", "classify-1.0-9ced0f42f0f9");
    }

    @Autowired
    Governor governor;
    @Autowired
    Wants wants;
    @Autowired
    Live live;
    @Autowired
    Support support;
    @Autowired
    Tickets tickets;
    @Autowired
    Candidates candidates;

    private Finding look(Address version) {
        return governor.look().stream().filter(f -> f.candidate().equals(version)).findFirst().orElseThrow();
    }

    @Test
    void aSmallerModelWaitsForAPermissionAndBringsTheAnonymiserWithIt() {
        // The evidence is all there and nothing is proposed: nobody has signed. The planner already kept to the terms.
        Finding held = look(CLASSIFY);
        assertThat(held.judged().state()).isEqualTo(Candidates.State.READY);
        assertThat(held.needs()).isEqualTo(new Governor.Needs(List.of(Address.parse("pkg:model/gpt-oss-20b")), Use.SHADOW));
        assertThat(held.proposal()).isNull();
        assertThat(held.added().steps()).containsExactly("anonymise", "card-check", "classify", "extract", "policy", "draft");
        assertThat(held.added().extra()).containsExactly("anonymise", "card-check");
        assertThatThrownBy(() -> governor.approve(TRY, "you", "data")).hasMessageContaining("nothing called");

        // Only the smaller model is sent placeholders. The step that writes to the customer is sent the ticket itself.
        Recipe made = wants.recipeWith(CLASSIFY).orElseThrow().recipe();
        assertThat(made.step("classify").with()).containsEntry("ticket", "card-check.ticket");
        assertThat(made.step("draft").with()).containsEntry("ticket", "input.ticket");

        governor.permit("gpt-oss-20b", "shadow", "data protection");
        assertThatThrownBy(() -> governor.permit("gpt-oss-20b", "shadow", "you")).hasMessageContaining("data protection signed");
        assertThatThrownBy(() -> governor.permit("gpt-oss-20b", "anything", "you")).hasMessageContaining("isn't a use");
        assertThatThrownBy(() -> governor.permit("nobody", "shadow", "you")).hasMessageContaining("says nothing");
        assertThat(look(CLASSIFY).needs()).isNull();
        assertThat(look(CLASSIFY).proposal().evidence()).anySatisfy(e -> assertThat(e).contains("live tickets beside today's version", "costs about $"));

        // The data team's code is used here for the first time, so it is theirs to approve.
        assertThatThrownBy(() -> governor.approve(TRY, "you", null)).hasMessageContaining("for data to approve");
        governor.approve(TRY, "you", "data");

        // A card number the anonymiser missed goes to no model in the new recipe: a person gets the ticket.
        Support.Answered blocked = support.both(live.ticket("L-021"), 1).beside();
        assertThat(blocked.steps()).extracting(Support.StepAnswer::step).containsExactly("anonymise", "card-check");
        assertThat(blocked.decision()).isEqualTo("hand to a person");
        assertThat(blocked.stopped()).contains("card number").doesNotContain("4242");

        live.arrive();
        Finding trial = look(CLASSIFY);
        assertThat(trial.stage()).isEqualTo(Stage.ON_TRIAL);
        assertThat(trial.trial().compared()).isGreaterThanOrEqualTo(20);
        trial.trial().unread().forEach(t -> live.read(t, Live.Better.NEW, "you"));

        // What was signed for was a trial, not serving customers.
        assertThat(look(CLASSIFY).proposal()).isNull();
        assertThat(look(CLASSIFY).needs().use()).isEqualTo(Use.SERVE);
        governor.permit("gpt-oss-20b", "serve", "data protection");
        governor.approve(PUBLISH, "you", null);

        assertThat(look(CLASSIFY).stage()).isEqualTo(Stage.PUBLISHED);
        Support.Answered served = support.answer(tickets.ticket("T-0101").orElseThrow(), 1);
        assertThat(served.steps()).extracting(Support.StepAnswer::served).contains(CLASSIFY.toString());
        assertThat(served.decision()).isNotNull();

        // What comes next is planned around the step that serves now.
        assertThat(wants.recipeWith(EXTRACT).orElseThrow().recipe().steps()).extracting(Recipe.Step::planned).contains(CLASSIFY, EXTRACT);
        assertThat(governor.look()).filteredOn(f -> f.candidate().name().equals("policy")).allSatisfy(f -> assertThat(f.added()).isNull());
        assertThat(wants.look()).isNotEmpty();
    }

    @Test
    void theRecordingScriptSendsWhatTheDemoWould() throws IOException {
        Path env = Path.of(System.getProperty("agent.env"));
        assertThat(Files.readAllLines(env.resolve(AnonymiseTickets.FILE)))
                .as("run ./gradlew :agent-demo-app:anonymiseTickets").isEqualTo(AnonymiseTickets.lines(env));
    }
}

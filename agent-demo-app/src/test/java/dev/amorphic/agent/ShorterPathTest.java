package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.agent.Governor.Finding;
import dev.amorphic.agent.Governor.Stage;
import dev.amorphic.agent.steps.MadeUp;
import dev.amorphic.composer.Recipe;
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
 * One step that does the work of two, on a model that may be sent no customer's details. What it says is made up here: the same
 * as the two were recorded saying.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ShorterPathTest {

    static final Address READ = Address.parse("pkg:support/read@1.0?model=gpt-oss-20b");
    static final Address CLASSIFY = Address.parse("pkg:support/classify@1.0?model=gpt-oss-20b");
    static final Address EXTRACT = Address.parse("pkg:support/extract@1.0?model=gpt-oss-20b");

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
        MadeUp.readAsTwo(env, all, "classify-1.0-3020b1ea5465", "extract-1.0-e3bc1b069f42", "read-1.0-c06781476c7a");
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

    private Finding look(Address version) {
        return governor.look().stream().filter(f -> f.candidate().equals(version)).findFirst().orElseThrow();
    }

    @Test
    void onePromptTakesThePlaceOfTwoAndTheSafeguardsComeWithIt() {
        Finding found = look(READ);
        assertThat(found.judged().state()).isEqualTo(Candidates.State.READY);
        assertThat(found.judged().slices()).allSatisfy(s -> assertThat(s.lost()).isEmpty());
        assertThat(found.added().steps()).containsExactly("anonymise", "card-check", "read", "policy", "draft");
        assertThat(found.added().extra()).containsExactly("anonymise", "card-check");
        assertThat(found.added().left()).containsExactly("classify", "extract");
        assertThat(found.added().calls()).isEqualTo(new Governor.Calls(4, 3));

        Recipe made = wants.recipeWith(READ).orElseThrow().recipe();
        assertThat(made.step("read").with()).containsEntry("ticket", "card-check.ticket");
        assertThat(made.step("policy").with()).containsEntry("category", "read.category").containsEntry("facts", "read.facts");

        governor.permit("gpt-oss-20b", "shadow", "data protection");
        governor.permit("gpt-oss-20b", "serve", "data protection");
        // Classify moves to the smaller model first, so it is catalogued on two when nothing uses either any more.
        governor.approve("try-classify-1.0-gpt-oss-20b", "you", "data");
        live.arrive();
        look(CLASSIFY).trial().unread().forEach(t -> live.read(t, Live.Better.NEW, "you"));
        governor.approve("publish-classify-1.0-gpt-oss-20b", "you", null);

        assertThat(look(READ).added().extra()).isEmpty();
        assertThat(look(READ).proposal().evidence()).contains("It asks a model 3 times for each ticket, and the recipe that serves 4.");
        governor.approve("try-read-1.0", "you", null);
        assertThat(support.both(live.ticket("L-021"), 1).beside().steps()).extracting(Support.StepAnswer::step)
                .containsExactly("anonymise", "card-check");
        live.arrive();
        assertThat(look(READ).stage()).isEqualTo(Stage.ON_TRIAL);
        look(READ).trial().unread().forEach(t -> live.read(t, Live.Better.NEW, "you"));
        governor.approve("publish-read-1.0", "you", null);

        Support.Answered served = support.answer(tickets.ticket("T-0101").orElseThrow(), 1);
        assertThat(served.steps()).extracting(Support.StepAnswer::step).containsExactly("anonymise", "card-check", "read", "policy", "draft");
        assertThat(served.decision()).isNotNull();

        // Nothing is left for a new version of extract to replace, and a recipe with it would ask a model more often.
        Finding extract = look(EXTRACT);
        assertThat(extract.judged()).isNull();
        assertThat(extract.proposal()).isNull();
        assertThat(extract.reasons()).singleElement().asString().contains("no step it could replace");
        // The other steps' versions are still judged, in the shorter recipe.
        assertThat(governor.look()).filteredOn(f -> f.candidate().name().equals("policy")).isNotEmpty()
                .allSatisfy(f -> assertThat(f.judged()).isNotNull());
        assertThat(wants.look()).isNotEmpty();
    }
}

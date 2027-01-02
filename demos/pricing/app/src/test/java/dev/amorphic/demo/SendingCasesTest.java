package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.EvalRun;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The app sends what is running the test cases of each version of the specification, and the inventory says what it meets
 * (spec 05, section 54). Step 4: Java 1.1 runs inside the app, so nothing else has to be up.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"amorphic.addresses=../run/addresses/stage-4.yaml", "amorphic.cases.every=50ms"})
@DirtiesContext
@org.springframework.test.context.ContextConfiguration(initializers = LaterCatalogue.class)
class SendingCasesTest {

    static final String JAVA = "pkg:amorphic/pricing-calc@1.1?lang=java";

    static Path record;

    @DynamicPropertySource
    static void recordOfItsOwn(DynamicPropertyRegistry registry) throws Exception {
        record = Files.createTempDirectory("cases").resolve("eval-runs.jsonl");
        registry.add("amorphic.cases.record", record::toString);
    }

    @Autowired
    TestRestTemplate http;

    private JsonNode get(String path) throws Exception {
        return new ObjectMapper().readTree(http.getForObject(path, String.class));
    }

    @Test
    void java1_1IsShownToMeetBothVersionsAndNoneOfItIsEvidence() throws Exception {
        long end = System.nanoTime() + 20_000_000_000L;
        while (get("/inventory").path("shown").size() < 2 && System.nanoTime() < end) {
            Thread.sleep(50);
        }
        JsonNode shown = get("/inventory").path("shown");
        assertThat(shown).extracting(s -> s.path("spec").asText()).containsExactly("pkg:amorphic/pricing-calc@1.0",
                "pkg:amorphic/pricing-calc@1.1");
        assertThat(shown).extracting(s -> s.path("sent").asInt()).containsExactly(11, 12);
        assertThat(shown).allSatisfy(s -> {
            assertThat(s.path("version").asText()).isEqualTo(JAVA);
            assertThat(s.path("wrong")).isEmpty();
            assertThat(s.path("instance").asText()).isEqualTo("pkg:instance/pricing-calc-1.1?host=demo-app-dev");
        });
        assertThat(get("/eval-runs")).hasSize(2);
        assertThat(get("/evidence").path("served")).isEmpty();
        // Each is sent once, however often it looks.
        Thread.sleep(300);
        assertThat(Files.readAllLines(record)).hasSize(2);
    }

    /** A rebuilt app may have another module inside it, under the same name. */
    @Test
    void whatRanInsideTheAppBeforeItRestartedShowsItAgain(@TempDir Path dir) {
        Instant before = Instant.parse("2027-01-02T10:00:00Z");
        Address cases = Address.parse("pkg:evals/pricing-calc@1.0");
        List<EvalRun.Case> right = List.of(new EvalRun.Case("one", "small", EvalRun.Result.RIGHT));
        CaseRuns runs = new CaseRuns(dir.resolve("runs.jsonl"), before);
        runs.add(before, new EvalRun("pkg:instance/pricing-calc-1.1?host=demo-app-dev", Address.parse(JAVA), null, cases, right));
        runs.add(before, new EvalRun("pkg:instance/java-pricing-v1.1", Address.parse(JAVA), null, cases, right));
        assertThat(runs.current()).hasSize(2);

        assertThat(new CaseRuns(dir.resolve("runs.jsonl"), before.plusSeconds(60)).current()).singleElement()
                .satisfies(e -> assertThat(e.run().instance()).isEqualTo("pkg:instance/java-pricing-v1.1"));
    }
}

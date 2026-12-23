package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.amorphic.approval.FileDecisions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The shared governor plan, slice 2: decisions written before the shared shape read exactly as they were made. The
 * fixture is the tour's 28 decisions as this demo wrote them before, approvals, a stopped wait, sign-off, publishing,
 * correcting and retiring among them.
 */
class DecisionsBeforeTest {

    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @TempDir
    Path dir;

    private static List<String> before() throws Exception {
        return Files.readAllLines(Path.of(DecisionsBeforeTest.class.getResource("/governance/decisions-before-1.0.jsonl")
                .toURI()));
    }

    @Test
    void eachDecisionWrittenBeforeReadsAsItWasMade() throws Exception {
        for (String line : before()) {
            Governance.Decision made = JSON.readValue(line, Governance.Decision.class);

            assertThat(Governance.own(Governance.older(JSON.readTree(line)))).isEqualTo(made);
        }
    }

    @Test
    void aLogOfThemReadsWholeAndTakesNewDecisionsAfter() throws Exception {
        Path file = dir.resolve("decisions.jsonl");
        Files.write(file, before());
        List<Governance.Decision> expected = new ArrayList<>();
        for (String line : before()) {
            expected.add(JSON.readValue(line, Governance.Decision.class));
        }
        var log = new FileDecisions(file, Governance::older);
        var last = log.all().get(log.all().size() - 1);
        log.add(last);

        expected.add(expected.get(expected.size() - 1));
        assertThat(new FileDecisions(file, Governance::older).all().stream().map(Governance::own).toList())
                .isEqualTo(expected);
        assertThat(Files.readAllLines(file).get(28)).startsWith("{\"schema\":\"pkg:schema/decision@1.0\"");
    }
}

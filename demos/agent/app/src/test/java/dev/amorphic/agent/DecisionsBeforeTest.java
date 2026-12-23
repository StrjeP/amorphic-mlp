package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.approval.FileDecisions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The shared governor plan, slice 3: decisions written before the shared shape read exactly as they were made. The
 * fixture is the file that the tour's 14 decisions were kept in before: trials, publishings, a want, a step asked for and
 * permissions signed.
 */
class DecisionsBeforeTest {

    private static final ObjectMapper JSON = FileDecisions.json();

    @TempDir
    Path dir;

    @Test
    void aLogWrittenBeforeReadsWholeAndTakesNewDecisionsAfter() throws Exception {
        List<String> before = Files.readAllLines(
                Path.of(DecisionsBeforeTest.class.getResource("/governor/decisions-before-1.0.jsonl").toURI()));
        List<Governor.Decision> made = new ArrayList<>();
        for (String line : before) {
            made.add(JSON.readValue(line, Governor.Decision.class));
        }
        Path file = dir.resolve("decisions.jsonl");
        Files.write(file, before);
        var log = new FileDecisions(file, Governor::older);

        assertThat(log.all().stream().map(Governor::own).toList()).hasSize(14).isEqualTo(made);

        log.all().forEach(log::add);
        made.addAll(List.copyOf(made));
        assertThat(log.all().stream().map(Governor::own).toList()).isEqualTo(made);
        assertThat(Files.readAllLines(file).subList(14, 28)).allMatch(l -> l.startsWith("{\"schema\":\"pkg:schema/decision@1.0\""));
    }
}

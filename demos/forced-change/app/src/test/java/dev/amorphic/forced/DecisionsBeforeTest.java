package dev.amorphic.forced;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.approval.Decision;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.records.JsonLines;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Records written before the one decision log, by the tour on main with {@code --labels accept} (22 December 2026): the
 * builds' decisions in {@code decisions.jsonl} and the ways out chosen in {@code ways.jsonl}. Each still reads exactly as
 * it was written.
 */
class DecisionsBeforeTest {

    private static final Path BEFORE = Path.of("src/test/resources/before");

    @TempDir
    Path records;

    @Test
    void theBuildsDecisionsReadAsTheyWereWritten() throws Exception {
        Files.copy(BEFORE.resolve(DecisionLog.FILE), records.resolve(DecisionLog.FILE));
        List<String> lines = new JsonLines<>(records.resolve(DecisionLog.FILE), JsonNode.class).all().stream()
                .map(JsonNode::toString).toList();
        List<Trials.Decision> read = DecisionLog.own(DecisionLog.open(records), DecisionLog.BUILDS, Trials.Decision.class);
        List<String> written = read.stream().map(d -> {
            try {
                return FileDecisions.json().writeValueAsString(d);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }).toList();
        assertThat(written).containsExactlyElementsOf(lines);
        assertThat(DecisionLog.open(records).all()).extracting(Decision::how).contains(Decision.BY_HAND, Decision.MADE,
                Decision.DECLINED);
    }

    @Test
    void theWaysOutReadAsTheyWereWritten() throws Exception {
        Files.copy(BEFORE.resolve(DecisionLog.WAYS_BEFORE), records.resolve(DecisionLog.WAYS_BEFORE));
        assertThat(DecisionLog.before(records, DecisionLog.WAYS_BEFORE, WaysOut.Choice.class)).isNotEmpty()
                .allSatisfy(c -> assertThat(c.way()).isIn(DecisionLog.WAYS));
        assertThat(DecisionLog.before(records, "nothing.jsonl", WaysOut.Choice.class)).isEmpty();
        assertThat(records.resolve("nothing.jsonl")).doesNotExist();
    }
}

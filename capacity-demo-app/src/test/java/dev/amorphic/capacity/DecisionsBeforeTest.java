package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.approval.FileDecisions;
import dev.amorphic.approval.InAdvance;
import dev.amorphic.records.JsonLines;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Records written before the one decision log, by the memory tour on main (21 December 2026): the room decisions in
 * {@code decisions.jsonl}, the program's in {@code program-decisions.jsonl} and the approvals in advance in
 * {@code standing.jsonl}. Each still reads exactly as it was written, and new decisions go after them.
 */
class DecisionsBeforeTest {

    private static final Path BEFORE = Path.of("src/test/resources/before");

    @TempDir
    Path records;

    @Test
    void roomDecisionsReadAsTheyWereWritten() throws Exception {
        Files.copy(BEFORE.resolve(DecisionLog.FILE), records.resolve(DecisionLog.FILE));
        List<JsonNode> lines = new JsonLines<>(records.resolve(DecisionLog.FILE), JsonNode.class).all();
        List<dev.amorphic.approval.Decision> read = DecisionLog.open(records).all();
        assertThat(read.size()).isEqualTo(lines.size());
        boolean allRoom = read.stream().allMatch(DecisionLog::room);
        assertThat(allRoom).isTrue();
        for (int i = 0; i < lines.size(); i++) {
            Proposals.Decision own = DecisionLog.own(read.get(i), Proposals.Decision.class);
            assertThat(FileDecisions.json().writeValueAsString(own)).as("line " + (i + 1)).isEqualTo(lines.get(i).toString());
        }
    }

    @Test
    void programDecisionsAndApprovalsInAdvanceReadAsTheyWereWritten() throws Exception {
        for (String f : List.of(DecisionLog.PROGRAMS_BEFORE, DecisionLog.STANDING_BEFORE)) {
            Files.copy(BEFORE.resolve(f), records.resolve(f));
        }
        List<JsonNode> programs = new JsonLines<>(records.resolve(DecisionLog.PROGRAMS_BEFORE), JsonNode.class).all();
        assertThat(DecisionLog.before(records, DecisionLog.PROGRAMS_BEFORE, Programs.Decision.class))
                .extracting(d -> FileDecisions.json().writeValueAsString(d)).containsExactlyElementsOf(programs.stream().map(JsonNode::toString).toList());

        List<Standing.Given> given = DecisionLog.before(records, DecisionLog.STANDING_BEFORE, Standing.Given.class);
        assertThat(given).isNotEmpty();
        assertThat(given).allSatisfy(g -> assertThat(Standing.own(InAdvance.given(InAdvance.decision(Standing.shared(g), null))))
                .isEqualTo(g));
        assertThat(DecisionLog.before(records, "nothing.jsonl", Standing.Given.class)).isEmpty();
        assertThat(records.resolve("nothing.jsonl")).doesNotExist();
    }
}

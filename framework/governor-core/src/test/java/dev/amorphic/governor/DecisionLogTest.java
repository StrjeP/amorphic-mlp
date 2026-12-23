package dev.amorphic.governor;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The governor's decisions, written in the shared shape and read back exactly as they were made. */
class DecisionLogTest {

    @TempDir
    Path dir;

    private static final Decision BY_HAND = Decision.byHand(Instant.parse("2026-12-21T09:00:00Z"), "you",
            "stage-1.yaml", 3, "routes: {}");
    private static final Decision APPROVED = new Decision(Instant.parse("2026-12-21T09:05:00Z"), "you", "approved",
            "table", "p-1", "shadow-newest", "greeter 2.0 is catalogued", "100 matching calls", List.of("i-1"), 4L,
            "routes: {}", null, null, null);
    private static final Decision CATALOGUE = new Decision(Instant.parse("2026-12-21T09:06:00Z"), "you", "approved",
            "catalogue", "p-2", "publish", "it matched", "20 matching reports", List.of(), null, null,
            "pkg:catalogue/published", "38", null);

    @Test
    void decisionsReadBackAsTheyWereMade() {
        var log = new DecisionLog(dir.resolve("decisions.jsonl"));
        log.record(BY_HAND);
        log.record(APPROVED);
        log.record(CATALOGUE);

        assertThat(new DecisionLog(dir.resolve("decisions.jsonl")).read()).containsExactly(BY_HAND, APPROVED, CATALOGUE);
    }

    @Test
    void eachIsWrittenInTheSharedShapeWithItsOwnRecordInItsDetails() throws Exception {
        new DecisionLog(dir.resolve("decisions.jsonl")).record(APPROVED);

        assertThat(Files.readString(dir.resolve("decisions.jsonl"))).isEqualTo("{\"schema\":\"pkg:schema/decision@1.0\","
                + "\"at\":\"2026-12-21T09:05:00Z\",\"by\":\"you\",\"how\":\"made\",\"proposal\":\"p-1\","
                + "\"kind\":\"shadow-newest\",\"why\":\"greeter 2.0 is catalogued\",\"evidence\":[\"100 matching calls\"],"
                + "\"changes\":[\"table generation 4\"],\"details\":{\"at\":\"2026-12-21T09:05:00Z\",\"by\":\"you\","
                + "\"how\":\"approved\",\"change\":\"table\",\"proposal\":\"p-1\",\"rule\":\"shadow-newest\","
                + "\"why\":\"greeter 2.0 is catalogued\",\"evidence\":\"100 matching calls\",\"seen\":[\"i-1\"],"
                + "\"generation\":4,\"table\":\"routes: {}\"}}\n");
    }

    @Test
    void linesWrittenBeforeStillRead() throws Exception {
        Path file = dir.resolve("decisions.jsonl");
        Files.writeString(file, "{\"at\":\"2026-12-21T09:00:00Z\",\"by\":\"you\",\"how\":\"by hand\",\"change\":\"table\","
                + "\"why\":\"stage-1.yaml\",\"generation\":3,\"table\":\"routes: {}\"}\n");
        var log = new DecisionLog(file);
        log.record(APPROVED);

        assertThat(log.read()).containsExactly(BY_HAND, APPROVED);
    }

    /** The catalogue's change number was written as {@code catalogueVersion} until 22 December 2026. */
    @Test
    void aChangeNumberWrittenUnderItsOldNameStillReads() throws Exception {
        Path file = dir.resolve("decisions.jsonl");
        new DecisionLog(file).record(CATALOGUE);
        String now = Files.readString(file);
        assertThat(now).contains("\"catalogueChangeNumber\":\"38\"");
        Files.writeString(file, now.replace("catalogueChangeNumber", "catalogueVersion"));

        assertThat(new DecisionLog(file).read()).containsExactly(CATALOGUE);
    }
}

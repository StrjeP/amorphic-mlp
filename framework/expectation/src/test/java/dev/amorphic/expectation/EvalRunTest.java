package dev.amorphic.expectation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EvalRunTest {

    private static final Address GREETER = Address.parse("pkg:hello/greeter@1.0");
    private static final Address GREETINGS = Address.parse("pkg:evals/greetings@1.0");

    @Test
    void aRunKeptBeforeInstancesHadAddressesNamesTheSameInstance() throws Exception {
        String before = """
                {"instance":"greeter-1.0-abc","realises":"pkg:hello/greeter@1.0","eval-set":"pkg:evals/greetings@1.0",
                 "beside":["farewell-1.0-def"],"cases":[{"id":"G-1","slice":"morning","result":"right"}]}""";
        EvalRun run = EvalRun.read(new ObjectMapper().readTree(before));

        assertThat(run.instance()).isEqualTo("pkg:instance/greeter-1.0-abc");
        assertThat(run.beside()).containsExactly("pkg:instance/farewell-1.0-def");
        assertThat(run).isEqualTo(new EvalRun("pkg:instance/greeter-1.0-abc", GREETER,
                Set.of("pkg:instance/farewell-1.0-def"), GREETINGS, run.cases()));
    }

    @Test
    void aRecipeAnsweringAsAWholeKeepsItsOwnName() {
        assertThat(EvalRun.who("pkg:plan/greet?hash=abc")).isEqualTo("pkg:plan/greet?hash=abc");
        assertThat(EvalRun.who("the recipe with greeter@1.1")).isEqualTo("the recipe with greeter@1.1");
        assertThat(EvalRun.who("front-desk/greeter-1.0")).isEqualTo("pkg:instance/greeter-1.0?host=front-desk");
    }

    @Test
    void theLatestRunIsFoundByEitherName(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("eval-runs.jsonl");
        Files.writeString(file, """
                {"at":"2026-12-01T10:00:00Z","instance":"greeter-1.0-abc","realises":"pkg:hello/greeter@1.0",\
                "eval-set":"pkg:evals/greetings@1.0","cases":[{"id":"G-1","slice":"morning","result":"right"}]}
                """);
        EvalRunLog log = new EvalRunLog(file);

        assertThat(log.latest("greeter-1.0-abc")).isPresent();
        assertThat(log.latest("pkg:instance/greeter-1.0-abc")).isPresent();
        // The same run, kept again now, is not kept twice.
        log.keep(Instant.parse("2026-12-20T10:00:00Z"), new EvalRun("pkg:instance/greeter-1.0-abc", GREETER, Set.of(), GREETINGS,
                List.of(new EvalRun.Case("G-1", "morning", EvalRun.Result.RIGHT))));
        assertThat(log.entries()).hasSize(1);
    }
}

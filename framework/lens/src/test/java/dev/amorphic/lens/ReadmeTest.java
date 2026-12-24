package dev.amorphic.lens;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.approval.Approvals.Answer;
import dev.amorphic.approval.Decisions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the examples in README.md true. */
class ReadmeTest {

    @TempDir
    Path dir;

    private String look(Lenses lenses, String viewer, String purpose) {
        return "%-14s %-16s %s".formatted(viewer, purpose, Ana.said(lenses.look(viewer, Ana.ANA, purpose)));
    }

    private static void onThePage(String said) throws IOException {
        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + said + "\n```");
    }

    @Test
    void thePageShowsWhatEachPersonSees() throws IOException {
        Lenses lenses = Ana.agreed(Ana.ana(), dir.resolve("looks.jsonl"));
        onThePage(String.join("\n", List.of(
                look(lenses, "Dr Shah", "treat"),
                look(lenses, "Joe", "check-awake"),
                look(lenses, "Joe", "give-medicine"),
                look(lenses, "Bridge Garage", "mend-car"),
                look(lenses, "Tom", "keep-in-touch"),
                look(lenses, "Tom", "advise-on-money"),
                look(lenses, "Tom", "treat"))));
    }

    @Test
    void thePageShowsWhatHappensWhenNothingIsWrittenDown() throws IOException {
        onThePage("allergies not written down:   " + Ana.said(Ana.agreed(Ana.with("allergies", null),
                dir.resolve("a.jsonl")).look("Joe", Ana.ANA, "give-medicine"))
                + "\nasked, and there are none:    " + Ana.said(Ana.agreed(Ana.with("allergies", "{ list: [] }"),
                dir.resolve("b.jsonl")).look("Joe", Ana.ANA, "give-medicine")));
    }

    @Test
    void thePageShowsTheLens() throws IOException {
        assertThat(Files.readString(Path.of("README.md"))).contains("```yaml\n" + Ana.text("give-medicine") + "```");
    }

    @Test
    void thePageShowsWhoHasToAgree() throws IOException {
        Lenses lenses = Ana.lenses(Ana.ana(), Decisions.inMemory(), dir.resolve("looks.jsonl"));
        StringBuilder said = new StringBuilder();
        for (Answer answer : Ana.agree(lenses, "give-medicine")) {
            said.append(switch (answer) {
                case Answer.Waiting w -> "Priya, for ward records:   agreed, and still waiting for " + String.join(" and ", w.left());
                case Answer.Complete c -> "\nAna, for herself:          agreed, so it can be used";
                default -> throw new AssertionError(answer);
            });
        }
        onThePage(said.toString());
    }
}

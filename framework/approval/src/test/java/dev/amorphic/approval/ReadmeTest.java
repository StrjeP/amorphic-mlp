package dev.amorphic.approval;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the example in README.md true: the new menu is approved here, and the page shows what each person was told. */
class ReadmeTest {

    static final Proposal MENU = new Proposal("menu-2.0", "publish", Address.parse("pkg:kitchen/menu@2.0"),
            "Every dish was tasted and liked.", List.of("12 of 12 tastings liked"),
            Approvers.every(List.of(new Approvers.Owner("chef", List.of("mains")), new Approvers.Owner("pastry", List.of("puddings")))),
            List.of(), null, true);

    @TempDir
    Path dir;

    Approvals approvals;

    String approve(String by, String as) {
        return switch (approvals.approve("menu-2.0", List.of(MENU), by, as, null)) {
            case Approvals.Answer.Refused r -> "refused: " + r.why();
            case Approvals.Answer.Waiting w -> "recorded, and still waiting for " + String.join(" and ", w.left());
            case Approvals.Answer.Complete c -> "recorded, and everybody needed has agreed";
            case Approvals.Answer.Declined d -> throw new AssertionError("nobody declined");
        };
    }

    @Test
    void thePageShowsWhatEachPersonWasTold() throws IOException {
        Path file = dir.resolve("decisions.jsonl");
        approvals = new Approvals(new FileDecisions(file), Clock.systemUTC(), null);

        String told = String.join("\n",
                "Sam, as chef:      " + approve("Sam", "chef"),
                "Lee, as waiter:    " + approve("Lee", "waiter"),
                "Kim, as pastry:    " + approve("Kim", "pastry"),
                "",
                "read back from the file:");
        for (Decision d : new FileDecisions(file).all()) {
            told += "\n    " + d.by() + " (" + d.as() + ") " + d.how() + " " + d.proposal() + ", shown: " + d.evidence().getFirst();
        }

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + told + "\n```");
    }
}

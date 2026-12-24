package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.approval.Approvals;
import dev.amorphic.concierge.Accept;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps README.md true: the head waiter asks, two people answer, and the page shows what each is told. */
class ReadmeTest {

    @TempDir
    Path dir;

    private static String page() throws IOException {
        return Files.readString(Path.of("README.md"));
    }

    @Test
    void thePageShowsANoThatSaysWhatIsPossibleAndThenAProposal() throws IOException {
        Kitchen kitchen = Kitchen.usual(dir);
        assertThat(page()).contains("```text\n" + Listing.of(kitchen.asks(Accept.RUNNING)) + "\n```")
                .contains("```text\n" + Listing.of(kitchen.asks(Accept.NEW)) + "\n```");
    }

    @Test
    void thePageShowsWhoCanAgree() throws IOException {
        Kitchen kitchen = Kitchen.usual(dir);
        kitchen.asks(Accept.NEW);
        String said = agrees(kitchen, "the system, as larder-team:", "governor", "larder-team")
                + agrees(kitchen, "Ana, as head-waiter:       ", "Ana", "head-waiter")
                + agrees(kitchen, "Ana, as larder-team:       ", "Ana", "larder-team")
                + agrees(kitchen, "Kim, as larder-team:       ", "Kim", "larder-team")
                + "\nthe head waiter asks again, and accepts known:\n" + Listing.of(kitchen.asks(Accept.KNOWN));
        assertThat(page()).contains("```text\n" + said + "\n```");
    }

    private static String agrees(Kitchen kitchen, String who, String by, String as) {
        return who + " " + switch (kitchen.making().approve(Kitchen.PROPOSED, by, as)) {
            case Approvals.Answer.Refused r -> "refused: " + r.why();
            case Approvals.Answer.Waiting w -> "recorded, and still waiting for " + String.join(" and ", w.left());
            case Approvals.Answer.Complete c -> "recorded, and " + c.recorded().changes().getFirst() + " adds " + c.proposal().subject();
            case Approvals.Answer.Declined d -> throw new AssertionError(d);
        } + "\n";
    }
}

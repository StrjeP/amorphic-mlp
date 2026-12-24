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

    /** The port is any that was free, so the page has one that never changes. */
    private static String said(String words, Made... made) {
        for (int i = 0; i < made.length; i++) {
            words = words.replace(made[i].where(), "http://localhost:809" + (i + 1));
        }
        return words;
    }

    @Test
    void thePageShowsItStartedAndFound() throws Exception {
        Kitchen kitchen = Kitchen.usual(dir);
        try {
            kitchen.approved();
            Running.Started started = (Running.Started) kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter",
                    kitchen.stock(), 0);
            String answer = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
                    java.net.URI.create(started.made().where() + "/larder?shelf=top")).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString()).body();
            assertThat(page()).contains("```text\n" + said(Listing.of(started) + "\n\nthe chef asks for the larder over REST:\n"
                    + Listing.of(kitchen.making().ask(Kitchen.over("rest", "chef", Accept.RUNNING), LOOK))
                    + "\n\nGET " + started.made().where() + "/larder?shelf=top\n" + answer, started.made()) + "\n```");
        } finally {
            kitchen.close();
        }
    }

    @Test
    void thePageShowsWhatIsOutOfDateReplaced() throws IOException {
        Kitchen kitchen = Kitchen.usual(dir);
        try {
            kitchen.approved();
            Made old = ((Running.Started) kitchen.running().start(Kitchen.LARDER_OVER_REST, "Ana", "head-waiter", kitchen.stock(), 0)).made();
            kitchen.write(Kitchen.CORRECTED);
            String before = Listing.of(kitchen.running().outOfDate(LOOK).getFirst());
            Making.Again again = kitchen.running().again(LOOK).values().iterator().next();
            kitchen.agreed(again.proposed().proposal().id());
            Running.Started started = (Running.Started) kitchen.running().start(again.proposed().proposal().subject(), "Ana",
                    "head-waiter", kitchen.stock(), 0);
            assertThat(page()).contains("```text\n" + said("out of date: " + before + "\n\n" + Listing.of(started), old, started.made())
                    + "\n```");
        } finally {
            kitchen.close();
        }
    }

    private static final java.time.Duration LOOK = java.time.Duration.ofSeconds(5);

    private static String agrees(Kitchen kitchen, String who, String by, String as) {
        return who + " " + switch (kitchen.making().approve(Kitchen.PROPOSED, by, as)) {
            case Approvals.Answer.Refused r -> "refused: " + r.why();
            case Approvals.Answer.Waiting w -> "recorded, and still waiting for " + String.join(" and ", w.left());
            case Approvals.Answer.Complete c -> "recorded, and " + c.recorded().changes().getFirst() + " adds " + c.proposal().subject();
            case Approvals.Answer.Declined d -> throw new AssertionError(d);
        } + "\n";
    }
}

package dev.amorphic.front;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.node.ArrayNode;
import dev.amorphic.access.Handler;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.front.larder.Larder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps README.md true: the modules on the page are asked, and must give the answers the page shows. */
class ReadmeTest {

    @TempDir
    Path dir;

    @Test
    void thePageShowsWhatIsReallyAnswered() throws IOException {
        Handler larder = Kitchen.larder(dir);
        StringBuilder shown = new StringBuilder();
        try (RestFront front = RestFront.start(larder, Kitchen.SHELF, "/larder", Kitchen.HERE);
                RestFront scales = RestFront.start(Kitchen.scales(), Kitchen.THINGS, "/scales", Kitchen.HERE)) {
            for (String query : new String[] {"?shelf=top", "?shelf=cellar"}) {
                shown.append("GET /larder").append(query).append("\n    ").append(Kitchen.get(front.url() + query)).append("\n");
            }
            String things = "{\"things\":[{\"name\":\"flour\",\"grams\":500},{\"name\":\"butter\",\"grams\":62.5}]}";
            shown.append("POST /scales ").append(things).append("\n    ").append(Kitchen.post(scales.url(), things));
        }
        assertThat(page()).contains("```text\n" + shown + "\n```");
    }

    @Test
    void thePageShowsAGoodFrontAndABadOne() throws IOException {
        Handler larder = Kitchen.larder(dir);
        Handler forgetful = request -> {
            Envelope reply = larder.handle(request);
            if (reply.primary().body().path("has") instanceof ArrayNode has && has.size() > 1) {
                has.remove(has.size() - 1);
            }
            return reply;
        };
        assertThat(page()).contains("```text\na good one: " + checked(larder) + "\na bad one:  " + checked(forgetful) + "\n```");
    }

    @Test
    void thePagesQuestionsAreTheLardersOwn() throws IOException {
        String page = page();
        String yaml = page.substring(page.indexOf("```yaml\n") + 8);
        assertThat(Questions.beside(Larder.class).questions())
                .containsAll(Questions.read(yaml.substring(0, yaml.indexOf("```"))).questions());
    }

    private String checked(Handler answers) throws IOException {
        try (RestFront front = RestFront.start(answers, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            return FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF, front.url(), Questions.beside(Larder.class)).inWords();
        }
    }

    private static String page() throws IOException {
        return Files.readString(Path.of("README.md"));
    }
}

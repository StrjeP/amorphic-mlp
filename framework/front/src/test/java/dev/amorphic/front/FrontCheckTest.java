package dev.amorphic.front;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import dev.amorphic.access.Handler;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.front.larder.Larder;
import dev.amorphic.front.scales.Scales;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A front has to give the module's own answers, and one that doesn't is caught. */
class FrontCheckTest {

    static final Questions LARDER = Questions.beside(Larder.class);

    @TempDir
    Path dir;

    private FrontCheck.Result larderBehind(Handler answersOverRest) throws IOException {
        try (RestFront front = RestFront.start(answersOverRest, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            return FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF, front.url(), LARDER);
        }
    }

    /** A larder whose answers are changed on the way out. */
    private Handler changed(UnaryOperator<Envelope> change) throws IOException {
        Handler larder = Kitchen.larder(dir);
        return request -> change.apply(larder.handle(request));
    }

    /** Something that says {@code body} with {@code status}, whatever it is asked. */
    private FrontCheck.Result larderBehind(int status, String body) throws IOException {
        HttpServer server = HttpServer.create(Kitchen.HERE, 0);
        server.createContext("/", call -> {
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            call.sendResponseHeaders(status, b.length);
            call.getResponseBody().write(b);
            call.close();
        });
        server.start();
        try {
            return FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF,
                    URI.create("http://localhost:" + server.getAddress().getPort() + "/larder"), LARDER);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void theLarderGivesTheSameAnswersBothWays() throws IOException {
        FrontCheck.Result result = larderBehind(Kitchen.larder(dir));

        assertThat(result.passed()).isTrue();
        assertThat(result.inWords()).isEqualTo("6 of 6 the same");
    }

    @Test
    void soDoesAModuleThatNeedsAList() {
        try (RestFront front = RestFront.start(Kitchen.scales(), Kitchen.THINGS, "/scales", Kitchen.HERE)) {
            FrontCheck.Result result = FrontCheck.run(Kitchen.scales(), Kitchen.THINGS, front.url(),
                    Questions.beside(Scales.class));

            assertThat(result.passed()).isTrue();
            assertThat(result.inWords()).isEqualTo("4 of 4 the same");
        }
    }

    @Test
    void aFrontThatLosesSomethingIsCaught() throws IOException {
        FrontCheck.Result result = larderBehind(changed(reply -> {
            if (reply.primary().body().path("has") instanceof ArrayNode has && !has.isEmpty()) {
                has.remove(has.size() - 1);
            }
            return reply;
        }));

        assertThat(result.passed()).isFalse();
        assertThat(result.differences()).hasSize(2);
        assertThat(result.inWords()).startsWith("""
                4 of 6 the same
                    asked {"shelf":"top"}
                        directly:   answered {"shelf":"top","has":["flour","jam"]}
                        through it: answered {"shelf":"top","has":["flour"]}""");
    }

    @Test
    void aFrontThatHidesARefusalOrChangesTheReasonIsCaught() throws IOException {
        FrontCheck.Result hidden = larderBehind(changed(reply -> reply.isError()
                ? new Envelope(reply.id(), reply.purpose(), java.util.Map.of("primary", new Aspect(Kitchen.SHELF.request(),
                        reply.primary().body()), "causation", reply.aspects().get("causation"))) : reply));
        assertThat(hidden.differences()).hasSize(3).allMatch(d -> d.directly().startsWith("refused: ")
                && d.through().startsWith("answered {\"error\""));

        FrontCheck.Result reworded = larderBehind(changed(reply -> reply.isError()
                ? reply.with("primary", Envelope.errorAspect("no")) : reply));
        assertThat(reworded.differences()).hasSize(3).allMatch(d -> d.through().equals("refused: no"));
    }

    @Test
    void aFrontThatBreaksOrIsntThereIsCaught() throws IOException {
        assertThat(larderBehind(r -> null).differences()).hasSize(6)
                .allMatch(d -> d.through().equals("said 500 {\"error\":\"it broke, and couldn't answer\"}"));
        assertThat(larderBehind(404, "{\"error\":\"say which shelf\"}").differences()).hasSize(6);
        assertThat(larderBehind(404, "{\"shelf\":\"top\",\"has\":[\"flour\",\"jam\"]}").differences()).hasSize(6);
        assertThat(larderBehind(400, "{\"why\":\"say which shelf\"}").differences()).hasSize(6)
                .allMatch(d -> d.through().startsWith("said 400 "));
        assertThat(larderBehind(200, "<p>jam</p>").differences()).hasSize(6).allMatch(d -> d.through().equals("said 200 <p>jam</p>"));
        assertThat(FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF, URI.create("http://localhost:1/larder"), LARDER).differences())
                .hasSize(6).allMatch(d -> d.through().startsWith("couldn't be reached at http://localhost:1/larder"));
    }

    /** The answers may match, and still not be what the module's owner said. */
    @Test
    void aModuleThatDoesntDoWhatItsOwnerSaidDoesntPass() throws IOException {
        Questions wrong = Questions.read("""
                questions:
                  - ask: { shelf: cellar }
                  - ask: { shelf: top }
                    refused: true
                """);
        try (RestFront front = RestFront.start(Kitchen.larder(dir), Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            FrontCheck.Result result = FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF, front.url(), wrong);

            assertThat(result.passed()).isFalse();
            assertThat(result.inWords()).isEqualTo("""
                    2 of 2 the same
                        the module should have answered {"shelf":"cellar"}, and it refused: there is no shelf called cellar
                        the module should have refused {"shelf":"top"}, and it answered {"shelf":"top","has":["flour","jam"]}""");
        }
        Handler broken = r -> {
            throw new IllegalStateException("no list");
        };
        try (RestFront front = RestFront.start(broken, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            FrontCheck.Result result = FrontCheck.run(broken, Kitchen.SHELF, front.url(), LARDER);
            assertThat(result.passed()).isFalse();
            assertThat(result.surprises()).hasSize(6).allMatch(s -> s.endsWith("and it broke: java.lang.IllegalStateException: no list"));
        }
    }

    @Test
    void whatTheCallerIsntToldIsSaid() throws IOException {
        Handler signed = changed(reply -> reply.with("quality", new Aspect(Kitchen.SHELF.request(), Envelope.body())));
        try (RestFront front = RestFront.start(signed, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            FrontCheck.Result result = FrontCheck.run(signed, Kitchen.SHELF, front.url(), LARDER);

            assertThat(result.passed()).isTrue();
            assertThat(result.inWords()).isEqualTo("6 of 6 the same\n    the caller isn't told the module's quality");
        }
    }

    /** Java has several kinds of number, and JSON has one. What matters is what is said. */
    @Test
    void anAnswerIsComparedAsItIsSaid() throws IOException {
        Handler counts = changed(reply -> {
            if (!reply.isError()) {
                ((ObjectNode) reply.primary().body()).put("jars", 3L).put("full", new java.math.BigDecimal("0.50"));
            }
            return reply;
        });
        try (RestFront front = RestFront.start(counts, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            assertThat(FrontCheck.run(counts, Kitchen.SHELF, front.url(), LARDER).differences()).isEmpty();
        }
    }

    @Test
    void aModuleThatChangesWhatItWasSentDoesntChangeTheQuestion() throws IOException {
        Handler larder = Kitchen.larder(dir);
        Handler untidy = request -> {
            Envelope reply = larder.handle(request);
            ((ObjectNode) request.primary().body()).put("shelf", "somewhere else");
            return reply;
        };
        try (RestFront front = RestFront.start(untidy, Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            assertThat(FrontCheck.run(untidy, Kitchen.SHELF, front.url(), LARDER).passed()).isTrue();
        }
    }

    @Test
    void theQuestionsHaveToBeWorthAsking() {
        String both = "a module's questions need at least one that it answers, and one that it refuses";
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: { shelf: top } }]")).hasMessage(both);
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: { shelf: top }, refused: true }]")).hasMessage(both);
        assertThatThrownBy(() -> Questions.read("questions: []")).hasMessage(both);
        assertThatThrownBy(() -> Questions.read("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: { shelf: top } }, { ask: { shelf: top }, refused: true }]"))
                .hasMessage("the question {\"shelf\":\"top\"} is there twice");
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: ~ }, { ask: { shelf: top }, refused: true }]"))
                .hasMessage("one of a module's questions doesn't say what to ask");
        assertThatThrownBy(() -> Questions.read("questions: [{ refused: true }]")).hasMessageStartingWith("the questions can't be read");
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: {}, refuse: true }]"))
                .hasMessageStartingWith("the questions can't be read");
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: { shelf: top, shelf: low } }, { ask: {}, refused: true }]"))
                .hasMessageContaining("Duplicate field 'shelf'");
        assertThatThrownBy(() -> Questions.read("questions: [{ ask: { shelf: top } }, { ask: {}, refused: true }]\n---\nmore: yes"))
                .hasMessageStartingWith("the questions can't be read");
        assertThatThrownBy(() -> Questions.beside(FrontCheckTest.class)).hasMessage("dev.amorphic.front.FrontCheckTest has no"
                + " questions.yaml beside it, so nothing can be tested in front of it");
    }

    static final String ASKS = "questions: [{ ask: { shelf: top } }, { ask: {}, refused: true }]\n";

    @Test
    void theOwnerKeepsSamplesOfWhatTheModuleHasToBeGiven() throws IOException {
        Questions with = Questions.beside(dev.amorphic.front.samples.Jars.class);

        java.util.Map<String, String> given = with.settings(dir);
        assertThat(given).containsOnlyKeys("shelves", "stock").containsEntry("shelves", "3");
        assertThat(Path.of(given.get("stock"))).isEqualTo(dir.resolve("stock.json")).content().isEqualTo("{ \"top\": [\"jam\"] }\n");
        assertThat(LARDER.settings(dir)).isEmpty();
    }

    @Test
    void aSampleIsSomeTextOrAFileBesideTheQuestions() {
        assertThat(Questions.read(ASKS + "settings: { shelves: \"3\" }").settings().get("shelves").value()).isEqualTo("3");
        for (String odd : new String[] {"3", "[top]", "{}", "{ file: 3 }", "{ file: a.json, or: b.json }", "{ path: a.json }"}) {
            assertThatThrownBy(() -> Questions.read(ASKS + "settings: { stock: " + odd + " }"))
                    .hasMessageStartingWith("the sample stock is ").hasMessageEndingWith("or { file: its name }");
        }
        for (String away : new String[] {"../stock.json", "/etc/passwd", "a/b.json", "..", ".hidden"}) {
            assertThatThrownBy(() -> Questions.read(ASKS + "settings: { stock: { file: " + away + " } }"))
                    .hasMessage("the sample stock is in '" + away + "', which isn't the name of a file beside the questions");
        }
        assertThatThrownBy(() -> Questions.read(ASKS + "settings: { stock: { file: gone.json } }"))
                .hasMessage("the sample stock is in gone.json, and there is no such file beside the questions");
    }

    /** YAML reads 3 as a number, and in a web address it would become text, so the two wouldn't be asked the same. */
    @Test
    void aQuestionThatCantBeAskedBothWaysIsRefused() throws IOException {
        Questions number = Questions.read("questions: [{ ask: { shelf: 3 } }, { ask: { shelf: cellar }, refused: true }]");

        try (RestFront front = RestFront.start(Kitchen.larder(dir), Kitchen.SHELF, "/larder", Kitchen.HERE)) {
            assertThatThrownBy(() -> FrontCheck.run(Kitchen.larder(dir), Kitchen.SHELF, front.url(), number))
                    .hasMessage("a question asks for shelf 3, which isn't text, as pkg:schema/larder-request@1.0 says it is"
                            + " (does it need quotes?)");
        }
    }
}

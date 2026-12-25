package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.amorphic.addressing.Address;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventoryHttp;
import dev.amorphic.inventory.Json;
import dev.amorphic.inventory.RemoteInventory;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The head waiter uses the command, with the kitchen's own catalogue and records. */
class MainTest {

    private static final String RECIPE = "pkg:recipe/larder-over-rest@1.0";

    @TempDir
    Path dir;
    Kitchen kitchen;
    HttpServer inventory;

    /** The inventory is asked across the network, as it would be. */
    @BeforeEach
    void open() throws IOException {
        kitchen = Kitchen.usual(dir);
        inventory = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        inventory.createContext(InventoryHttp.NOTICES, x -> {
            InventoryHttp.Reply r = InventoryHttp.tell(kitchen.inventory,
                    new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), Duration.ofSeconds(3));
            answer(x, r.status(), Json.MAPPER.writeValueAsBytes(r.body()));
        });
        inventory.createContext("/inventory", x -> answer(x, 200, Json.MAPPER.writeValueAsBytes(
                ((Inventory.Observed) kitchen.inventory.observe(Duration.ofSeconds(3))).snapshot())));
        inventory.start();
        String files = Kitchen.FILES.stream().map(f -> "\"" + f + "\"").collect(Collectors.joining(", ", "[", "]"));
        Files.writeString(dir.resolve("making.yaml"), """
                catalogue: catalogue.yaml
                address: pkg:catalogue/kitchen
                inventory: http://localhost:%d
                records: .
                runs:
                  pkg:kitchen/rest-layer@1.0?lang=java: { files: %s, main: dev.amorphic.front.Serve }
                  pkg:kitchen/rest-layer@1.1?lang=java: { files: %s, main: dev.amorphic.front.Serve }
                  pkg:kitchen/larder@1.0?lang=java: { files: %s }
                """.formatted(inventory.getAddress().getPort(), files, files, files));
        Files.writeString(dir.resolve("larder.yaml"), "stock: " + kitchen.stock().get("stock"));
    }

    @AfterEach
    void close() {
        kitchen.close();
        inventory.stop(0);
    }

    private static void answer(HttpExchange x, int status, byte[] body) throws IOException {
        try (x) {
            x.sendResponseHeaders(status, body.length);
            x.getResponseBody().write(body);
        }
    }

    private String run(int expected, String... args) {
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        int came = new Main(RemoteInventory::new, Kitchen.CLOCK, new PrintStream(said, true, StandardCharsets.UTF_8)).run(args);
        String out = said.toString(StandardCharsets.UTF_8).stripTrailing();
        assertThat(came).as(out).isEqualTo(expected);
        return out;
    }

    private String[] with(String... args) {
        return java.util.stream.Stream.concat(java.util.Arrays.stream(args),
                java.util.stream.Stream.of("--where", dir.resolve("making.yaml").toString())).toArray(String[]::new);
    }

    private String[] start() {
        return with("start", RECIPE, "--by", "Ana", "--as", "head-waiter", "--settings", dir.resolve("larder.yaml").toString());
    }

    @Test
    void itIsStartedListedAndStopped() throws IOException {
        assertThat(run(0, with("list"))).isEqualTo("nothing was started here, or it was all stopped");
        assertThat(run(1, start())).startsWith("refused: " + RECIPE + " hasn't been approved here");
        kitchen.approved();

        assertThat(run(0, start())).startsWith("started: pkg:instance/larder-over-rest-1.0-1\n    made from " + RECIPE
                + ", for head-waiter\n    at http://localhost:");
        assertThat(kitchen.asks(dev.amorphic.concierge.Accept.RUNNING)).isInstanceOf(Reply.Use.class);
        assertThat(run(0, with("list"))).startsWith("pkg:instance/larder-over-rest-1.0-1\n").doesNotContain("newer", "stopped");

        kitchen.write(Kitchen.CORRECTED);
        assertThat(run(0, with("list"))).endsWith("\n    it was made from pkg:recipe/over-rest@1.0, and there is a"
                + " pkg:recipe/over-rest@1.1");

        assertThat(run(0, with("stop", "pkg:instance/larder-over-rest-1.0-1", "--by", "Ana", "--as", "head-waiter", "--why",
                "the tablet broke"))).isEqualTo("stopped: pkg:instance/larder-over-rest-1.0-1, the tablet broke");
        assertThat(run(0, with("list"))).startsWith("nothing was started here");
    }

    private static final String PROPOSED = """
                it was made from pkg:recipe/over-rest@1.0, and there is a pkg:recipe/over-rest@1.1
            proposed, as larder-over-rest-1.1
                it would take the place of pkg:recipe/larder-over-rest@1.0: it was made from pkg:recipe/over-rest@1.0, and there is \
            a pkg:recipe/over-rest@1.1
                the same questions, asked both ways: 3 of 3 the same""";

    /** The one that is out of date is running. */
    private void started() {
        kitchen.approved();
        run(0, start());
    }

    /** Every program that this one started and that still runs. */
    private static long programs() {
        return ProcessHandle.current().children().filter(ProcessHandle::isAlive).count();
    }

    private long lines(String file) throws IOException {
        try (var lines = Files.lines(dir.resolve(file))) {
            return lines.count();
        }
    }

    @Test
    void whatCouldTakeItsPlaceIsTestedAndProposed() throws IOException {
        assertThat(run(0, with("propose"))).isEqualTo("nothing that was started here is out of date");
        started();
        assertThat(run(0, with("propose"))).isEqualTo("nothing that was started here is out of date");
        kitchen.write(Kitchen.CORRECTED);
        long before = programs();

        assertThat(run(0, with("propose"))).startsWith("pkg:instance/larder-over-rest-1.0-1\n").contains(PROPOSED)
                .contains("waiting for head-waiter", "waiting for larder-team");
        assertThat(programs()).as("what was only tried has been stopped").isEqualTo(before);
        assertThat(run(1, with("start", "pkg:recipe/larder-over-rest@1.1", "--by", "Ana", "--as", "head-waiter")))
                .contains("hasn't been approved here");

        // It can be run as often as anybody likes: one that is waiting isn't tried again, or asked for twice.
        long wanted = lines("wanted.jsonl");
        assertThat(run(0, with("propose"))).contains(PROPOSED);
        assertThat(lines("wanted.jsonl")).isEqualTo(wanted);

        kitchen.agreed("larder-over-rest-1.1");
        assertThat(run(0, with("propose"))).endsWith("\npkg:recipe/larder-over-rest@1.1 is approved for it, and has to be started");
        assertThat(run(0, with("start", "pkg:recipe/larder-over-rest@1.1", "--by", "Ana", "--as", "head-waiter", "--settings",
                dir.resolve("larder.yaml").toString()))).contains("stopped: pkg:instance/larder-over-rest-1.0-1");
        assertThat(run(0, with("propose"))).isEqualTo("nothing that was started here is out of date");
    }

    private String[] asks(String... more) {
        return with(java.util.stream.Stream.concat(java.util.stream.Stream.of("ask", "pkg:kitchen/larder"),
                java.util.Arrays.stream(more)).toArray(String[]::new));
    }

    /** From the first question to the answer, with nothing but the command. */
    @Test
    void theWholeStoryIsToldWithCommands() throws IOException {
        assertThat(run(1, asks("--as", "head-waiter", "--over", "rest"))).startsWith("no: nothing that can be used now meets")
                .endsWith("to have that, ask again and accept new");
        assertThat(run(1, asks("--as", "head-waiter", "--over", "rest", "--accept", "known"))).endsWith("accept new");
        assertThat(run(0, with("waiting"))).isEqualTo("nothing is waiting for anybody");

        assertThat(run(0, asks("--as", "head-waiter", "--over", "rest", "--accept", "new"))).startsWith("proposed, as larder-over-rest-1.0\n")
                .contains("asked both ways: 3 of 3 the same", "waiting for larder-team");
        run(0, says("approve", "Ana", "head-waiter"));
        run(0, says("approve", "Kim", "larder-team"));
        assertThat(run(0, asks("--as", "head-waiter", "--over", "rest", "--accept", "known"))).startsWith("not running, but " + RECIPE
                + " is approved, and head-waiter may start it");
        run(0, start());
        assertThat(run(0, asks("--as", "head-waiter", "--over", "rest"))).startsWith("use pkg:kitchen/larder@1.0?lang=java: GET http://localhost:")
                .contains("inside what was made from " + RECIPE);
        assertThat(run(1, asks("--as", "chef", "--over", "rest", "--accept", "single"))).contains("which is running at http://localhost:");
    }

    @Test
    void anOwnerTakesAYesBackByCommand() throws IOException {
        run(0, asks("--as", "head-waiter", "--over", "rest", "--accept", "new"));
        run(0, says("approve", "Ana", "head-waiter"));
        assertThat(run(2, says("take-back", "Ana", "head-waiter"))).startsWith("it needs --why");
        assertThat(run(0, with("take-back", "larder-over-rest-1.0", "--by", "Ana", "--as", "head-waiter", "--why", "too dear")))
                .startsWith("recorded, and still waiting for head-waiter and larder-team\nlarder-over-rest-1.0\n")
                .contains("waiting for head-waiter\n").doesNotContain("agreed by");
        run(0, says("approve", "Ana", "head-waiter"));
        run(0, says("approve", "Kim", "larder-team"));
        assertThat(run(1, with("take-back", "larder-over-rest-1.0", "--by", "Ana", "--as", "head-waiter", "--why", "too dear")))
                .startsWith("refused: everybody agreed to larder-over-rest-1.0, and it is done");

        run(0, start());
        run(0, with("share", "larder-over-rest-1.0-1", "--by", "Carl", "--as", "chef", "--why", "menus"));
        assertThat(run(1, with("take-back", "share-larder-over-rest-1.0-1-with-chef", "--by", "Ana", "--as", "head-waiter", "--why", "no")))
                .isEqualTo("refused: nobody has answered share-larder-over-rest-1.0-1-with-chef yet, so there is nothing to take back");
    }

    @Test
    void aCallerSaysWhereByCommand() throws IOException {
        kitchen.write(Kitchen.FLOORS);
        kitchen.approved();
        run(0, start());
        kitchen.isOnTheTill("pkg:instance/larder-over-rest-1.0-1");
        assertThat(run(0, asks("--as", "head-waiter", "--over", "rest", "--near", "pkg:place.region/cellar")))
                .endsWith(", and it is near, in pkg:place.region/cellar");
        assertThat(run(1, asks("--as", "head-waiter", "--over", "rest", "--only", "pkg:place.region/attic")))
                .endsWith("but nobody knows whether it is in pkg:place.region/attic");
        assertThat(run(2, asks("--only", "pkg:kitchen/larder"))).startsWith("pkg:kitchen/larder isn't a place");
        assertThat(run(2, asks("--near", "upstairs"))).contains("'upstairs' is not a valid address");
    }

    /** What is past a limit isn't tried, and what is within it goes on as before. */
    @Test
    void aCallerSaysTheMostItWillAllow() throws IOException {
        String[] ask = {"--as", "head-waiter", "--over", "rest", "--accept", "new", "--most-memory", "100 MB", "--most-processors", "0.3",
                "--start-within", "2m"};
        assertThat(run(1, asks(ask))).endsWith("needs 128 MB of memory, and you will allow 100 MB\n"
                + "    pkg:kitchen/larder@1.0?lang=java, made by following pkg:recipe/over-rest@1.0, needs 0.35 of a processor, and you will"
                + " allow 0.3\n    pkg:kitchen/larder@1.0?lang=java, made by following pkg:recipe/over-rest@1.0, may take up to 3 minutes to"
                + " start, and you will allow 2 minutes");
        assertThat(run(0, with("waiting"))).isEqualTo("nothing is waiting for anybody");
        ask[7] = "128 MB";
        ask[9] = "0.35";
        ask[11] = "3m";
        assertThat(run(0, asks(ask))).startsWith("proposed, as larder-over-rest-1.0\n");
        assertThat(run(2, asks("--as", "chef", "--most-memory", "lots"))).contains("'lots' isn't an amount of memory, such as 64 MB");
        assertThat(run(2, asks("--as", "chef", "--start-within", "soon"))).contains("'soon' isn't a length of time, such as 90s, 2m or 1h");
    }

    @Test
    void somethingNewIsOnlyForSomebody() throws IOException {
        for (String[] nobody : new String[][] {{}, {"--as", "governor"}, {"--as", " "}}) {
            String[] more = java.util.stream.Stream.concat(java.util.Arrays.stream(nobody),
                    java.util.stream.Stream.of("--over", "rest", "--accept", "new")).toArray(String[]::new);
            assertThat(run(1, asks(more))).endsWith("whoever asks for something new would own it, so it has to be somebody, by name");
        }
        // Whoever only wants to know may ask without saying who they are, or how they will ask.
        assertThat(run(0, asks())).startsWith("use pkg:kitchen/larder@1.0?lang=java\n");
    }

    @Test
    void askingWaitsForNobodyUnlessItProposes() {
        new Turn(dir).take(() -> {
            assertThat(run(0, asks())).startsWith("use ");
            assertThat(run(1, asks("--as", "head-waiter", "--over", "rest", "--accept", "new"))).isEqualTo("something else is being done"
                    + " here: try again in a moment");
            return null;
        }, why -> {
            throw new AssertionError(why);
        });
    }

    @Test
    void ifNobodyKnowsWhatIsRunningItSaysSo() {
        inventory.stop(0);
        assertThat(run(1, asks("--as", "chef", "--over", "rest"))).startsWith("can't tell: ");
    }

    private static final String INSTANCE = "larder-over-rest-1.0-1";

    /** The chef's team asks to share it, agrees to take it over, and stops it. */
    @Test
    void itIsSharedHandedOverAndGivenUpWithCommands() throws IOException {
        started();
        assertThat(run(1, asks("--as", "chef", "--over", "rest"))).endsWith("which belongs to head-waiter, and chef hasn't asked to share it");
        assertThat(run(2, with("share", INSTANCE, "--by", "Carl", "--as", "chef"))).startsWith("it needs --why");
        assertThat(run(0, with("share", INSTANCE, "--by", "Carl", "--as", "chef", "--why", "to plan the menus")))
                .startsWith("asked, as share-larder-over-rest-1.0-1-with-chef\n");
        assertThat(run(0, with("waiting"))).startsWith("share-larder-over-rest-1.0-1-with-chef\n").endsWith("that yours don't");
        assertThat(run(1, with("approve", "share-larder-over-rest-1.0-1-with-chef", "--by", "Carl", "--as", "chef")))
                .endsWith("is for head-waiter to answer, and not for chef");
        assertThat(run(0, with("approve", "share-larder-over-rest-1.0-1-with-chef", "--by", "Ana", "--as", "head-waiter")))
                .isEqualTo("recorded, and chef may use pkg:instance/larder-over-rest-1.0-1 too");
        assertThat(run(0, asks("--as", "chef", "--over", "rest"))).startsWith("use ");
        assertThat(run(0, with("list"))).endsWith("shared with chef");

        assertThat(run(1, with("stop", INSTANCE, "--by", "Ana", "--as", "head-waiter", "--why", "no tablet"))).startsWith("refused: chef uses");
        assertThat(run(2, with("give-up", INSTANCE, "--by", "Ana", "--as", "head-waiter", "--why", "no tablet", "--until", "soon")))
                .startsWith("--until is a day, such as 2027-01-31");
        assertThat(run(1, with("give-up", INSTANCE, "--by", "Ana", "--as", "head-waiter", "--why", "no tablet"))).contains("say until when");
        assertThat(run(0, with("give-up", INSTANCE, "--by", "Ana", "--as", "head-waiter", "--why", "no tablet", "--until", "2027-01-31")))
                .startsWith("given up: pkg:instance/larder-over-rest-1.0-1\n    head-waiter keeps it until 31 January 2027, unless somebody"
                        + " takes it over\nasked, as hand-over-larder-over-rest-1.0-1-to-chef\n");
        assertThat(run(0, asks("--as", "chef", "--over", "rest"))).endsWith("head-waiter has given it up, and keeps it until 31 January 2027");
        assertThat(run(0, with("approve", "hand-over-larder-over-rest-1.0-1-to-chef", "--by", "Carl", "--as", "chef")))
                .isEqualTo("recorded, and chef owns pkg:instance/larder-over-rest-1.0-1 now, and pays for it");
        assertThat(run(0, with("stop", INSTANCE, "--by", "Carl", "--as", "chef", "--why", "the end"))).startsWith("stopped: ");
    }

    @Test
    void anOwnerCanSayNoByCommand() throws IOException {
        started();
        run(0, with("share", INSTANCE, "--by", "Carl", "--as", "chef", "--why", "to plan the menus"));
        assertThat(run(0, with("decline", "share-larder-over-rest-1.0-1-with-chef", "--by", "Ana", "--as", "head-waiter", "--why", "it's slow")))
                .isEqualTo("turned down by head-waiter: it's slow");
        assertThat(run(1, asks("--as", "chef", "--over", "rest"))).contains("and head-waiter said no to chef: it's slow")
                .endsWith("to have one of your own, ask again and accept new");
        String another = "another-larder-over-rest-1.0-for-chef";
        assertThat(run(0, asks("--as", "chef", "--over", "rest", "--accept", "new"))).startsWith("proposed, as " + another + "\n");
        assertThat(run(0, with("approve", another, "--by", "Carl", "--as", "chef"))).startsWith("recorded, and still waiting for larder-team");
        assertThat(run(0, with("approve", another, "--by", "Kim", "--as", "larder-team")))
                .isEqualTo("recorded, and chef may have one of its own from " + RECIPE + "\nchef may start it");
        run(0, with("start", RECIPE, "--by", "Carl", "--as", "chef", "--settings", dir.resolve("larder.yaml").toString()));
        assertThat(run(0, with("list"))).contains("larder-over-rest-1.0-1\n", ", for head-waiter\n", "larder-over-rest-1.0-2\n", ", for chef\n");
        run(0, with("stop", "larder-over-rest-1.0-2", "--by", "Carl", "--as", "chef", "--why", "the end"));
        assertThat(run(0, with("give-up", INSTANCE, "--by", "Ana", "--as", "head-waiter", "--why", "no tablet")))
                .endsWith("nobody else uses it, so head-waiter can stop it");
        assertThat(run(0, with("list"))).endsWith("head-waiter has given it up, and nobody else uses it, so it can be stopped");
        String busy = new Turn(dir).take(() -> run(1, with("share", INSTANCE, "--by", "Dee", "--as", "baker", "--why", "bread")), why -> why);
        assertThat(busy).startsWith("refused: something else is being done here");
    }

    private String[] says(String what, String by, String as, String... more) {
        return with(java.util.stream.Stream.concat(java.util.stream.Stream.of(what, "larder-over-rest-1.0", "--by", by, "--as", as),
                java.util.Arrays.stream(more)).toArray(String[]::new));
    }

    @Test
    void twoPeopleAgreeAndThenItCanBeStarted() throws IOException {
        assertThat(run(0, with("waiting"))).isEqualTo("nothing is waiting for anybody");
        assertThat(run(1, says("approve", "Ana", "head-waiter"))).isEqualTo("refused: nothing is proposed as larder-over-rest-1.0 now");
        kitchen.asks(dev.amorphic.concierge.Accept.NEW);
        assertThat(run(0, with("waiting"))).startsWith("larder-over-rest-1.0\n").contains("waiting for head-waiter", "waiting for larder-team");

        assertThat(run(1, says("approve", "governor", "larder-team"))).startsWith("refused: the system proposed it");
        assertThat(run(0, says("approve", "Ana", "head-waiter"))).startsWith("recorded, and still waiting for larder-team\n"
                + "larder-over-rest-1.0\n").contains("it needs 128 MB", "agreed by head-waiter", "waiting for larder-team");
        assertThat(run(1, says("approve", "Ana", "larder-team"))).startsWith("refused: Ana has already agreed");
        assertThat(run(1, start())).contains("hasn't been approved here");

        assertThat(run(0, says("approve", "Kim", "larder-team"))).isEqualTo("recorded, and pkg:catalogue/kitchen change 9 adds " + RECIPE
                + "\nhead-waiter may start it");
        assertThat(run(0, with("waiting"))).isEqualTo("nothing is waiting for anybody");
        assertThat(run(0, start())).startsWith("started: ");
    }

    @Test
    void oneOfThemTurnsItDown() throws IOException {
        kitchen.asks(dev.amorphic.concierge.Accept.NEW);
        assertThat(run(1, says("decline", "Lee", "cleaners", "--why", "no"))).startsWith("refused: larder-over-rest-1.0 concerns");
        assertThat(run(0, says("decline", "Kim", "larder-team", "--why", "it isn't ours to share")))
                .isEqualTo("turned down by larder-team: it isn't ours to share");
        assertThat(run(0, with("waiting"))).isEqualTo("nothing is waiting for anybody");
        assertThat(run(1, says("approve", "Ana", "head-waiter"))).startsWith("refused: nothing is proposed");
    }

    /** Everybody agreed, and then the catalogue couldn't be written. Agreeing again is enough. */
    @Test
    void whatCouldntBeWrittenIsntLost() throws IOException {
        kitchen.asks(dev.amorphic.concierge.Accept.NEW);
        run(0, says("approve", "Ana", "head-waiter"));
        java.io.File catalogue = dir.resolve("catalogue.yaml").toFile();
        org.junit.jupiter.api.Assumptions.assumeTrue(catalogue.setWritable(false) && !catalogue.canWrite());
        try {
            assertThat(run(1, says("approve", "Kim", "larder-team"))).startsWith("refused: everybody has agreed, but " + RECIPE
                    + " couldn't be written");
            assertThat(run(0, with("waiting"))).endsWith("everybody has agreed, but it couldn't be written. Agree again once that is"
                    + " put right");
        } finally {
            catalogue.setWritable(true);
        }
        assertThat(run(0, says("approve", "Kim", "larder-team"))).endsWith("head-waiter may start it");
    }

    @Test
    void nobodyAgreesWhileSomethingElseIsBeingDone() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED);
        new Turn(dir).take(() -> {
            assertThat(run(1, says("approve", "Ana", "head-waiter"))).isEqualTo("refused: something else is being done here: try again"
                    + " in a moment");
            assertThat(run(1, with("propose"))).endsWith("something else is being done here: try again in a moment");
            return null;
        }, why -> {
            throw new AssertionError(why);
        });
        assertThat(run(0, with("propose"))).contains(PROPOSED);
    }

    /** It says who it is, and forgets what is on the shelf. */
    static final class Forgets {
        public static void main(String[] args) throws Exception {
            var what = Json.MAPPER.readTree(System.in);
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), what.get("port").asInt()), 0);
            server.createContext("/health", x -> answer(x, 200, "{\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8)));
            server.createContext("/meta", x -> answer(x, 200, what.get("who").toString().getBytes(StandardCharsets.UTF_8)));
            server.createContext(what.get("path").asText(), x -> answer(x, 200, "{\"has\":[]}".getBytes(StandardCharsets.UTF_8)));
            server.start();
        }
    }

    private void newFrontIs(Class<?> main) throws IOException {
        Path file = dir.resolve("making.yaml");
        String said = Files.readString(file);
        int at = said.indexOf("rest-layer@1.1");
        Files.writeString(file, said.substring(0, at) + said.substring(at).replaceFirst("dev.amorphic.front.Serve",
                java.util.regex.Matcher.quoteReplacement(main.getName())));
    }

    /** The files that are named for a version are what is tried, and not whatever this command has in it. */
    @Test
    void aFrontThatAnswersDifferentlyIsntProposed() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED);
        long before = programs();
        long wanted = lines("wanted.jsonl");

        newFrontIs(Forgets.class);
        assertThat(run(1, with("propose"))).contains("pkg:recipe/over-rest@1.1 with pkg:kitchen/larder@1.0?lang=java was tried,"
                + " and isn't proposed: 0 of 3 the same");
        assertThat(programs()).isEqualTo(before);
        assertThat(lines("wanted.jsonl")).isEqualTo(wanted);
        assertThat(kitchen.asks(dev.amorphic.concierge.Accept.RUNNING)).isInstanceOf(Reply.Use.class);
    }

    @Test
    void aFrontThatDoesntStartIsntProposed() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED);
        long before = programs();
        newFrontIs(RunningTest.Looks.class);
        assertThat(run(1, with("propose"))).contains("isn't proposed: it couldn't be tested: PATH is null, HOME is null");
        assertThat(programs()).isEqualTo(before);
    }

    @Test
    void oneWhoseFilesArentHereIsntProposed() throws IOException {
        started();
        kitchen.write(Kitchen.larder("1.1"));
        kitchen.serves(Address.parse("pkg:kitchen/larder@1.1?lang=java"));
        assertThat(run(1, with("propose"))).endsWith("isn't proposed: it couldn't be tested: nobody has said where the files of"
                + " pkg:kitchen/larder@1.1?lang=java are");
    }

    @Test
    void whatCantBeUsedYetIsOnlyMentioned() throws IOException {
        started();
        kitchen.write(Kitchen.CORRECTED_LAYER);
        assertThat(run(0, with("propose"))).endsWith("and no recipe uses it yet: that is for platform-team");
    }

    @Test
    void withNoInventoryNothingIsStarted() throws IOException {
        kitchen.approved();
        inventory.stop(0);
        assertThat(run(1, start())).startsWith("refused: the inventory can't be told about it");
    }

    @Test
    void whatIsAskedForWronglyIsExplained() throws IOException {
        assertThat(run(0)).isEqualTo(Main.HELP.stripTrailing());
        assertThat(run(2, "withdraw")).startsWith("there is no command called 'withdraw'");
        assertThat(run(2, "approve")).startsWith("say what to approve");
        assertThat(run(2, with("approve", "larder-over-rest-1.0", "--by", "Ana"))).startsWith("it needs --as");
        assertThat(run(2, with("decline", "larder-over-rest-1.0", "--by", "Ana", "--as", "head-waiter"))).startsWith("it needs --why");
        assertThat(run(2, with("approve", "larder-over-rest-1.0", "--by", "Ana", "--why", "yes"))).startsWith("approve doesn't take '--why'");
        assertThat(run(2, with("propose", "--by", "Ana"))).startsWith("propose doesn't take '--by'");
        assertThat(run(2, "start")).startsWith("say what to start");
        assertThat(run(2, "ask")).startsWith("say what to ask");
        assertThat(run(2, with("ask", "the larder"))).contains("'the larder' is not a valid address").endsWith("Try: help");
        assertThat(run(2, with("ask", "pkg:kitchen/larder", "--over", "phone"))).startsWith("a caller asks with rest or envelope");
        assertThat(run(2, with("ask", "pkg:kitchen/larder", "--accept", "anything"))).startsWith("a caller accepts single, running,");
        assertThat(run(2, with("ask", "pkg:kitchen/larder", "--by", "Ana"))).startsWith("ask doesn't take '--by'");
        assertThat(run(2, with("start", RECIPE, "--as", "head-waiter"))).startsWith("it needs --by");
        assertThat(run(2, with("start", RECIPE, "--by", "Ana"))).startsWith("it needs --as");
        assertThat(run(2, with("stop", "pkg:instance/x", "--by", "Ana", "--as", "head-waiter"))).startsWith("it needs --why");
        assertThat(run(2, with("list", "--by", "Ana"))).startsWith("list doesn't take '--by'");
        assertThat(run(2, "list", "--where")).startsWith("--where needs one value");
        for (String port : new String[] {"0", "70000", "x", "-1"}) {
            assertThat(run(2, with("start", RECIPE, "--by", "Ana", "--as", "head-waiter", "--port", port))).startsWith("--port is a number");
        }
        assertThat(run(2, "list", "--where", dir.resolve("gone.yaml").toString())).contains("gone.yaml can't be read as settings");
        Files.writeString(dir.resolve("half.yaml"), "catalogue: catalogue.yaml");
        assertThat(run(2, "list", "--where", dir.resolve("half.yaml").toString())).contains("half.yaml doesn't say its address");
    }

    /** What went wrong with a file may quote it, and it may have a password in it. */
    @Test
    void aSettingsFileThatCantBeReadIsntRepeated() throws IOException {
        for (String bad : new String[] {"stock: [secret", "secret", "stock: { secret: 1 }"}) {
            Files.writeString(dir.resolve("larder.yaml"), bad);
            assertThat(run(2, start())).contains("larder.yaml").doesNotContain("secret");
        }
    }
}

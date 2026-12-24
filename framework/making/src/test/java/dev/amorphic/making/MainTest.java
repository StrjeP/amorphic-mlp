package dev.amorphic.making;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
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
                records: made
                runs:
                  pkg:kitchen/rest-layer@1.0?lang=java: { files: %s, main: dev.amorphic.front.Serve }
                  pkg:kitchen/larder@1.0?lang=java: { files: %s }
                """.formatted(inventory.getAddress().getPort(), files, files));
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

    /** What was agreed is looked for beside what was started. */
    private void approved() throws IOException {
        kitchen.approved();
        Files.createDirectories(dir.resolve("made"));
        Files.copy(dir.resolve("decisions.jsonl"), dir.resolve("made/decisions.jsonl"));
        Files.copy(dir.resolve("wanted.jsonl"), dir.resolve("made/wanted.jsonl"));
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
        approved();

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

    @Test
    void withNoInventoryNothingIsStarted() throws IOException {
        approved();
        inventory.stop(0);
        assertThat(run(1, start())).startsWith("refused: the inventory can't be told about it");
    }

    @Test
    void whatIsAskedForWronglyIsExplained() throws IOException {
        assertThat(run(0)).isEqualTo(Main.HELP.stripTrailing());
        assertThat(run(2, "propose")).startsWith("there is no command called 'propose'");
        assertThat(run(2, "start")).startsWith("say what to start");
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

package dev.amorphic.docker;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.Sources;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The command, with answers recorded from Docker. */
class MainTest {

    @TempDir
    Path dir;
    String said;

    int run(String line) throws Exception {
        var out = new ByteArrayOutputStream();
        Docker docker = new Docker(words -> new Docker.Said(0, switch (words.getFirst()) {
            case "info" -> ReaderTest.tree(Proof.recorded(), "computer").toString();
            case "network" -> lines("networks");
            case "ps" -> "some\n";
            case "container" -> ReaderTest.tree(Proof.recorded(), "containers").toString();
            case "image" -> ReaderTest.tree(Proof.recorded(), "images").toString();
            default -> lines("uses");
        }, ""));
        int came = new Main(docker, ReaderTest.CLOCK, new PrintStream(out, true, StandardCharsets.UTF_8))
                .run((line + " --records " + dir).split(" "));
        said = out.toString(StandardCharsets.UTF_8);
        return came;
    }

    static String lines(String part) {
        StringBuilder all = new StringBuilder();
        ReaderTest.tree(Proof.recorded(), part).forEach(n -> all.append(n).append('\n'));
        return all.toString();
    }

    @Test
    void twoPeopleAgreeAndThenItLooks() throws Exception {
        assertThat(run("look office")).isEqualTo(1);
        assertThat(said).contains("there is no lens for this", "agree office --as owner --by <name>");
        assertThat(dir.resolve("reports")).doesNotExist();

        assertThat(run("agree office --as owner --by Priya")).isZero();
        assertThat(said).contains("pkg:lens/docker-container@1.0: agreed, and still waiting for whoever runs office");
        assertThat(run("agree office --as computer --by Priya")).isEqualTo(1);
        assertThat(said).contains("Priya has already agreed, and somebody else has to as well");
        assertThat(run("agree office --as computer --by Sam")).isZero();
        assertThat(said).contains("pkg:lens/docker-computer@1.0: agreed, so it can be used");

        assertThat(run("look office")).isZero();
        assertThat(said).contains("pkg:instance/oven: using 476 KiB, allowed 256 MiB", "Written for the inventory: ");
        Sources.Reports reports = Sources.reportsIn(dir.resolve("reports"));
        assertThat(reports.problems()).isEmpty();
        assertThat(reports.reports()).singleElement().extracting(PlatformReport::covers).isEqualTo("pkg:place.computer/office");
        try (var files = Files.list(dir.resolve("reports"))) {
            assertThat(files.map(f -> f.getFileName().toString())).isEqualTo(List.of("office.json"));
        }

        assertThat(run("take-back office --as computer --by Sam --why holiday")).isZero();
        assertThat(said).contains("taken back, so nothing is shown through it");
        assertThat(run("look office")).isEqualTo(1);
    }

    @Test
    void ifDockerDoesntAnswerNothingIsWritten() throws Exception {
        var out = new ByteArrayOutputStream();
        Docker asleep = new Docker(words -> new Docker.Said(1, "", "it is asleep"));
        assertThat(new Main(asleep, ReaderTest.CLOCK, new PrintStream(out)).run("look", "office", "--records", "" + dir)).isEqualTo(1);
        assertThat(out.toString()).contains("it is asleep");
        assertThat(dir.resolve("reports")).doesNotExist();
    }

    @Test
    void whatWasntAskedForProperlyIsSaidToBe() throws Exception {
        for (String line : List.of("agree office --as cook --by Sam", "agree office --by Sam", "agree office --as owner",
                "look office --every 1", "look office --loudly yes", "start office", "look a/b")) {
            assertThat(run(line)).as(line).isEqualTo(2);
            assertThat(said).contains("Try: help");
        }
        assertThat(new Main(null, null, new PrintStream(new ByteArrayOutputStream())).run("look")).isEqualTo(2);
        assertThat(new Main(null, null, new PrintStream(new ByteArrayOutputStream())).run("lenses")).isZero();
        assertThat(new Main(null, null, new PrintStream(new ByteArrayOutputStream())).run()).isZero();
    }

    @Test
    void agreementsThatCantBeReadAreNoAgreement() throws Exception {
        Files.writeString(dir.resolve("agreements.jsonl"), "nonsense\n");
        assertThat(run("look office")).isEqualTo(1);
        assertThat(said).contains("cannot read line 1");
    }
}

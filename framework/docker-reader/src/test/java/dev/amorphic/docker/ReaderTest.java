package dev.amorphic.docker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import dev.amorphic.approval.Approvals.Answer;
import dev.amorphic.approval.Decisions;
import dev.amorphic.inventory.PlatformReport;
import dev.amorphic.inventory.PlatformReport.Amounts;
import dev.amorphic.inventory.PlatformReport.Found;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What gets out of the reader, from answers that were recorded from Docker (spec 10, section 8). */
class ReaderTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-24T17:10:15Z"), ZoneOffset.UTC);
    static final String KITCHEN = "pkg:place.docker.network/kitchen?computer=office";

    @TempDir
    Path dir;

    Reader reader() {
        return new Reader("office", Decisions.inMemory(), dir.resolve("looks.jsonl"), CLOCK);
    }

    Reader agreed() {
        Reader reader = reader();
        reader.agree("Priya", reader.owner());
        assertThat(reader.agree("Sam", reader.speaker()).values()).allMatch(a -> a instanceof Answer.Complete);
        return reader;
    }

    static Found found(PlatformReport report, String name) {
        return report.found().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void aReportSaysWhatIsThere() {
        PlatformReport report = agreed().report(Proof.recorded());

        assertThat(report.covers()).isEqualTo("pkg:place.computer/office");
        assertThat(report.identity()).isEqualTo("00000000-1111-2222-3333-444444444444");
        assertThat(report.has()).containsEntry("memory", 5229051904.0).containsEntry("processors", 4.0);
        // Not 'none' and 'host', which Docker lists, and which aren't networks.
        assertThat(report.places()).extracting(PlatformReport.Place::address).containsExactly(
                "pkg:place.docker.network/bridge?computer=office", KITCHEN, "pkg:place.docker.network/shop?computer=office");
        assertThat(found(report, "oven")).satisfies(f -> {
            assertThat(f.instance()).isEqualTo("pkg:instance/oven");
            assertThat(f.places()).containsExactly(KITCHEN);
            assertThat(f.running()).isTrue();
            assertThat(f.image().fingerprints()).containsExactly("sha256:25e8954c55b82fc965901d929b3b1c3e7b4620222ee68f283ccfbef4e53ee1df");
            assertThat(f.amounts()).containsEntry("memory", new Amounts(0.0, 268435456.0, null, 487424.0))
                    .containsEntry("processors", new Amounts(0.0, 0.5, null, 0.0));
        });
        assertThat(found(report, "till")).satisfies(f -> {
            assertThat(f.instance()).isNull();
            assertThat(f.places()).hasSize(2);
            assertThat(f.amounts().get("memory")).isEqualTo(new Amounts(0.0, null, true, 368640.0));
        });
        assertThat(found(report, "mixer")).satisfies(f -> {
            assertThat(f.running()).isFalse();
            assertThat(f.places()).isEmpty();
            assertThat(f.amounts().get("memory")).isEqualTo(new Amounts(0.0, null, true, null));
        });
        assertThat(PlatformReport.read(report.json())).isEqualTo(report);
    }

    /**
     * Two containers that differ only in a password look exactly the same. So do two that differ in anything else that the
     * lens doesn't show: every single thing Docker said is changed, one at a time, and this is all that may make a
     * difference.
     */
    @Test
    void nothingElseThatDockerSaysMakesAnyDifference() {
        Reader reader = agreed();
        String before = reader.report(Proof.recorded()).json();
        Set<String> showing = new TreeSet<>();
        int[] tried = {0};
        for (String part : List.of("computer", "networks", "containers", "images", "uses")) {
            for (List<String> place : places(tree(Proof.recorded(), part), List.of())) {
                JsonNode changed = tree(Proof.recorded(), part);
                change(changed, place);
                tried[0]++;
                String after;
                try {
                    after = reader.report(with(Proof.recorded(), part, changed)).json();
                } catch (Reader.NotSeen e) {
                    after = "refused";
                }
                if (!after.equals(before)) {
                    showing.add(part + " " + String.join(" ", place).replaceAll("\\b\\d+\\b", "n")
                            .replaceAll("Networks (kitchen|shop|none).*", "Networks"));
                }
            }
        }
        assertThat(tried[0]).isGreaterThan(500);
        assertThat(showing).containsExactly("computer ID", "computer MemTotal", "computer NCPU", "containers n Config Image",
                "containers n Config Labels dev.amorphic.instance", "containers n HostConfig CpuQuota",
                "containers n HostConfig CpusetCpus", "containers n HostConfig Memory", "containers n HostConfig NanoCpus",
                "containers n Id", "containers n Image", "containers n Name", "containers n State Running",
                "images n RepoDigests n", "networks n Name", "uses n CPUPerc", "uses n ID", "uses n MemUsage");
    }

    @Test
    void whatIsKeptHasNoPasswordInItEither() throws Exception {
        String report = agreed().report(Proof.recorded()).json();
        assertThat(Proof.recorded().containers().toString()).contains("not-a-real-password");
        assertThat(report + Files.readString(dir.resolve("looks.jsonl"))).doesNotContain("password", "PASSWORD", "pasta", "cook");
        assertThat(Proof.recorded().toString()).isEqualTo("what Docker said");
    }

    /** If a password were also in some other part, a lens that left out the settings could still show it. */
    @Test
    void eachFactIsInOnePlaceOnly() {
        Docker.Answers said = Proof.recorded();
        JsonNode oven = said.containers().stream().filter(c -> c.path("Name").asText().equals("/oven")).findFirst().orElseThrow();
        ObjectNode sorted = Sorted.container(oven, said.images().getFirst(), null);

        assertThat(sorted.remove("settings").toString()).contains("not-a-real-password");
        assertThat(sorted.toString()).doesNotContain("not-a-real-password");
        sorted.remove("instance");
        assertThat(sorted.toString()).doesNotContain("pkg:instance/oven");
        assertThat(oven.toString()).contains("not-a-real-password", "pkg:instance/oven");
    }

    @Test
    void nothingIsShownUntilBothHaveAgreed() {
        Reader reader = reader();
        assertThatThrownBy(() -> reader.report(Proof.recorded())).isInstanceOf(Reader.NotSeen.class)
                .hasMessage("nothing about this computer can be shown: there is no lens for this");
        assertThat(reader.agree("Priya", reader.owner()).values()).allMatch(a -> a instanceof Answer.Waiting);
        assertThat(reader.agree("Priya", reader.speaker()).values()).allMatch(a -> a instanceof Answer.Refused);
        assertThatThrownBy(() -> reader.report(Proof.recorded())).isInstanceOf(Reader.NotSeen.class);
        reader.agree("Sam", reader.speaker());
        assertThat(reader.report(Proof.recorded()).found()).hasSize(3);

        reader.takeBack("Sam", reader.speaker(), "I want to read them again");
        assertThatThrownBy(() -> reader.report(Proof.recorded())).isInstanceOf(Reader.NotSeen.class);
    }

    @Test
    void agreeingForOneComputerIsntAgreeingForAnother() {
        Decisions decisions = Decisions.inMemory();
        Reader office = new Reader("office", decisions, dir.resolve("looks.jsonl"), CLOCK);
        office.agree("Priya", office.owner());
        office.agree("Sam", office.speaker());
        assertThatThrownBy(() -> new Reader("shop", decisions, dir.resolve("looks.jsonl"), CLOCK).report(Proof.recorded()))
                .isInstanceOf(Reader.NotSeen.class);
    }

    @Test
    void aComputerNeedsANameOfItsOwn() {
        for (String name : new String[] {null, "", " ", "a/b", "office?x=1", "*"}) {
            assertThatThrownBy(() -> new Reader(name, Decisions.inMemory(), dir.resolve("l"), CLOCK))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void aVersionOfDockerThatSaysItAnotherWayIsRefusedAndNotGuessedAt() {
        JsonNode changed = tree(Proof.recorded(), "containers");
        ((ObjectNode) changed.get(0).get("State")).remove("Running");
        assertThatThrownBy(() -> agreed().report(with(Proof.recorded(), "containers", changed)))
                .hasMessageStartingWith("Docker's answer about a container has no running");
    }

    @Test
    void bothFingerprintsAreKeptWhereTheyDiffer() {
        JsonNode images = tree(Proof.recorded(), "images");
        ((ObjectNode) images.get(0)).set("RepoDigests", JsonNodeFactory.instance.arrayNode().add("kitchen/oven@sha256:other"));
        assertThat(found(agreed().report(with(Proof.recorded(), "images", images)), "oven").image().fingerprints())
                .containsExactly("sha256:25e8954c55b82fc965901d929b3b1c3e7b4620222ee68f283ccfbef4e53ee1df", "sha256:other");
        assertThat(found(agreed().report(with(Proof.recorded(), "images", JsonNodeFactory.instance.arrayNode())), "oven")
                .image().fingerprints()).hasSize(1);
    }

    @Test
    void anEmptyComputerCanBeReported() {
        PlatformReport report = agreed().report(with(Proof.recorded(), "containers", JsonNodeFactory.instance.arrayNode()));
        assertThat(report.found()).isEmpty();
        assertThat(report.places()).hasSize(3);
    }

    /** Everything in {@code tree} that has no parts of its own, by where it is. */
    static List<List<String>> places(JsonNode tree, List<String> at) {
        List<List<String>> all = new ArrayList<>();
        if (tree.isObject()) {
            tree.properties().forEach(f -> all.addAll(places(f.getValue(), and(at, f.getKey()))));
        } else if (tree.isArray()) {
            for (int i = 0; i < tree.size(); i++) {
                all.addAll(places(tree.get(i), and(at, "" + i)));
            }
        } else {
            all.add(at);
        }
        return all;
    }

    private static List<String> and(List<String> at, String next) {
        List<String> all = new ArrayList<>(at);
        all.add(next);
        return all;
    }

    /** Changes what is at {@code place} to something of the same kind, as far as there is one. */
    private static void change(JsonNode tree, List<String> place) {
        JsonNode holder = tree;
        for (String name : place.subList(0, place.size() - 1)) {
            holder = holder.isArray() ? holder.get(Integer.parseInt(name)) : holder.get(name);
        }
        String last = place.getLast();
        UnaryOperator<JsonNode> other = was -> was.isNumber() ? JsonNodeFactory.instance.numberNode(was.asLong() + 7_000_000)
                : was.isBoolean() ? JsonNodeFactory.instance.booleanNode(!was.asBoolean())
                : last.equals("CPUPerc") ? TextNode.valueOf("12.00%") : last.equals("MemUsage") ? TextNode.valueOf("9MiB / 1GiB")
                : last.equals("CpusetCpus") ? TextNode.valueOf("0") : TextNode.valueOf(was.asText() + "-changed");
        if (holder instanceof ArrayNode a) {
            int i = Integer.parseInt(last);
            a.set(i, other.apply(a.get(i)));
        } else {
            ((ObjectNode) holder).set(last, other.apply(holder.get(last)));
        }
    }

    static JsonNode tree(Docker.Answers said, String part) {
        ObjectMapper json = new ObjectMapper();
        return json.valueToTree(switch (part) {
            case "computer" -> said.computer();
            case "networks" -> said.networks();
            case "containers" -> said.containers();
            case "images" -> said.images();
            default -> said.uses();
        });
    }

    static Docker.Answers with(Docker.Answers said, String part, JsonNode instead) {
        List<JsonNode> all = new ArrayList<>();
        if (instead.isArray()) {
            instead.forEach(all::add);
        }
        return new Docker.Answers(part.equals("computer") ? instead : said.computer(), part.equals("networks") ? all : said.networks(),
                part.equals("containers") ? all : said.containers(), part.equals("images") ? all : said.images(),
                part.equals("uses") ? all : said.uses());
    }
}

package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The refiner's proposals, made up here, go into the workshop one at a time, private to it. */
class RefinerTest {

    static final Path ENV = Path.of(System.getProperty("agent.env"));

    @TempDir
    Path dir;

    private FileCatalogue published;
    private FileCatalogue workshop;

    @BeforeEach
    void start() throws IOException {
        AgentConfig config = new AgentConfig();
        published = config.published(ENV, dir);
        workshop = config.workshop(ENV, dir);
    }

    @AfterEach
    void close() {
        published.close();
        workshop.close();
    }

    private Refiner refiner(String refinements) throws IOException {
        return new Refiner(Files.writeString(dir.resolve("refinements.yaml"), "refinements:\n" + refinements), published, workshop);
    }

    private static String refinement(String version, String after, String heldBack) {
        return """
                  - version: "pkg:support/policy@%s?model=gpt-oss-120b"
                    after: "pkg:support/policy@%s?model=gpt-oss-120b"
                    finding: "It names no clause for a late return."
                    note: "Says that a limit decides."
                    shown: ["T-0201", "T-0206"]
                    held-back: [%s]
                """.formatted(version, after, heldBack);
    }

    @Test
    void eachProposalGoesInAloneWithTheContractOfTheVersionItFollows() throws IOException {
        Refiner refiner = refiner(refinement("1.8", "1.0", "\"T-0202\"") + refinement("1.9", "1.8", ""));

        Refiner.Proposed first = refiner.propose();
        assertThat(first.refinement().heldBack()).containsExactly("T-0202");
        assertThat(first.changes()).singleElement().asString().contains("policy@1.8");
        var made = workshop.current().catalogue().capabilities().get("policy").versions().stream()
                .filter(v -> v.address().equals(first.refinement().version())).findFirst().orElseThrow();
        assertThat(made.visibility().stage()).isEqualTo(Visibility.Stage.PRIVATE);
        assertThat(made.contract()).isEqualTo(published.current().catalogue().capabilities().get("policy").versions().get(0).contract());
        assertThat(Files.readString(dir.resolve("workshop.yaml"))).contains("Written from 2 tickets that policy@1.0 got wrong: T-0201, T-0206.")
                .contains("Not shown 1 others of the same kind.");

        // The second follows the first, which only the workshop has.
        assertThat(refiner.propose().refinement().version()).isEqualTo(Address.parse("pkg:support/policy@1.9?model=gpt-oss-120b"));
        assertThatThrownBy(refiner::propose).hasMessageContaining("everything");
    }

    @Test
    void oneThatFollowsAVersionNobodyHasIsRefused() throws IOException {
        assertThatThrownBy(refiner(refinement("1.9", "1.8", ""))::propose).hasMessageContaining("neither catalogue");
    }

    @Test
    void whenItWasNeverAskedItSaysHowToAskIt() throws IOException {
        assertThatThrownBy(refiner("")::propose).hasMessageContaining("scripts/refine.py");
    }

    /** What the script wrote: every version named runs here, and rests on an answer that is kept. */
    @Test
    void everyProposalKeptHasItsPromptAndItsRecording() throws IOException {
        AgentConfig config = new AgentConfig();
        List<Address> running = config.steps(config.self("agent-app-test"), ENV, config.policy(ENV)).running();
        List<String> missing = new ArrayList<>();
        new com.fasterxml.jackson.databind.ObjectMapper(new com.fasterxml.jackson.dataformat.yaml.YAMLFactory())
                .readTree(ENV.resolve("refinements.yaml").toFile()).path("refinements").forEach(r -> {
                    if (!running.contains(Address.parse(r.path("version").asText()))) {
                        missing.add(r.path("version").asText() + " isn't in instances.yaml");
                    }
                    if (!Files.exists(ENV.resolve("recordings").resolve(r.path("recorded").asText() + ".jsonl"))) {
                        missing.add(r.path("recorded").asText() + " isn't recorded");
                    }
                });
        assertThat(missing).isEmpty();
    }
}

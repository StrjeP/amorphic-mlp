package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.Catalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The support pipeline as it is, answering from what its model was recorded saying. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SupportTest {

    static final String OUTSIDE = "refund outside window";

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("agent.records", records::toString);
    }

    @Autowired
    Tickets tickets;
    @Autowired
    Support support;
    @Autowired
    Evals evals;
    @Autowired
    SupportSteps steps;
    @Autowired
    Candidates candidates;

    @Test
    void aTicketGoesThroughFourPromptsAndEachSaysWhichInstanceAnswered() throws Exception {
        Support.Answered a = support.answer(tickets.ticket("T-0205").orElseThrow(), 1);

        assertThat(a.failure()).isNull();
        assertThat(a.outcome()).isEqualTo("pkg:outcome/support-reply@1.0");
        assertThat(a.steps()).extracting(Support.StepAnswer::step).containsExactly("classify", "extract", "policy", "draft");
        assertThat(a.steps()).allSatisfy(s -> {
            assertThat(s.served()).isEqualTo("pkg:support/" + s.step() + "@1.0?model=gpt-oss-120b");
            assertThat(s.instance()).matches("pkg:instance/" + s.step() + "-1.0-[0-9a-f]{12}");
        });
        assertThat(a.decision()).isEqualTo("refuse");
        assertThat(a.clause()).isEqualTo(1);
        assertThat(Files.readString(records.resolve("topology.jsonl"))).contains(a.steps().get(3).instance());
    }

    @Test
    void aSaleItemReturnedTooLateIsRefundedBecauseNoClauseWasNamed() {
        Support.Answered a = support.answer(tickets.ticket("T-0219").orElseThrow(), 1);

        assertThat(a.steps().get(2).answer().path("clause").isNull()).isTrue();
        assertThat(a.decision()).isEqualTo("refund");
        assertThat(tickets.ticket("T-0219").orElseThrow().answer().decision()).isEqualTo("refuse");
    }

    /** On T-0419 policy 1.2 names clause 6, and the draft refuses by it and leaves the number out. */
    @Test
    void theClauseIsThePolicyStepsAndNotWhatTheDraftSaysOfIt() {
        Candidates.Judged judged = candidates.judge(Address.parse("pkg:support/policy@1.2?model=gpt-oss-120b"));

        assertThat(judged.slices()).filteredOn(s -> s.name().equals("delivery")).singleElement()
                .satisfies(s -> assertThat(s.gained()).containsExactly("T-0419"));
    }

    @Test
    void anAnswerThatWasNeverRecordedStopsTheRunAndIsNeverGuessed() {
        Ticket real = tickets.ticket("T-0205").orElseThrow();
        Ticket changed = new Ticket(real.id(), real.slice(), real.received(), real.message() + " Thanks!", real.order(),
                real.answer(), false, real.facts());

        Support.Answered a = support.answer(changed, 1);

        assertThat(a.notRecorded()).isTrue();
        assertThat(a.decision()).isNull();
        assertThat(a.failure()).startsWith("step 'classify': not recorded");
    }

    @Test
    void theEvalSetShowsWhatThePublishedPipelineGetsWrongOutsideTheWindow() {
        Evals.Report report = evals.run();

        assertThat(report.slices()).extracting(Evals.Slice::slice).containsExactly("refund in window", OUTSIDE,
                "partial refund", "delivery", "account", "hand to a person");
        assertThat(report.slices()).extracting(Evals.Slice::cases).containsExactly(60, 45, 30, 60, 40, 46);
        assertThat(report.slices().get(1)).isEqualTo(new Evals.Slice(OUTSIDE, 45, 45, 17, 27, 1));
        assertThat(report.slices().get(2)).isEqualTo(new Evals.Slice("partial refund", 30, 30, 27, 2, 1));
        assertThat(report.results().stream().filter(r -> r.slice().equals(OUTSIDE)))
                .filteredOn(r -> r.kind() == Evals.Kind.GIVEN_AWAY).hasSize(11);
        assertThat(report.results().stream().filter(r -> r.slice().equals(OUTSIDE)))
                .filteredOn(r -> r.kind() == Evals.Kind.HANDED_OVER).hasSize(5);
    }

    @Test
    void everythingThatAnswersIsInTheCatalogueAndTheDataTeamsCodeIsThereUnused() throws IOException {
        Catalogue catalogue = Catalogue.load(Path.of(System.getProperty("agent.env"), "catalogue.yaml"));
        Catalogue workshop = Catalogue.load(Path.of(System.getProperty("agent.env"), "workshop.yaml"));
        java.util.List<Address> refined = new java.util.ArrayList<>();
        new ObjectMapper(new YAMLFactory()).readTree(Path.of(System.getProperty("agent.env"), "refinements.yaml").toFile())
                .path("refinements").forEach(r -> refined.add(Address.parse(r.path("version").asText())));
        assertThat(java.util.stream.Stream.concat(versions(catalogue).stream(), versions(workshop).stream()))
                // What was built to order is catalogued only once it is delivered, and the refiner's prompts once it proposes them.
                .containsAll(steps.running().stream().filter(a -> !a.name().equals("refund-rule")).filter(a -> !refined.contains(a)).toList());
        assertThat(versions(catalogue)).extracting(Object::toString)
                .contains("pkg:data/anonymise@1.0?lang=java", "pkg:data/restore@1.0?lang=java");
        assertThat(catalogue.outcomes()).allSatisfy(o -> assertThat(o.steps())
                .noneMatch(s -> s.capability().kind().equals("data")));
    }

    private java.util.List<dev.amorphic.addressing.Address> versions(Catalogue catalogue) {
        return catalogue.capabilities().values().stream().filter(c -> c.versions() != null).flatMap(c -> c.versions().stream())
                .map(Catalogue.Version::address).toList();
    }
}

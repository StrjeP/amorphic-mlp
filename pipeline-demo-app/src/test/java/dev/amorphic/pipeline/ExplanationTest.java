package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The current pipeline read against its contracts: the four checks that add nothing, and who made each fact true. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class ExplanationTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    Explanation explanation;

    @Test
    void namesTheFourChecksThatAddNothingAndWhoFirstMadeEachFactTrue() {
        Explanation.View view = explanation.explain();

        assertThat(view.steps()).allMatch(s -> s.fault() == null);
        assertThat(view.redundant()).isEqualTo(4);
        assertThat(view.steps()).filteredOn(Explanation.StepView::redundant).extracting(Explanation.StepView::step)
                .containsExactly("cleaning-check", "enrichment-check", "reporting-check-fields",
                        "reporting-check-duplicates");
        assertThat(view.steps()).extracting(Explanation.StepView::kind).containsExactly(
                "transform", "transform", "check", "transform", "check", "transform", "check", "check", "transform");
        assertThat(view.summary()).startsWith("4 of 9 steps add nothing");
        assertThat(view.steps().get(2).why())
                .isEqualTo("intake.orders is already complete, made so by Intake's intake");
        assertThat(view.steps().get(4).why())
                .isEqualTo("cleaning-dedupe.orders is already deduplicated, made so by Cleaning's cleaning-dedupe");
        assertThat(view.steps().get(6).why()).isEqualTo("enrichment-join.orders is already complete, made so by"
                + " Intake's intake, and kept so by cleaning-dedupe and enrichment-join");
        assertThat(view.steps().get(7).why()).isEqualTo("enrichment-join.orders is already deduplicated, made so by"
                + " Cleaning's cleaning-dedupe, and kept so by enrichment-join");
    }
}

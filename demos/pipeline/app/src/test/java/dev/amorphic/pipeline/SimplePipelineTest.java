package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The simple pipeline ({@code run/simple/}): two teams, three steps, one of which adds nothing. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class SimplePipelineTest {

    static final String NIGHT = "2026-11-02";

    @TempDir
    static Path records;

    static Path simple() {
        return NightlyRunsTest.env().resolve("simple");
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
        r.add("pipeline.catalogue", () -> simple().resolve("catalogue.yaml").toString());
        r.add("pipeline.data", () -> simple().resolve("data").toString());
    }

    @Autowired
    Explanation explanation;
    @Autowired
    Planning planning;
    @Autowired
    NightlyRuns runs;

    @Test
    void oneStepAddsNothing() {
        Explanation.View view = explanation.explain();

        assertThat(view.steps()).allMatch(s -> s.fault() == null);
        assertThat(view.steps()).filteredOn(Explanation.StepView::redundant).extracting(Explanation.StepView::step)
                .containsExactly("check-again");
        assertThat(view.summary()).isEqualTo("1 of 3 steps adds nothing: it checks what an earlier team already made"
                + " true.");
    }

    @Test
    void thePlanLeavesItOutAndMakesTheSameReport() {
        assertThat(planning.plan().plan().steps()).extracting(Planning.StepView::action).containsExactly(
                "pkg:pipeline/intake-land-orders@1.0?lang=java", "pkg:pipeline/reporting-sum-by-shop@1.0?lang=java");

        NightlyRuns.RunRecord old = runs.run(NIGHT);
        NightlyRuns.RunRecord planned = planning.run(NIGHT);
        assertThat(old.passes()).isEqualTo(3);
        assertThat(planned.passes()).isEqualTo(2);
        assertThat(planned.report()).as("named by its content").isEqualTo(old.report());
    }

    @Test
    void theReportAddsUpEachShopsOrders() throws IOException {
        // What the report should say, worked out here from the shops' files.
        Map<String, BigDecimal> sales = new TreeMap<>();
        Map<String, Integer> orders = new TreeMap<>();
        try (Stream<Path> files = Files.list(simple().resolve("data/shops/" + NIGHT))) {
            for (Path f : files.toList()) {
                Files.readAllLines(f).stream().skip(1).map(l -> l.split(",")).forEach(o -> {
                    sales.merge(o[1], new BigDecimal(o[4]), BigDecimal::add);
                    orders.merge(o[1], 1, Integer::sum);
                });
            }
        }
        List<String> expected = new ArrayList<>(List.of("day,shop,orders,sales"));
        sales.forEach((shop, sum) -> expected.add(NIGHT + "," + shop + "," + orders.get(shop) + "," + sum));

        assertThat(Files.readAllLines(records.resolve("store").resolve(runs.run(NIGHT).report())))
                .hasSize(7).isEqualTo(expected);
    }
}

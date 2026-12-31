package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Where somebody else answers for the owners, as a tour nobody is asked in does, the record says who. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AnsweredForTest {

    static final String PUBLISH = "publish-1.2";

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;

    @Autowired
    Planning planning;

    @Autowired
    Governance governance;

    @Autowired
    FileCatalogue workshop;

    @Test
    void theRecordNamesWhoeverAnsweredAndTheOwnerTheyAnsweredFor() throws IOException {
        Trials.onTrial(planning, records, workshop);
        DeliveriesTest.WEEK.forEach(runs::run);

        assertThat(governance.approve(PUBLISH, "the tour", "the board").refused()).contains("approve as one of them");
        assertThat(governance.approve(PUBLISH, "cleaning").refused()).isNull();
        Trials.OWNERS.stream().filter(o -> !o.equals("cleaning"))
                .forEach(o -> assertThat(governance.approve(PUBLISH, "the tour", o).refused()).isNull());
        assertThat(governance.approve(PUBLISH, "the tour", "intake").refused()).contains("intake has already approved");

        assertThat(governance.decisions()).extracting(d -> d.by() + " for " + d.as()).containsExactly("cleaning for null",
                "the tour for intake", "the tour for enrichment", "the tour for reporting");

        runs.run("2026-12-12");

        Governance.Decision published = governance.decisions().get(4);
        assertThat(published.kind()).isEqualTo("publish");
        assertThat(published.evidence()).anyMatch(e -> e.startsWith("approved by") && e.endsWith("(the tour answered for them)"));
    }
}

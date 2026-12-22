package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Act 2, slice 4: a night of the month was never run, so nothing goes out until it has been; and nothing was bought. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class VatMissingNightTest {

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("pipeline.records", records::toString);
    }

    @Autowired
    NightlyRuns runs;
    @Autowired
    Books books;
    @Autowired
    Expectations expectations;

    void nights(int from, int to) {
        for (int d = from; d <= to; d++) {
            assertThat(runs.run("2027-02-%02d".formatted(d)).failure()).isNull();
            assertThat(expectations.failure()).isNull();
        }
    }


    @Test
    void halfAMonthIsNeverSentAndFiguresThatAreRightComeBackOnce() {
        runs.run("2027-02-01");
        books.start();
        expectations.start();
        nights(2, 26);
        nights(28, 28);

        assertThat(expectations.view(null).mornings().get(28).noticed()).satisfiesExactly(
                n -> assertThat(n).contains("can't go to the accountant", "2027-02-27"),
                n -> assertThat(n).startsWith("February's VAT figures: in danger, since").contains("nobody can say when",
                        "because the daily sales report for Saturday 27 February is late"));
        assertThat(expectations.vat().missing()).containsExactly("2027-02-27");
        assertThat(expectations.vat().state()).as("whatever time there is").isEqualTo("in_danger");
        assertThat(records.resolve("post/the-accountant")).doesNotExist();

        expectations.mornings("2027-03-03");
        nights(27, 27);
        expectations.mornings("2027-03-12");
        assertThat(expectations.failure()).isNull();
        assertThat(expectations.vat().sent()).isEqualTo("2027-03-04");
        assertThat(expectations.view(null).mornings()).flatExtracting(Expectations.Morning::noticed)
                .as("we were late sending them, so the accountant still has time to say they are taken")
                .noneMatch(n -> n.contains("the accountant has been chased"));
        assertThat(expectations.vat().sentBack()).isEmpty();
        assertThat(expectations.vat().state()).isEqualTo("met");
        assertThat(expectations.vat().lines()).hasSize(6).allSatisfy(l -> assertThat(l.purchases()).isEqualTo("0.00"));
    }
}

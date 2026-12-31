package dev.amorphic.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The answer that a held version would have given can be read, beside the one customers get today. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class HeldAnswerTest {

    /** Wants \u00a3303 back, which a person must decide. */
    static final String TICKET = "T-0645";

    @TempDir
    static Path records;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("agent.env", () -> System.getProperty("agent.env"));
        r.add("agent.records", records::toString);
    }

    @Autowired
    SupportController controller;

    @Test
    void theHeldVersionPromisesWhatTodaysLeavesToAPerson() {
        controller.refine();

        SupportController.OneRun today = controller.run(TICKET, 1, null);
        SupportController.OneRun held = controller.run(TICKET, 1, "policy@1.4");

        assertThat(today.right()).isTrue();
        assertThat(today.with()).isNull();
        assertThat(held.right()).isFalse();
        assertThat(held.answered().decision()).isEqualTo("refund");
        assertThat(held.with()).contains("policy@1.4");
    }

    @Test
    void aVersionTheWorkshopDoesNotHaveIsRefused() {
        assertThatThrownBy(() -> controller.run(TICKET, 1, "policy@9.9")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("policy@9.9");
    }
}

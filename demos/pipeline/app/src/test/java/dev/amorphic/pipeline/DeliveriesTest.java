package dev.amorphic.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Slice 6: the planner's recipe, widened to shadow, delivers beside the teams' for a week of nights; the evidence
 * shows matching reports and facts against its expectation; a forced late night is a breach, noticed by absence, with
 * the live report untouched.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DeliveriesTest {

    static final List<String> WEEK = List.of("2026-12-04", "2026-12-05", "2026-12-06", "2026-12-07", "2026-12-08",
            "2026-12-09", "2026-12-10");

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
    Deliveries deliveries;

    @Autowired
    FileCatalogue workshop;

    /** What ./demo shadow does: the planner adds its recipe, and a person widens it to shadow by hand. */
    void onTrial() throws IOException {
        Planning.Added added = planning.add();
        assertThat(added.recipe()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
        Files.writeString(records.resolve("workshop.yaml"), """

                  - entry: pkg:outcome/daily-sales-report@1.2
                    note: "Widened to shadow by hand, on trial beside 1.1."
                    visibility: { stage: shadow }
                    expectation:
                      quality: [complete, deduplicated]
                      deadline: { chase: "06:00", give-up: "07:00" }
                      happy: [promote]
                      unhappy: [tell-owners, hold]
                      match: { runs: 7 }
                """, StandardOpenOption.APPEND);
        workshop.check();
        assertThat(deliveries.trialRecipe()).hasToString("pkg:outcome/daily-sales-report@1.2");
    }

    @Test
    @Order(1)
    void theBundleDeliversBesideTheTeamsForAWeek() throws IOException {
        onTrial();
        WEEK.forEach(night -> {
            NightlyRuns.RunRecord run = runs.run(night);
            assertThat(run.environment()).isEqualTo("live");
            assertThat(run.shadow()).isNotNull();
            assertThat(run.shadow().environment()).isEqualTo("shadow");
            assertThat(run.shadow().outcome()).isEqualTo("pkg:outcome/daily-sales-report@1.2");
            // The same report, written once: its name is its content's hash.
            assertThat(run.shadow().report()).isEqualTo(run.report());
        });

        Deliveries.View view = deliveries.view(null);

        assertThat(view.location()).isEqualTo("pkg:location/sales-report");
        assertThat(view.nights()).hasSize(7).allSatisfy(n -> {
            assertThat(n.live().state()).isEqualTo("met");
            assertThat(n.live().actions()).containsExactly("deliver");
            assertThat(n.shadow().state()).isEqualTo("met");
            assertThat(n.shadow().actions()).containsExactly("promote");
            assertThat(n.match().sameReport()).isTrue();
            assertThat(n.match().factsMatch()).isTrue();
            assertThat(n.live().dataset()).isNotEqualTo(n.shadow().dataset());
        });
        assertThat(view.nights().get(0).live().dataset())
                .isEqualTo("pkg:dataset/daily-sales-report?id=2026-12-04.1");
        assertThat(view.trial().metInARow()).isEqualTo(7);
        assertThat(view.trial().ready()).isTrue();
    }

    @Test
    @Order(2)
    void aLateNightIsABreachNoticedByAbsence() {
        runs.run("2026-12-12", LocalTime.of(7, 15));

        Deliveries.Night amber = night(deliveries.view(Instant.parse("2026-12-13T06:30:00Z")), "2026-12-12");
        assertThat(amber.live().state()).isEqualTo("met");
        assertThat(amber.shadow().state()).isEqualTo("chasing");
        assertThat(amber.shadow().dataset()).isNull();
        assertThat(amber.shadow().actions()).containsExactly("tell-owners");

        Deliveries.View later = deliveries.view(null);
        Deliveries.Night red = night(later, "2026-12-12");
        assertThat(red.shadow().state()).isEqualTo("breached");
        assertThat(red.shadow().actions()).containsExactly("tell-owners", "hold");
        assertThat(red.shadow().reasons()).singleElement().asString().startsWith("arrived at 07:15");
        // The live report is untouched: live shows the teams' report for the night.
        assertThat(later.shows()).filteredOn(s -> s.environment().equals("live")).singleElement()
                .satisfies(s -> assertThat(s.dataset()).isEqualTo(red.live().dataset()));
        assertThat(later.trial().metInARow()).isZero();
        assertThat(later.trial().ready()).isFalse();
    }

    static Deliveries.Night night(Deliveries.View view, String night) {
        return view.nights().stream().filter(n -> n.night().equals(night)).findFirst().orElseThrow();
    }
}

package dev.amorphic.pipeline;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.CompositionException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /runs?night=} runs the daily sales report for a night; {@code GET /runs} lists every run;
 * {@code GET /explain} reads the report's recipe against its steps' contracts; {@code GET /plan} has the planner plan
 * the report by the catalogue's costs, beside the recipe's cost, and {@code POST /plan/runs?night=} runs the plan's
 * recipe; {@code GET /evidence} compares what runs did with
 * what the catalogue says they cost.
 */
@RestController
class RunController {

    private final NightlyRuns runs;
    private final Explanation explanation;
    private final Planning planning;
    private final Evidence evidence;
    private final Deliveries deliveries;
    private final FileCatalogue workshop;

    RunController(NightlyRuns runs, Explanation explanation, Planning planning, Evidence evidence,
            Deliveries deliveries, FileCatalogue workshop) {
        this.runs = runs;
        this.explanation = explanation;
        this.planning = planning;
        this.evidence = evidence;
        this.deliveries = deliveries;
        this.workshop = workshop;
    }

    /** Adds the plan's recipe to the workshop, private to the planner (slice 6). */
    @PostMapping("/plan/workshop")
    Planning.Added addPlan() {
        return planning.add();
    }

    /** Every night delivered, each judged against its expectation at {@code at} (default: now, or the latest delivery). */
    @GetMapping("/deliveries")
    Deliveries.View deliveries(@RequestParam(required = false) String at) {
        workshop.check();
        try {
            return deliveries.view(at == null ? null : java.time.Instant.parse(at));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("'" + at + "' isn't a time: give one such as 2026-12-13T06:30:00Z");
        }
    }

    @GetMapping("/plan")
    Planning.View plan() {
        return planning.plan();
    }

    @PostMapping("/plan/runs")
    NightlyRuns.RunRecord runPlan(@RequestParam String night) {
        return planning.run(night);
    }

    @GetMapping("/evidence")
    Evidence.View evidence() {
        return evidence.view();
    }

    @GetMapping("/explain")
    Explanation.View explain() {
        return explanation.explain();
    }

    /**
     * Runs the report for a night; a recipe on trial runs beside it. {@code shadow-starts} (such as 07:15) forces a late
     * night: the recipe on trial's run is taken to start then, the morning after.
     */
    @PostMapping("/runs")
    NightlyRuns.RunRecord run(@RequestParam String night,
            @RequestParam(name = "shadow-starts", required = false) String shadowStarts) {
        workshop.check();
        try {
            return runs.run(night, shadowStarts == null ? null : java.time.LocalTime.parse(shadowStarts));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("'" + shadowStarts + "' isn't a time of day: give one such as 07:15");
        }
    }

    @GetMapping("/runs")
    List<NightlyRuns.RunRecord> runs() {
        return runs.runs();
    }

    @ExceptionHandler({IllegalArgumentException.class, CompositionException.class})
    ResponseEntity<Map<String, String>> refused(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }
}

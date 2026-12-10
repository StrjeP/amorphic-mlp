package dev.amorphic.pipeline;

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

    RunController(NightlyRuns runs, Explanation explanation, Planning planning, Evidence evidence) {
        this.runs = runs;
        this.explanation = explanation;
        this.planning = planning;
        this.evidence = evidence;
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

    @PostMapping("/runs")
    NightlyRuns.RunRecord run(@RequestParam String night) {
        return runs.run(night);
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

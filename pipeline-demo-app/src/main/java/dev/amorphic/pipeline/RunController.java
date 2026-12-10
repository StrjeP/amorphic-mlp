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
 * {@code GET /explain} reads the report's recipe against its steps' contracts.
 */
@RestController
class RunController {

    private final NightlyRuns runs;
    private final Explanation explanation;

    RunController(NightlyRuns runs, Explanation explanation) {
        this.runs = runs;
        this.explanation = explanation;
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

package dev.amorphic.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /eval-runs}: how each running version did on the test cases it was sent. An inventory of its own reads it. */
@RestController
class CaseRunsController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final CaseRuns runs;

    CaseRunsController(CaseRuns runs) {
        this.runs = runs;
    }

    @GetMapping(path = "/eval-runs", produces = MediaType.APPLICATION_JSON_VALUE)
    String runs() {
        ArrayNode all = JSON.createArrayNode();
        runs.current().forEach(e -> all.add(e.json()));
        return all.toString();
    }
}

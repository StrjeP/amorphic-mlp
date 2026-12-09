package dev.amorphic.demo;

import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.composer.CompositionException;
import dev.amorphic.composer.Run;
import dev.amorphic.demo.compose.Outcomes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The account report: what an account is worth in one currency. It asks for the account-value outcome; the recipe
 * (load the positions, convert them, add them up) is the catalogue's and the plan the composer's, so the report
 * names no step. It lists the positions from whichever step's output holds them, and each one's value from the
 * last step before the total that gives one amount per position: a fan-out of single conversions, or a batch.
 */
@RestController
class AccountController {

    private static final Logger LOG = LoggerFactory.getLogger(AccountController.class);

    private final Outcomes outcomes;

    AccountController(Outcomes outcomes) {
        this.outcomes = outcomes;
    }

    @GetMapping("/accounts/{account}/value")
    Map<String, Object> value(@PathVariable String account, @RequestParam(defaultValue = "USD") String currency,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId) {
        String id = requestId == null || requestId.isBlank() ? UUID.randomUUID().toString() : requestId;
        Run run = outcomes.accountValue(id, account, currency);
        if (run.failed()) {
            throw new RequestRejectedException(run.failure().reason());
        }

        String to = run.result().path("currency").asText();
        List<Map<String, Object>> positions = positions(run, to);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("account", account);
        body.put("currency", to);
        body.put("total", run.result().path("amount").asText());
        body.put("positions", positions);
        body.put("outcome", run.recipe().address().toString());
        body.put("requestId", id);
        return body;
    }

    private static List<Map<String, Object>> positions(Run run, String to) {
        List<Run.StepRun> steps = run.steps();
        JsonNode held = steps.stream().map(Run.StepRun::output).filter(o -> o != null && o.path("positions").isArray())
                .map(o -> o.path("positions")).findFirst().orElse(null);
        if (held == null) {
            return List.of();
        }
        Run.StepRun converting = null;
        JsonNode values = null;
        for (Run.StepRun s : steps.subList(0, steps.size() - 1)) {
            JsonNode list = s.output() == null ? null : s.output().isArray() ? s.output() : s.output().path("amounts");
            if (list != null && list.isArray() && list.size() == held.size()) {
                converting = s;
                values = list;
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < held.size(); i++) {
            JsonNode p = held.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.path("name").asText());
            m.put("amount", p.path("amount").asText());
            m.put("currency", p.path("currency").asText());
            m.put("value", values == null ? null : values.get(i).path("amount").asText());
            m.put("convertedBy", converting == null ? null : convertedBy(converting, i, p, to));
            out.add(m);
        }
        return out;
    }

    /** What converted position {@code i}: none if it was passed through, already in the report's currency. */
    private static String convertedBy(Run.StepRun s, int i, JsonNode position, String to) {
        boolean converted = s.step().fansOut() ? s.callFor(i).isPresent() : !to.equals(position.path("currency").asText());
        return converted ? s.route().served().resolved().toString() : null;
    }

    @ExceptionHandler(RequestRejectedException.class)
    ResponseEntity<Map<String, String>> rejected(RequestRejectedException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(CompositionException.class)
    ResponseEntity<Map<String, String>> unavailable(CompositionException e) {
        LOG.warn("account value failed", e);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", "account value unavailable: " + e.getMessage()));
    }
}

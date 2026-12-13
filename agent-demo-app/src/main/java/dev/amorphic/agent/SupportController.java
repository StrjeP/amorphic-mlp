package dev.amorphic.agent;

import dev.amorphic.expectation.EvalRunLog;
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
 * {@code POST /runs?ticket=} answers one ticket; {@code GET /evals} runs the eval set;
 * {@code GET /judge} says how far the judge of replies agrees with a person;
 * {@code GET /candidates} says how each version in the workshop compares with the published one, and what the governor says.
 */
@RestController
class SupportController {

    private final Tickets tickets;
    private final Support support;
    private final Evals evals;
    private final Governor governor;
    private final Judge judge;
    private final EvalRunLog evalRuns;

    SupportController(Tickets tickets, Support support, Evals evals, Governor governor, Judge judge,
            EvalRunLog evalRuns) {
        this.tickets = tickets;
        this.support = support;
        this.evals = evals;
        this.governor = governor;
        this.judge = judge;
        this.evalRuns = evalRuns;
    }

    /** @param judged what the judge says of the reply, or null if the decision is wrong or the judge hasn't read it */
    record OneRun(Ticket ticket, Support.Answered answered, boolean right, Judge.Verdict judged) {}

    @PostMapping("/runs")
    OneRun run(@RequestParam("ticket") String id, @RequestParam(name = "run", defaultValue = "1") int run) {
        Ticket ticket = tickets.ticket(id)
                .orElseThrow(() -> new IllegalArgumentException("there is no ticket " + id + "; they are in tickets/eval.yaml"));
        if (run < 1 || run > ticket.runs()) {
            throw new IllegalArgumentException(id + " has " + (ticket.runs() == 1 ? "one run" : ticket.runs() + " runs"));
        }
        Support.Answered answered = support.answer(ticket, run);
        boolean right = answered.matches(ticket.answer());
        return new OneRun(ticket, answered, right,
                right && judge.trusted() ? judge.verdict(ticket, run, answered.given()).orElse(null) : null);
    }

    @GetMapping("/evals")
    Evals.Report evals() {
        return evals.run();
    }

    @GetMapping("/candidates")
    List<Governor.Finding> candidates() {
        return governor.look();
    }

    /** Every eval run kept as evidence, oldest first. */
    @GetMapping("/evidence")
    List<EvalRunLog.Entry> evidence() {
        return evalRuns.entries();
    }

    /** What each version of the judge has shown: how far it agrees with a person. */
    @GetMapping("/judge")
    List<Judge.Evidence> judge() {
        return judge.evidence();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> refused(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }
}

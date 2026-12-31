package dev.amorphic.agent;

import dev.amorphic.addressing.Address;
import dev.amorphic.expectation.EvalRunLog;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /runs?ticket=} answers one ticket ({@code &with=policy@1.4}: by that version from the workshop, which no customer
 * sees); {@code GET /evals} runs the eval set;
 * {@code GET /judge} says how far the judge of replies agrees with a person;
 * {@code GET /candidates} says how each version in the workshop compares with the published one, and what the governor says
 * and proposes; {@code POST /proposals/{id}/approve?by=} approves it ({@code &as=} for an owner), and {@code GET /decisions} lists what was approved.
 * {@code GET /wants} says what the outcome should ask for that the pipeline doesn't do, and what that leads to.
 * {@code POST /deliveries} has the coding agent deliver what was asked for.
 * {@code POST /refinements} has the refiner put its next prompt in the workshop.
 * {@code POST /models/{model}/permission?use=&by=} puts on record that customers' tickets may go to a model.
 * {@code POST /live} answers the live tickets; {@code GET /live/{ticket}} shows the two answers to one, and
 * {@code POST /live/{ticket}/reading?better=&by=} says which is right.
 */
@RestController
class SupportController {

    private final Tickets tickets;
    private final Support support;
    private final Evals evals;
    private final Governor governor;
    private final Wants wants;
    private final Built built;
    private final Refiner refiner;
    private final Judge judge;
    private final EvalRunLog evalRuns;
    private final Live live;
    private final Policy policy;
    private final Models models;
    private final Candidates candidates;

    SupportController(Tickets tickets, Support support, Evals evals, Governor governor, Wants wants, Built built, Refiner refiner, Judge judge,
            EvalRunLog evalRuns, Live live, Policy policy, Models models, Candidates candidates) {
        this.tickets = tickets;
        this.support = support;
        this.evals = evals;
        this.governor = governor;
        this.wants = wants;
        this.built = built;
        this.refiner = refiner;
        this.judge = judge;
        this.evalRuns = evalRuns;
        this.live = live;
        this.policy = policy;
        this.models = models;
        this.candidates = candidates;
    }

    /**
     * @param judged  what the judge says of the reply, or null if the decision is wrong or the judge hasn't read it
     * @param dollars what the models' answers cost
     * @param with    the version from the workshop that answered in place of today's, or null
     */
    record OneRun(Ticket ticket, Support.Answered answered, boolean right, Judge.Verdict judged, double dollars, String with) {}

    @PostMapping("/runs")
    OneRun run(@RequestParam("ticket") String id, @RequestParam(name = "run", defaultValue = "1") int run,
            @RequestParam(name = "with", required = false) String with) {
        Ticket ticket = tickets.ticket(id)
                .orElseThrow(() -> new IllegalArgumentException("there is no ticket " + id + "; they are in tickets/eval.yaml"));
        if (run < 1 || run > ticket.runs()) {
            throw new IllegalArgumentException(id + " has " + (ticket.runs() == 1 ? "one run" : ticket.runs() + " runs"));
        }
        Address version = with == null ? null : governor.inWorkshop(with);
        Support.Answered answered = version == null ? support.answer(ticket, run) : candidates.answer(version, ticket, run);
        boolean right = answered.matches(ticket.answer());
        return new OneRun(ticket, answered, right,
                right && judge.trusted() ? judge.verdict(ticket, run, answered.given()).orElse(null) : null,
                models.dollars(answered.steps()), version == null ? null : version.toString());
    }

    @GetMapping("/evals")
    Evals.Report evals() {
        return evals.run();
    }

    @GetMapping("/candidates")
    List<Governor.Finding> candidates() {
        return governor.look();
    }

    @GetMapping("/wants")
    List<Wants.Want> wants() {
        return wants.look();
    }

    @PostMapping("/deliveries")
    Built.Delivered deliver() {
        return built.deliver();
    }

    @PostMapping("/refinements")
    Refiner.Proposed refine() {
        return refiner.propose();
    }

    @PostMapping("/live")
    Live.Stream live() {
        return live.arrive();
    }

    /**
     * Everything a person needs to say which of two answers to a ticket is right.
     *
     * @param days    since delivery, or null if it hasn't been delivered or there is no order
     * @param policy  every clause, since an answer may be wrong for a clause neither names
     */
    record Two(Ticket ticket, Long days, Live.Arrived answers, List<String> policy) {}

    @GetMapping("/live/{ticket}")
    Two live(@PathVariable("ticket") String id) {
        Ticket ticket = live.ticket(id);
        Live.Arrived answers = live.answers(id)
                .orElseThrow(() -> new IllegalArgumentException(id + " hasn't been answered yet"));
        return new Two(ticket, ticket.days(), answers, policy.clauses());
    }

    @PostMapping("/live/{ticket}/reading")
    Two read(@PathVariable("ticket") String id, @RequestParam("better") String better,
            @RequestParam(name = "by", defaultValue = "you") String by) {
        Live.Better word;
        try {
            word = Live.Better.valueOf(better.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("say new, old, both or neither; not '" + better + "'");
        }
        live.read(id, word, by);
        return live(id);
    }

    @PostMapping("/proposals/{id}/approve")
    Governor.Decision approve(@PathVariable("id") String id, @RequestParam(name = "by", defaultValue = "you") String by,
            @RequestParam(name = "as", required = false) String as) {
        return governor.approve(id, by, as);
    }

    @PostMapping("/models/{model}/permission")
    Governor.Decision permit(@PathVariable("model") String model, @RequestParam("use") String use,
            @RequestParam(name = "by", defaultValue = "you") String by) {
        return governor.permit(model, use, by);
    }

    @GetMapping("/decisions")
    List<Governor.Decision> decisions() {
        return governor.decisions();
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

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> wrong(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
    }
}

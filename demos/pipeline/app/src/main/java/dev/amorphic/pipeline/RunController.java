package dev.amorphic.pipeline;

import com.fasterxml.jackson.databind.JsonNode;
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
    private final FileCatalogue published;
    private final Governance governance;
    private final dev.amorphic.pipeline.steps.TeamSteps steps;
    private final Fixes fixes;
    private final Books books;
    private final Shelves shelves;
    private final Expectations expectations;
    private final Present present;
    private final Shops shops;
    private final Network network;

    RunController(NightlyRuns runs, Explanation explanation, Planning planning, Evidence evidence,
            Deliveries deliveries, FileCatalogue workshop, FileCatalogue published, Governance governance,
            dev.amorphic.pipeline.steps.TeamSteps steps, Fixes fixes, Books books, Shelves shelves,
            Expectations expectations, Present present, Shops shops, Network network) {
        this.network = network;
        this.shops = shops;
        this.present = present;
        this.expectations = expectations;
        this.books = books;
        this.shelves = shelves;
        this.fixes = fixes;
        this.published = published;
        this.governance = governance;
        this.steps = steps;
        this.runs = runs;
        this.explanation = explanation;
        this.planning = planning;
        this.evidence = evidence;
        this.deliveries = deliveries;
        this.workshop = workshop;
    }

    /** What the report's location holds, live and shadow, and every recipe for it (slice 7). */
    @GetMapping("/inventory")
    Deliveries.Inventory inventory() {
        return governance.inventory();
    }

    /** What the governor proposes now. */
    @GetMapping("/proposals")
    List<Governance.Proposal> proposals() {
        List<Governance.Proposal> all = new java.util.ArrayList<>(governance.proposals());
        all.addAll(expectations.proposals());
        return all;
    }

    /** Approves a proposal, as {@code by}; {@code as} is the owner they answer for, if it isn't themselves. */
    @PostMapping("/proposals/{id}/approve")
    ResponseEntity<?> approve(@org.springframework.web.bind.annotation.PathVariable String id,
            @RequestParam(defaultValue = "you") String by, @RequestParam(required = false) String as) {
        Governance.Outcome o = Orders.owns(id) ? expectations.approve(id, by) : governance.approve(id, by, as == null ? by : as);
        return o.refused() == null ? ResponseEntity.ok(o.decisions())
                : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", o.refused()));
    }

    /** Withdraws an owner's approval, with its cause: a wait in progress stops. */
    @PostMapping("/proposals/{id}/withdraw-approval")
    ResponseEntity<?> withdrawApproval(@org.springframework.web.bind.annotation.PathVariable String id,
            @RequestParam String by, @RequestParam(required = false) String why) {
        Governance.Outcome o = governance.withdrawApproval(id, by, why);
        return o.refused() == null ? ResponseEntity.ok(o.decisions())
                : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", o.refused()));
    }

    /** Falls back to the recipe held in shadow, as {@code by}: no proposal needed, recorded with who did it. */
    @PostMapping("/fallback")
    ResponseEntity<?> fallBack(@RequestParam(defaultValue = "you") String by,
            @RequestParam(required = false) String why) {
        Governance.Outcome o = governance.fallBack(by, why);
        return o.refused() == null ? ResponseEntity.ok(o.decisions())
                : ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", o.refused()));
    }

    /** Adds Reporting's refund fix: its step's new version, and the outcome's, on trial in shadow (slice 9). */
    @PostMapping("/fixes/refunds")
    Fixes.Added fixRefunds() {
        return fixes.refunds();
    }

    /** Rebuilds a past night's report with the recipe serving, into shadow, to be compared (slice 9). */
    @PostMapping("/replays")
    NightlyRuns.RunRecord replay(@RequestParam String night) {
        workshop.check();
        published.check();
        return runs.replay(night);
    }

    /** What starting the books did: Stock's part, what is asked of the suppliers and the wholesaler, and what stopped the mornings. */
    record BooksStarted(Books.Started books, List<String> suppliers, String failure) {}

    /**
     * Starts the books (act 2): Stock's step and outcome are published, and nights already staged are added up; and the
     * suppliers are asked for their weekly lists, and the wholesaler can be ordered from.
     */
    @PostMapping("/books")
    BooksStarted startBooks() {
        published.check();
        Books.Started started = books.start();
        List<String> suppliers = expectations.start();
        return new BooksStarted(started, suppliers, expectations.failure());
    }

    /** What is expected, and what each waits for, on the morning of {@code day} (default: the latest). */
    @GetMapping("/expectations")
    Expectations.View expectations(@RequestParam(required = false) String day) {
        return expectations.view(day);
    }

    /** Every expectation that {@code named} names, on each morning it stood differently: how it got to where it is. */
    @GetMapping("/expectations/stories")
    List<Expectations.Story> stories(@RequestParam String named) {
        return expectations.stories(named);
    }

    /** Has the mornings up to {@code until} with no night's work before them, once the shops' files have ended (slice 4). */
    @PostMapping("/mornings")
    Expectations.View mornings(@RequestParam String until) {
        published.check();
        return expectations.mornings(until);
    }

    /** The latest month's VAT figures: the totals we sent, and what the accountant made of them (slice 4). */
    @GetMapping("/vat")
    Vat.View vat() {
        return expectations.vat();
    }

    /** How things stand now, as a graph of what rests on what, in NetworkX's node-link form (slice 6). */
    @GetMapping("/now")
    JsonNode now() {
        return present.graph();
    }

    /** What a site that ranks books asks for, and what we last sent it (slice 5). */
    @GetMapping("/popularity")
    Popularity.View popularity() {
        return expectations.popularity();
    }

    /** Agrees that it may go, as {@code by}: until then nothing leaves. */
    @PostMapping("/popularity")
    Popularity.View agreeToPopularity(@RequestParam(defaultValue = "you") String by) {
        published.check();
        return expectations.agreeToPopularity(by);
    }

    /** The books as the suppliers' lists leave them on the morning of {@code day} (default: the latest). */
    @GetMapping("/book-list")
    BookList.View bookList(@RequestParam(required = false) String day) {
        return expectations.bookList(day);
    }

    /** Each night's sales by book, as they were run. */
    @GetMapping("/books")
    List<Books.Night> books() {
        return books.nights();
    }

    /** What is left on the shelves after {@code night} (default: the latest night added up). */
    @GetMapping("/shelves")
    Shelves.View shelves(@RequestParam(required = false) String night) {
        return shelves.view(night);
    }

    /** The regression cases: rows that differed on purpose, signed off or corrected (slice 9). */
    @GetMapping("/regressions")
    List<Map<String, Object>> regressions() {
        return governance.regressions();
    }

    /** Every decision recorded. */
    @GetMapping("/decisions")
    List<Governance.Decision> decisions() {
        return governance.decisions();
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

    /** How the pipelines rest on one another, on the morning of {@code day} (default: the latest; act 3, slice 1). */
    @GetMapping("/network")
    Network.View network(@RequestParam(required = false) String day) {
        return network.view(day);
    }

    /** Asks every shop for its file each night, from now on (act 3, slice 0). */
    @PostMapping("/shops")
    Shops.Started askShops() {
        published.check();
        return shops.start();
    }

    /**
     * {@code without} names a shop whose file is taken as not having come (act 3).
     *
     * <p>Runs the report for a night; a recipe on trial runs beside it. {@code shadow-starts} (such as 07:15) forces a late
     * night: the recipe on trial's run is taken to start then, the morning after.
     */
    @PostMapping("/runs")
    NightlyRuns.RunRecord run(@RequestParam String night,
            @RequestParam(name = "shadow-starts", required = false) String shadowStarts,
            @RequestParam(name = "fault-in-pass", defaultValue = "false") boolean faultInPass,
            @RequestParam(required = false) String without) {
        workshop.check();
        published.check();
        java.time.LocalTime starts;
        try {
            starts = shadowStarts == null ? null : java.time.LocalTime.parse(shadowStarts);
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException("'" + shadowStarts + "' isn't a time of day: give one such as 07:15");
        }
        if (without != null) {
            shops.withhold(night, without);
        }
        steps.faultInPass(faultInPass);
        try {
            return runs.run(night, starts);
        } finally {
            steps.faultInPass(false);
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

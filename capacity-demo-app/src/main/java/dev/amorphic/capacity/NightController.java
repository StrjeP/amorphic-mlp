package dev.amorphic.capacity;

import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Runs nights, and says how they went and how full the disk is. */
@RestController
class NightController {

    private final Nights nights;
    private final Disk disk;
    private final Governor governor;
    private final Holdings holdings;
    private final Uses uses;
    private final Deletions deletions;
    private final Store store;
    private final Proposals proposals;
    private final Standing standing;
    private final Memory memory;
    private final Programs programs;

    NightController(Nights nights, Disk disk, Governor governor, Holdings holdings, Uses uses, Deletions deletions,
            Store store, Proposals proposals, Standing standing, Memory memory,
            Programs programs) {
        this.nights = nights;
        this.disk = disk;
        this.governor = governor;
        this.holdings = holdings;
        this.uses = uses;
        this.deletions = deletions;
        this.store = store;
        this.proposals = proposals;
        this.standing = standing;
        this.memory = memory;
        this.programs = programs;
    }

    /** Runs the next night, or every night up to {@code until}. */
    @PostMapping("/nights")
    List<Nights.Night> run(@RequestParam(required = false) String until) {
        return until == null ? List.of(nights.run()) : nights.until(LocalDate.parse(until));
    }

    @GetMapping("/nights")
    List<Nights.Night> all() {
        return nights.all();
    }

    @GetMapping("/disk")
    Disk.Usage disk() {
        return disk.usage();
    }

    /** What has moved to slower storage, and what that storage is like. */
    @GetMapping("/slower-storage")
    Store.Kept slower() {
        return store.slower();
    }

    /** Each kind of data on the disk, and what its specification says may be done with it, after the last night run. */
    @GetMapping("/data")
    Holdings.View data() {
        return holdings.view(nights.next().minusDays(1));
    }

    /** What the governor says now: where the disk is heading, since when it has said so, and the line it draws. */
    @GetMapping("/forecast")
    Governor.Says forecast() {
        return governor.says().orElseThrow(() -> new IllegalStateException("no night has run yet, so nothing is measured"));
    }

    /** What the governor says of the customers' report's memory: an empty object before it has run. */
    @GetMapping("/memory")
    Object memory() {
        return memory.says().<Object>map(s -> s).orElse(Map.of());
    }

    /** Starts the customers' report, from the next night on. */
    @PostMapping("/outcomes/customer-spend/start")
    Map<String, Object> start(@RequestParam String by) {
        synchronized (nights) {
            proposals.startCustomers(by, nights.next());
            return Map.of("from", nights.next(), "limit", memory.limit(Memory.FIRST));
        }
    }

    /** The ways out when the customers' report runs short of memory: what is on trial, proposed or turned down. */
    @GetMapping("/programs")
    Programs.View programs() {
        synchronized (nights) {
            return programs.view();
        }
    }

    @GetMapping("/programs/decisions")
    List<Programs.Decision> programDecisions() {
        return programs.decisions();
    }

    /** Approves a trial, or that the one on trial takes over. No night runs meanwhile. */
    @PostMapping("/programs/{id}/approve")
    Programs.Decision approveProgram(@PathVariable String id, @RequestParam String by) {
        synchronized (nights) {
            return programs.approve(id, by);
        }
    }

    @PostMapping("/programs/{id}/decline")
    Programs.Decision declineProgram(@PathVariable String id, @RequestParam String by,
            @RequestParam(required = false) String why) {
        synchronized (nights) {
            return programs.decline(id, by, why);
        }
    }

    /** An item by its name, such as the working copies for a night: what is there, or what became of it. */
    @GetMapping("/data/{dataset}/{item}")
    Deletions.Found item(@PathVariable String dataset, @PathVariable String item) {
        return deletions.find(Address.of("dataset", dataset), item);
    }

    /** Reserves an item, so it isn't deleted until it is released. */
    @PostMapping("/data/{dataset}/{item}/reservation")
    Uses.Reservation reserve(@PathVariable String dataset, @PathVariable String item, @RequestParam String by,
            @RequestParam String why) {
        synchronized (nights) {
            return uses.reserve(Address.of("dataset", dataset), item, by, why);
        }
    }

    @DeleteMapping("/data/{dataset}/{item}/reservation")
    Uses.Reservation release(@PathVariable String dataset, @PathVariable String item, @RequestParam String by) {
        synchronized (nights) {
            return uses.release(Address.of("dataset", dataset), item, by);
        }
    }

    @GetMapping("/proposals")
    List<Proposals.Proposal> proposals() {
        return proposals.now().stream().toList();
    }

    /** Approves a proposal: {@code by} is who, {@code as} the owner they answer for, or in-charge. With {@code always},
     * the same kind of change is approved from now on. No night runs meanwhile. */
    @PostMapping("/proposals/{id}/approve")
    Proposals.Decision approve(@PathVariable String id, @RequestParam String by, @RequestParam String as,
            @RequestParam(defaultValue = "false") boolean always) {
        synchronized (nights) {
            return proposals.approve(id, by, as, always);
        }
    }

    /** What is approved in advance, and where the disk is heading with it. */
    @GetMapping("/standing")
    Standing.View standing() {
        synchronized (nights) {
            return standing.view();
        }
    }

    /** Takes back an approval given in advance, so the governor asks again. */
    @DeleteMapping("/standing/{id}")
    Standing.Given takeBack(@PathVariable String id, @RequestParam String by) {
        synchronized (nights) {
            return standing.takeBack(id, by, nights.next().minusDays(1));
        }
    }

    /** Undoes a move: brings back to the disk what it took to slower storage. */
    @PostMapping("/proposals/{id}/undo")
    Proposals.Decision undo(@PathVariable String id, @RequestParam String by) {
        synchronized (nights) {
            return proposals.undo(id, by);
        }
    }

    /** What the governor has to ask, because nobody has said. */
    @GetMapping("/questions")
    List<Proposals.Question> questions() {
        synchronized (nights) {
            return proposals.question().stream().toList();
        }
    }

    /** Says what a kind of data is and needs: {@code by} is who says so, {@code owner} whose the data is. */
    @PostMapping("/questions/{dataset}/answer")
    Proposals.Decision answer(@PathVariable String dataset, @RequestParam String by, @RequestParam String owner,
            @RequestParam String keep, @RequestParam(required = false) String quick, @RequestParam String description) {
        synchronized (nights) {
            return proposals.answer(Address.of("dataset", dataset), by, owner, keep, quick, description);
        }
    }

    @GetMapping("/decisions")
    List<Proposals.Decision> decisions() {
        return proposals.decisions();
    }

    @ExceptionHandler(DateTimeParseException.class)
    ResponseEntity<Map<String, String>> notADate(DateTimeParseException e) {
        return refused("'" + e.getParsedString() + "' isn't a night: give a date, such as 2026-12-05");
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    ResponseEntity<Map<String, String>> wrong(RuntimeException e) {
        return refused(e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> refused(String why) {
        return ResponseEntity.badRequest().body(Map.of("error", why));
    }
}

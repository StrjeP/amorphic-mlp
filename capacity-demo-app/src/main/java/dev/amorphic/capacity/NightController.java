package dev.amorphic.capacity;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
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

    NightController(Nights nights, Disk disk, Governor governor, Holdings holdings) {
        this.nights = nights;
        this.disk = disk;
        this.governor = governor;
        this.holdings = holdings;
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

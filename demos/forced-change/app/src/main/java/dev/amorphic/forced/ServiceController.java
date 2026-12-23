package dev.amorphic.forced;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ServiceController {

    record Shown(String name, String faces) {
    }

    private final Services services;

    private final Notices notices;

    private final Trials trials;

    private final Patching patching;

    private final Planning planning;

    private final Governor governor;

    private final WaysOut ways;

    private final Took took;

    private final Hole hole;

    ServiceController(Services services, Notices notices, Trials trials, Patching patching, Planning planning,
            Governor governor, WaysOut ways, Took took, Hole hole) {
        this.hole = hole;
        this.took = took;
        this.ways = ways;
        this.governor = governor;
        this.planning = planning;
        this.services = services;
        this.notices = notices;
        this.trials = trials;
        this.patching = patching;
    }

    @PostMapping("/rewrites")
    Patching.Listed writeRewrite() throws IOException {
        return patching.write();
    }

    @PostMapping("/rewrites/prove")
    Patching.Listed proveRewrite() throws IOException {
        return patching.prove();
    }

    @PostMapping("/rewrites/approve")
    Patching.Listed approveRewrite(@RequestParam String by) throws IOException {
        return patching.approve(by);
    }

    @PostMapping("/rewrites/apply/{service}")
    Patching.Listed applyRewrite(@PathVariable String service) throws IOException {
        return patching.apply(service);
    }

    @PostMapping("/rewrites/withdraw/{service}")
    Patching.Withdrawn withdrawRewrite(@PathVariable String service, @RequestParam String by) throws IOException {
        return patching.withdraw(service, by);
    }

    @PostMapping("/rewrites/again")
    List<Patching.Again> again() throws IOException {
        return patching.again();
    }

    /** The ways out for a service nothing here can patch, and what each costs. */
    @GetMapping("/ways/{service}")
    WaysOut.Ways ways(@PathVariable String service) throws IOException {
        return ways.of(service);
    }

    @PostMapping("/ways/{service}/{way}")
    WaysOut.Choice choose(@PathVariable String service, @PathVariable String way, @RequestParam String by,
            @RequestParam(required = false) LocalDate until) throws IOException {
        return ways.choose(service, way, until, by);
    }

    /** What it all took: when each service was made safe and by whom, and what the AI's work cost. */
    @GetMapping("/took/{notice}")
    Took.Summary took(@PathVariable String notice) throws IOException {
        return took.look(notice);
    }

    /** The hole itself, tried on whatever serves now. */
    @PostMapping("/hole/{notice}")
    Hole.Tries hole(@PathVariable String notice) throws IOException {
        return hole.serving(notice);
    }

    /** The hole itself, tried on each build of one service. */
    @PostMapping("/hole/{notice}/{service}")
    Hole.Tries hole(@PathVariable String notice, @PathVariable String service) throws IOException {
        return hole.service(notice, service);
    }

    /** Every use of a rewrite done again, and whether it gives the build that was written down. */
    @PostMapping("/audit")
    Patching.Audit audit() throws IOException {
        return patching.audit();
    }

    /** Where each service stands today, and what another day of holding costs. */
    @GetMapping("/today/{notice}")
    Governor.Look today(@PathVariable String notice) throws IOException {
        return governor.look(notice);
    }

    @GetMapping("/rewrites")
    List<Patching.Listed> rewrites() throws IOException {
        return patching.all();
    }

    @GetMapping("/trials")
    List<Trials.Trial> trials() throws IOException {
        return trials.all();
    }

    @PostMapping("/trials/{service}/replay")
    Trials.Trial replay(@PathVariable String service) throws IOException {
        return trials.replay(service);
    }

    @PostMapping("/trials/{service}/take-over")
    Trials.Decision takeOver(@PathVariable String service, @RequestParam String by) throws IOException {
        return patching.takeOver(service, by);
    }

    @GetMapping("/plan/{notice}")
    Planning.Planned plan(@PathVariable String notice) throws IOException {
        return planning.plan(notice);
    }

    @GetMapping("/builds")
    List<Notices.Running> builds() {
        return notices.running();
    }

    @GetMapping("/notices/{name}")
    Notices.Found notice(@PathVariable String name) throws IOException {
        return notices.find(name);
    }

    @GetMapping("/services")
    List<Shown> services() {
        return services.all().stream().map(s -> new Shown(s.name(), s.faces())).toList();
    }

    @PostMapping("/services/{name}")
    Map<String, String> answer(@PathVariable String name, @RequestBody List<String> request) {
        return Map.of("answer", services.service(name).answer(request));
    }

    @PostMapping("/days/{day}")
    Trials.Day day(@PathVariable LocalDate day) throws IOException {
        return trials.day(day);
    }

    @PostMapping("/cases")
    List<Services.Sent> cases() throws IOException {
        return trials.cases();
    }

    @PostMapping("/cases/{service}")
    Trials.Added addCase(@PathVariable String service, @RequestBody List<String> request, @RequestParam String by)
            throws IOException {
        return trials.addCase(service, request, by);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> refused(IllegalArgumentException refused) {
        return Map.of("error", refused.getMessage());
    }
}

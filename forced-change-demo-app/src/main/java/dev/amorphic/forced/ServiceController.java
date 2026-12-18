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

    ServiceController(Services services, Notices notices, Trials trials, Patching patching, Planning planning) {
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

    @PostMapping("/rewrites/apply/{service}")
    Patching.Listed applyRewrite(@PathVariable String service) throws IOException {
        return patching.apply(service);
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
        return trials.takeOver(service, by);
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
        return services.cases();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> refused(IllegalArgumentException refused) {
        return Map.of("error", refused.getMessage());
    }
}

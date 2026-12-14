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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ServiceController {

    record Shown(String name, String faces) {
    }

    private final Services services;

    private final Notices notices;

    ServiceController(Services services, Notices notices) {
        this.services = services;
        this.notices = notices;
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
    List<Services.Sent> day(@PathVariable LocalDate day) throws IOException {
        return services.day(day);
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

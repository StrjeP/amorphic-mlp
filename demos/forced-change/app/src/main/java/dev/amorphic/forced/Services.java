package dev.amorphic.forced;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.builds.Build;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** The shop's services, each running from a build of its own. */
final class Services {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    /** The order the shop's services are told in: those customers reach first. */
    private static final List<String> FACES = List.of("customers", "staff", "warehouse");

    /** A service as declared in services/NAME/service.yaml: its version, who uses it, what answers and what it asks for. */
    record Declared(String version, String faces, @JsonProperty("class") String type, List<String> uses) {
    }

    record Service(String name, String faces, Build build, Method answering) {

        String answer(List<String> request) {
            try {
                return (String) answering.invoke(null, request);
            } catch (InvocationTargetException thrown) {
                return "failed: " + thrown.getCause().getClass().getSimpleName();
            } catch (IllegalAccessException refused) {
                throw new IllegalStateException(refused);
            }
        }
    }

    /** One request answered other than it should have been. */
    record Wrong(List<String> request, String should, String was) {
    }

    /** @param byHand requests the service didn't answer and didn't get wrong: it said so, or is off, and somebody does them */
    record Sent(String service, String faces, int requests, List<Wrong> wrong, int byHand) {
    }

    /** What a service answers when it can't do something and a person must. */
    static final String BY_HAND = "WRITE BY HAND";

    private final Path env;
    private final Builds building;
    private final Map<String, Service> services = new LinkedHashMap<>();
    /** Services somebody turned off. They keep their place, and run nothing. */
    private final Set<String> off = new HashSet<>();

    private Services(Path env, Builds building) {
        this.env = env;
        this.building = building;
    }

    static Services start(Path env, Path builds) throws IOException {
        List<Path> declared;
        try (Stream<Path> found = Files.list(env.resolve("services"))) {
            declared = found.filter(Files::isDirectory).toList();
        }
        var services = new Services(env, new Builds(env, builds));
        List<Service> all = new ArrayList<>();
        for (Path folder : declared) {
            String name = folder.getFileName().toString();
            all.add(services.load(name, folder, name));
        }
        all.sort(java.util.Comparator.<Service>comparingInt(s -> FACES.indexOf(s.faces())).thenComparing(Service::name));
        all.forEach(services::serve);
        return services;
    }

    /**
     * Builds a service from a folder holding its service.yaml and src, and loads it. It serves nothing until
     * {@link #serve} says so.
     */
    Service load(String name, Path folder, String into) throws IOException {
        Declared service = YAML.readValue(folder.resolve("service.yaml").toFile(), Declared.class);
        List<Path> build = building.build(name, service.version(), service.uses(), folder.resolve("src"), into);
        try {
            Method answering = Builds.load(build).loadClass(service.type()).getMethod("answer", List.class);
            return new Service(name, service.faces(), Build.read(build.get(0), build.subList(1, build.size())), answering);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException(name + " has no " + service.type() + ".answer(List)", missing);
        }
    }

    /** From now on this build answers for its service. */
    void serve(Service service) {
        off.remove(service.name());
        services.put(service.name(), service);
    }

    /** From now on nothing answers for this service. */
    void turnOff(String name) {
        service(name);
        off.add(name);
    }

    List<String> off() {
        return services.keySet().stream().filter(off::contains).toList();
    }

    String faces(String name) {
        return services.get(name).faces();
    }

    /** A service's build from before the notice, whatever serves now. */
    Service original(String name) throws IOException {
        return load(name, env.resolve("services").resolve(name), "original-" + name);
    }

    /** An older version of a service that was kept, or null. It serves nothing until {@link #serve} says so. */
    Service older(String name) throws IOException {
        Path folder = env.resolve("services").resolve(name).resolve("older");
        return Files.isDirectory(folder) ? load(name, folder, "older-" + name) : null;
    }

    Builds builds() {
        return building;
    }

    List<Service> all() {
        return services.values().stream().filter(service -> !off.contains(service.name())).toList();
    }

    Service service(String name) {
        Service service = services.get(name);
        if (service == null) {
            throw new IllegalArgumentException("There is no service " + name);
        }
        if (off.contains(name)) {
            throw new IllegalArgumentException(name + " is turned off");
        }
        return service;
    }

    /** A day's requests to one service, without their right answers. */
    List<List<String>> requests(String name, String day) throws IOException {
        return requests(env.resolve("requests").resolve(day).resolve(name + ".tsv"));
    }

    static List<List<String>> requests(Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("There are no requests in " + file);
        }
        return Files.readAllLines(file).stream().map(line -> {
            List<String> fields = Arrays.asList(line.split("\t"));
            return List.copyOf(fields.subList(0, fields.size() - 1));
        }).toList();
    }

    /** Sends every service a day's requests. */
    List<Sent> day(LocalDate day) throws IOException {
        List<Sent> sent = new ArrayList<>();
        for (Service service : services.values()) {
            if (off.contains(service.name())) {
                int asked = requests(service.name(), day.toString()).size();
                sent.add(new Sent(service.name(), service.faces(), asked, List.of(), asked));
                continue;
            }
            sent.add(send(service, env.resolve("requests").resolve(day.toString()).resolve(service.name() + ".tsv")));
        }
        return sent;
    }

    /** Sends every service its recorded cases. */
    List<Sent> cases(Cases cases) throws IOException {
        List<Sent> sent = new ArrayList<>();
        for (Service service : all()) {
            List<Cases.Case> its = cases.of(service.name());
            List<Wrong> wrong = new ArrayList<>();
            int byHand = 0;
            for (Cases.Case one : its) {
                String was = service.answer(one.request());
                if (was.equals(BY_HAND)) {
                    byHand++;
                } else if (!was.equals(one.answer())) {
                    wrong.add(new Wrong(one.request(), one.answer(), was));
                }
            }
            sent.add(new Sent(service.name(), service.faces(), its.size(), wrong, byHand));
        }
        return sent;
    }

    /** The days there are requests for, up to and including {@code last}, oldest first. */
    List<LocalDate> daysTo(LocalDate last) throws IOException {
        try (Stream<Path> found = Files.list(env.resolve("requests"))) {
            return found.map(day -> day.getFileName().toString())
                    .filter(day -> day.matches("\\d{4}-\\d{2}-\\d{2}"))
                    .map(LocalDate::parse).filter(day -> !day.isAfter(last)).sorted().toList();
        }
    }

    /** Each line of the file is a request's fields, then the right answer, separated by tabs. */
    private static Sent send(Service service, Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("There are no requests in " + file);
        }
        List<Wrong> wrong = new ArrayList<>();
        int byHand = 0;
        List<String> lines = Files.readAllLines(file);
        for (String line : lines) {
            List<String> fields = Arrays.asList(line.split("\t"));
            List<String> request = fields.subList(0, fields.size() - 1);
            String should = fields.get(fields.size() - 1);
            String was = service.answer(request);
            if (was.equals(BY_HAND)) {
                byHand++;
            } else if (!was.equals(should)) {
                wrong.add(new Wrong(List.copyOf(request), should, was));
            }
        }
        return new Sent(service.name(), service.faces(), lines.size(), wrong, byHand);
    }
}

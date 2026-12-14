package dev.amorphic.forced;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The shop's services, each running from a build of its own. */
final class Services {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    /** The order the shop's services are told in: those customers reach first. */
    private static final List<String> FACES = List.of("customers", "staff", "warehouse");

    /** A service as declared in services/NAME/service.yaml: who uses it, what answers, and the libraries it uses. */
    record Declared(String faces, @JsonProperty("class") String type, List<String> uses) {
    }

    record Service(String name, String faces, List<String> uses, List<String> contains, Method answering) {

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

    record Sent(String service, String faces, int requests, List<Wrong> wrong) {
    }

    private final Path env;
    private final Map<String, Service> services;

    private Services(Path env, Map<String, Service> services) {
        this.env = env;
        this.services = services;
    }

    static Services start(Path env, Path builds) throws IOException {
        List<Path> declared;
        try (Stream<Path> found = Files.list(env.resolve("services"))) {
            declared = found.filter(Files::isDirectory).toList();
        }
        var building = new Builds(env, builds);
        List<Service> all = new ArrayList<>();
        for (Path folder : declared) {
            String name = folder.getFileName().toString();
            Declared service = YAML.readValue(folder.resolve("service.yaml").toFile(), Declared.class);
            List<Path> build = building.build(name, service.uses());
            try {
                Method answering = Builds.load(build).loadClass(service.type()).getMethod("answer", List.class);
                all.add(new Service(name, service.faces(), service.uses(),
                        build.stream().skip(1).map(jar -> jar.getFileName().toString().replace(".jar", "")).toList(),
                        answering));
            } catch (ReflectiveOperationException missing) {
                throw new IllegalStateException(name + " has no " + service.type() + ".answer(List)", missing);
            }
        }
        all.sort(java.util.Comparator.<Service>comparingInt(s -> FACES.indexOf(s.faces())).thenComparing(Service::name));
        Map<String, Service> byName = new LinkedHashMap<>();
        all.forEach(service -> byName.put(service.name(), service));
        return new Services(env, byName);
    }

    List<Service> all() {
        return List.copyOf(services.values());
    }

    Service service(String name) {
        Service service = services.get(name);
        if (service == null) {
            throw new IllegalArgumentException("There is no service " + name);
        }
        return service;
    }

    /** Sends every service a day's requests. */
    List<Sent> day(LocalDate day) throws IOException {
        List<Sent> sent = new ArrayList<>();
        for (Service service : services.values()) {
            sent.add(send(service, env.resolve("requests").resolve(day.toString()).resolve(service.name() + ".tsv")));
        }
        return sent;
    }

    /** Sends every service its recorded cases. */
    List<Sent> cases() throws IOException {
        List<Sent> sent = new ArrayList<>();
        for (Service service : services.values()) {
            sent.add(send(service, env.resolve("services").resolve(service.name()).resolve("cases.tsv")));
        }
        return sent;
    }

    /** Each line of the file is a request's fields, then the right answer, separated by tabs. */
    private static Sent send(Service service, Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new IllegalArgumentException("There are no requests in " + file);
        }
        List<Wrong> wrong = new ArrayList<>();
        List<String> lines = Files.readAllLines(file);
        for (String line : lines) {
            List<String> fields = Arrays.asList(line.split("\t"));
            List<String> request = fields.subList(0, fields.size() - 1);
            String should = fields.get(fields.size() - 1);
            String was = service.answer(request);
            if (!was.equals(should)) {
                wrong.add(new Wrong(List.copyOf(request), should, was));
            }
        }
        return new Sent(service.name(), service.faces(), lines.size(), wrong);
    }
}

package dev.amorphic.forced;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.amorphic.addressing.Address;
import dev.amorphic.builds.Build;
import dev.amorphic.builds.Notice;
import dev.amorphic.builds.Part;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/** The notices that have arrived, and what each says about what is running now. */
final class Notices {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    /** A notice as written in notices/NAME.yaml. */
    record Written(List<String> affects, String fixed, String arrived, String by, String says) {
    }

    /** A running build and the libraries inside it. */
    record Running(String service, String build, List<String> contains) {
    }

    /** One library on the way in. */
    record Step(String library, String supplier) {
    }

    record Containing(String service, String faces, String build, List<Step> way) {
    }

    record Found(String says, String fixed, String arrived, String by, List<Containing> contain, List<String> clear) {
    }

    private final Path folder;
    private final Services services;

    Notices(Path folder, Services services) {
        this.folder = folder;
        this.services = services;
    }

    List<Running> running() {
        return services.all().stream()
                .map(service -> new Running(service.name(), shortly(service.build()),
                        service.build().contains().stream().map(part -> words(part.address())).sorted().toList()))
                .toList();
    }

    /** What a notice says about what is running now. */
    Found find(String name) throws IOException {
        return find(name, services.all());
    }

    Found find(String name, List<Services.Service> about) throws IOException {
        Path file = folder.resolve(name + ".yaml");
        if (!name.matches("[a-z0-9-]+") || !Files.exists(file)) {
            throw new IllegalArgumentException("There is no notice " + name);
        }
        Written written = YAML.readValue(file.toFile(), Written.class);
        var notice = new Notice(name, written.affects().stream().map(Address::parse).toList(),
                Address.parse(written.fixed()), LocalDate.parse(written.arrived()), LocalDate.parse(written.by()),
                written.says());
        List<Notice.Exposed> exposed = notice.exposed(about.stream().map(Services.Service::build).toList());
        List<Containing> contain = exposed.stream()
                .map(one -> {
                    String service = one.build().realises().name();
                    return new Containing(service, services.faces(service), shortly(one.build()),
                            one.way().stream().map(Notices::step).toList());
                })
                .toList();
        List<String> clear = about.stream()
                .map(Services.Service::name)
                .filter(service -> contain.stream().noneMatch(one -> one.service().equals(service)))
                .toList();
        return new Found(notice.says(), words(notice.fixed()), written.arrived(), written.by(), contain, clear);
    }

    private static Step step(Part part) {
        return new Step(words(part.address()), part.supplier());
    }

    private static String words(Address library) {
        return library.name() + " " + library.version().map(Object::toString).orElse("");
    }

    /** Enough of the hash to tell builds apart when read by a person. */
    private static String shortly(Build build) {
        return build.hash().substring(0, 8);
    }
}

package dev.amorphic.demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The demo's catalogue as it is from step 1b on: {@code run/catalogue.yaml}, and then version 1.1 of the specification and
 * Java 1.1, which the story adds as it goes ({@code run/changes}). As an initializer, it has the app under test start with it.
 */
public final class LaterCatalogue implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Path RUN = Path.of("../run");

    /** A new copy, with the files it names, for a test to write to. */
    public static Path copy() {
        try {
            Path dir = Files.createTempDirectory("published");
            for (String folder : List.of("schemas", "cases")) {
                Files.createDirectories(dir.resolve(folder));
                try (var files = Files.list(RUN.resolve(folder))) {
                    for (Path f : files.toList()) {
                        Files.copy(f, dir.resolve(folder).resolve(f.getFileName()));
                    }
                }
            }
            return Files.writeString(dir.resolve("catalogue.yaml"), String.join("\n",
                    Files.readString(RUN.resolve("catalogue.yaml")), Files.readString(RUN.resolve("changes/spec-1.1.yaml")),
                    Files.readString(RUN.resolve("changes/java-1.1.yaml"))));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void initialize(ConfigurableApplicationContext app) {
        TestPropertyValues.of("amorphic.catalogue=" + copy()).applyTo(app);
    }
}

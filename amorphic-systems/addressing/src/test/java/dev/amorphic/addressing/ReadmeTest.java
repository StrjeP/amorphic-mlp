package dev.amorphic.addressing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: its code is the code below, and its answers are what that code gives. */
class ReadmeTest {

    record Known(Address address, boolean isWithdrawn) implements Candidate {}

    static Known known(String address, boolean withdrawn) {
        return new Known(Address.parse(address), withdrawn);
    }

    static String ask(String address) {
        List<Known> known = List.of(
                known("pkg:kitchen/bake@1.0", false),
                known("pkg:kitchen/bake@1.1", false),
                known("pkg:kitchen/bake@1.2", true),    // withdrawn: it burnt the crust
                known("pkg:kitchen/bake@2.0", false));

        return switch (Resolver.resolve(Address.parse(address), known, Preference.HIGHEST_VERSION)) {
            case Resolution.Resolved<Known> found -> found.candidate().address() + found.warnings().stream()
                    .map(w -> "\n    warning: " + w).collect(Collectors.joining());
            case Resolution.NoMatch<Known> none -> none.reason();
        };
    }

    @Test
    void thePageShowsWhatTheResolverAnswers() throws IOException {
        String answers = Stream.of("pkg:kitchen/bake", "pkg:kitchen/bake@1.*", "pkg:kitchen/bake@1.2", "pkg:kitchen/bake@3.*")
                .map(a -> a + "\n    " + ask(a)).collect(Collectors.joining("\n"));

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + answers + "\n```");
    }

    @Test
    void thePagesCodeIsTheCodeAbove() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String code = page.substring(page.indexOf("```java\n") + 8);
        List<String> above = Files.readAllLines(Path.of("src/test/java/dev/amorphic/addressing/ReadmeTest.java")).stream()
                .map(String::strip).toList();

        assertThat(code.substring(0, code.indexOf("```")).lines().map(String::strip)).isNotEmpty().isSubsetOf(above);
    }
}

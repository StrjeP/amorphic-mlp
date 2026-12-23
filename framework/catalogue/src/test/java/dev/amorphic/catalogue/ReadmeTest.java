package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the example in README.md true: the catalogue on the page is read, and must give the answers the page shows. */
class ReadmeTest {

    @TempDir
    Path dir;

    @Test
    void thePagesCatalogueGivesThePagesAnswers() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String yaml = page.substring(page.indexOf("```yaml\n") + 8);
        yaml = yaml.substring(0, yaml.indexOf("```"));
        Path store = dir.resolve("catalogue.yaml");
        Files.writeString(store, yaml);

        try (FileCatalogue kitchen = new FileCatalogue(store, Address.parse("pkg:catalogue/kitchen"), Clock.systemUTC(), Runnable::run)) {
            String answers = Stream.of("pkg:kitchen/bake@1.*", "pkg:kitchen/bake@1.1")
                    .map(a -> a + "\n    " + answer(kitchen.lookup(Lookup.of(Address.parse(a))))).collect(Collectors.joining("\n"));
            assertThat(page).contains("```text\n" + answers + "\n```");

            // Taking the withdrawal back out of the file is refused, and what was known is still served.
            Files.writeString(store, yaml.substring(0, yaml.lastIndexOf("  - entry:")));
            assertThat(kitchen.check()).isFalse();
            assertThat(page).contains("```text\n" + kitchen.health().problem() + "\n```");
        }
    }

    private static String answer(Answer a) {
        return a.chosen() + a.warnings().stream().map(w -> "\n    warning: " + w).collect(Collectors.joining());
    }
}

package dev.amorphic.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.inventory.Instances;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The service can be given the file that says which instances there are, and works without it. */
class DeclaredInstancesTest {

    @TempDir
    Path dir;

    @Test
    void theFileIsReadIfThereIsOneToRead() throws Exception {
        Path file = dir.resolve("instances.yaml");
        Files.writeString(file, """
                instances:
                  - address: pkg:instance/paris
                    realises: pkg:kitchen/lasagne@1.0
                    handle: http://paris
                """);
        assertThat(InventoryServiceApplication.declared(file.toString()).declared()).singleElement()
                .satisfies(d -> assertThat(d.handle()).isEqualTo("http://paris"));
        assertThat(InventoryServiceApplication.declared(" ")).isEqualTo(Instances.NONE);
    }
}

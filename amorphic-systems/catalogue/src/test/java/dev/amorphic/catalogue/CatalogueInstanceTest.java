package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A catalogue holds what things are. A running greeter is found by the inventory, never in the catalogue. */
class CatalogueInstanceTest {

    @TempDir
    Path dir;

    @Test
    void aRunningInstanceIsNoEntry() throws Exception {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, """
                changes:
                  - entry: pkg:instance/greeter-1
                    about: { description: The greeter that is running. }
                """);

        assertThatThrownBy(() -> CatalogueLog.read(file).fold(Address.parse("pkg:catalogue/front-desk")))
                .hasMessageContaining("names a running instance");
    }
}

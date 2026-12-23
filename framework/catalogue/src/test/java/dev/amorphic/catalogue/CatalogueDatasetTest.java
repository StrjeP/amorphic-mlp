package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A kind of data is an entry that says whose it is and what it needs: a kitchen's leftovers. */
class CatalogueDatasetTest {

    @TempDir
    Path dir;

    private CatalogueCopy read(String changes) throws IOException {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, "changes:\n" + changes);
        return CatalogueLog.read(file).fold(Address.parse("pkg:catalogue/kitchen"));
    }

    @Test
    void aDatasetSaysWhoseItIsAndHowLongItIsKeptAndItsOwnerMayChangeTheirMind() throws IOException {
        Entry leftovers = read("""
                  - entry: pkg:dataset/leftovers
                    about: { description: What dinner left., owner: kitchen }
                    retention: { keep: P3D }
                  - entry: pkg:dataset/leftovers
                    retention: { keep: P2D, rebuild: { from: [pkg:dataset/larder] } }
                """).entries().stream().filter(e -> e.address().equals(Address.parse("pkg:dataset/leftovers")))
                .findFirst().orElseThrow();

        assertThat(leftovers.kind()).isEqualTo(Aspects.Kind.DATASET);
        assertThat(leftovers.aspects().get("about").body().path("owner").asText()).isEqualTo("kitchen");
        assertThat(leftovers.aspects().get("retention").body().path("keep").asText()).isEqualTo("P2D");
    }

    @Test
    void aPeriodInWordsIsRefused() {
        for (String keep : new String[] {"a week", "P", "PT5H", "7D"}) {
            assertThatThrownBy(() -> read("""
                      - entry: pkg:dataset/leftovers
                        retention: { keep: "%s" }
                    """.formatted(keep))).as(keep).hasMessageContaining("keep");
        }
    }

    @Test
    void theEntryIsTheKindOfDataNotOneItem() {
        assertThatThrownBy(() -> read("""
                  - entry: pkg:dataset/leftovers?id=2026-12-10
                    retention: { keep: P3D }
                """)).hasMessageContaining("pkg:dataset/<name>");
    }
}

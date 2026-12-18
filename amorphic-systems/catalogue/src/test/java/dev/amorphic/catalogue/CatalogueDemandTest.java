package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An outcome says what its result must satisfy, and a version nobody has built says why it is asked for: bread, tasted. */
class CatalogueDemandTest {

    @TempDir
    Path dir;

    private CatalogueCopy read(String changes) throws IOException {
        Path file = dir.resolve("catalogue.yaml");
        Files.writeString(file, "changes:\n" + changes);
        return CatalogueLog.read(file).fold(Address.parse("pkg:catalogue/kitchen"));
    }

    @Test
    void anOutcomeSaysWhatItsResultMustSatisfy() throws IOException {
        Entry bread = read("""
                  - entry: pkg:outcome/bread@1.0
                    wants: { clauses: ["pkg:schema/bread@1.0 is tasted"] }
                """).entries().stream().filter(e -> e.address().name().equals("bread")).findFirst().orElseThrow();

        assertThat(bread.aspects().get("wants").body().path("clauses").get(0).asText())
                .isEqualTo("pkg:schema/bread@1.0 is tasted");
        assertThatThrownBy(() -> read("""
                  - entry: pkg:outcome/bread@1.0
                    wants: { clauses: ["tasted"] }
                """)).hasMessageContaining("wants");
    }

    @Test
    void aDemandIsAPlannedVersionWithItsContractAndWhyItIsAskedFor() throws IOException {
        Catalogue.Version taste = read("""
                  - entry: pkg:definition/version@1.1
                    aspects:
                      placement: { schema: pkg:schema/catalogue-placement@1.0 }
                      access: { schema: pkg:schema/catalogue-access@1.0 }
                      contract: { schema: pkg:schema/catalogue-contract@1.0, fixed: true }
                      visibility: { schema: pkg:schema/catalogue-visibility@1.0 }
                      lifecycle: { schema: pkg:schema/catalogue-lifecycle@1.0 }
                      demand: { schema: pkg:schema/catalogue-demand@1.0 }
                  - entry: pkg:amorphic/taste
                    about: { kind: capability, description: Tastes. }
                  - entry: pkg:amorphic/taste@1.0
                    contract:
                      request: pkg:schema/taste-request@1.0
                      kind: check
                      requires: { bread: pkg:schema/bread@1.0 }
                      ensures: { bread: pkg:schema/bread@1.0 is tasted }
                    lifecycle: { planned: "When somebody builds it." }
                    demand: { outcome: pkg:outcome/bread@1.0, meets: pkg:schema/bread@1.0 is tasted, owner: cook, cases: [loaf-3] }
                """).catalogue().capabilities().get("taste").versions().get(0);

        assertThat(taste.isPlanned()).isTrue();
        assertThat(taste.contract().isCheck()).isTrue();
    }
}

package dev.amorphic.builds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A greeter that uses a phrasebook, which uses an alphabet. */
class BuildTest {

    @TempDir
    Path folder;

    private final Address alphabet = Address.parse("pkg:library/alphabet@2.0");
    private final Address phrasebook = Address.parse("pkg:library/phrasebook@1.0");

    private Path jar(String name, Manifest manifest) throws IOException {
        Path jar = folder.resolve(name + ".jar");
        try (var into = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            into.flush();
        }
        return jar;
    }

    private Build greeter(String version, Address... uses) throws IOException {
        Path code = jar("greeter-" + version,
                Stamp.manifest(Address.parse("pkg:service/greeter@" + version), "", List.of(uses)));
        return Build.read(code, List.of(
                jar("phrasebook", Stamp.manifest(phrasebook, "Words Ltd", List.of(alphabet))),
                jar("alphabet", Stamp.manifest(alphabet, "", List.of()))));
    }

    @Test
    void aLibraryUsedByALibraryIsFoundWithTheWayItGotIn() throws IOException {
        assertThat(greeter("1.0", phrasebook).way(alphabet)).extracting(Part::address)
                .containsExactly(phrasebook, alphabet);
        assertThat(greeter("1.0", phrasebook, alphabet).way(alphabet)).extracting(Part::address)
                .containsExactly(alphabet);
        assertThat(greeter("1.0", phrasebook).way(Address.parse("pkg:library/alphabet@2.1"))).isEmpty();
    }

    @Test
    void aBuildIsKnownByWhatIsInIt() throws IOException {
        assertThat(greeter("1.0", phrasebook).hash()).isEqualTo(greeter("1.0", phrasebook).hash())
                .isNotEqualTo(greeter("1.1", phrasebook).hash());
    }

    @Test
    void aNoticeFindsTheBuildsThatContainTheLibrary() throws IOException {
        Build greeter = greeter("1.0", phrasebook);
        var notice = new Notice("alphabet", List.of(alphabet), Address.parse("pkg:library/alphabet@2.1"),
                LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 5), "A letter is missing.");
        Build silent = Build.read(jar("mime", Stamp.manifest(Address.parse("pkg:service/mime@1.0"), "", List.of())),
                List.of());

        assertThat(notice.exposed(List.of(greeter, silent))).singleElement().satisfies(exposed -> {
            assertThat(exposed.build()).isEqualTo(greeter);
            assertThat(exposed.way()).extracting(Part::supplier).containsExactly("Words Ltd", "");
        });
    }

    @Test
    void theLogKeepsEachBuildOnceAndReadsItBack() throws IOException {
        Build greeter = greeter("1.0", phrasebook);
        Path file = folder.resolve("builds.jsonl");
        var log = new BuildLog(file);
        log.record(greeter);
        log.record(greeter);

        assertThat(Files.readAllLines(file)).hasSize(1);
        assertThat(new BuildLog(file).of(greeter.hash())).contains(greeter);
    }

    @Test
    void aJarThatDoesNotSayWhatItIsIsRefused() throws IOException {
        Path jar = jar("nameless", new Manifest());
        assertThatThrownBy(() -> Stamp.read(jar)).isInstanceOf(IOException.class).hasMessageContaining("doesn't say");
    }
}

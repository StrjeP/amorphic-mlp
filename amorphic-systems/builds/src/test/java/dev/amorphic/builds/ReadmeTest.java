package dev.amorphic.builds;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the examples in README.md true: the kitchen's programs are built and searched here, and its rewrite is tried. */
class ReadmeTest {

    static final Address CLOCK = Address.parse("pkg:library/clock@3.1");
    static final Address CALENDAR = Address.parse("pkg:library/calendar@1.4");
    static final Address REWRITE = Address.parse("pkg:rewrite/calendar-upgrade@1.0");

    @TempDir
    Path folder;

    Path jar(String address, Address... uses) throws IOException {
        Address is = Address.parse(address);
        Path jar = folder.resolve(is.name() + ".jar");
        new JarOutputStream(Files.newOutputStream(jar), Stamp.manifest(is, "", List.of(uses))).close();
        return jar;
    }

    @Test
    void thePageShowsWhichProgramsContainTheLibrary() throws IOException {
        Path clock = jar(CLOCK.toString(), CALENDAR);
        Path calendar = jar(CALENDAR.toString());
        List<Build> builds = List.of(
                Build.read(jar("pkg:service/oven-timer@1.0", CLOCK), List.of(clock, calendar)),
                Build.read(jar("pkg:service/scales@1.0"), List.of()),
                Build.read(jar("pkg:service/menu@1.0", CALENDAR), List.of(calendar)));
        var notice = new Notice("calendar", List.of(CALENDAR), Address.parse("pkg:library/calendar@2.0"),
                LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 5), "It gets leap years wrong.");

        String found = notice.exposed(builds).stream().map(e -> e.build().realises() + "\n    "
                + e.way().stream().map(p -> p.address().toString()).collect(Collectors.joining(", which uses ", "uses ", "")))
                .collect(Collectors.joining("\n"));
        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + found + "\n```");
    }

    @Test
    void thePageShowsWhatARewriteNeedsBeforeItIsUsed() throws IOException {
        var rewrites = new Rewrites(null);
        rewrites.write(new Rewrite(REWRITE, CALENDAR, Address.parse("pkg:library/calendar@2.0"), "day() becomes date()",
                new Rewrite.Made("a model", 600, 3500), List.of(new Rewrite.Example("day()", "date()"))));

        String first = "written:     " + use(rewrites);
        rewrites.prove(REWRITE, 1, 0);
        String second = "proved:      " + use(rewrites);
        rewrites.approve(REWRITE, "Ann", LocalDate.of(2027, 3, 2));
        String third = "approved:    " + use(rewrites);
        rewrites.withdraw(REWRITE, "it missed the last day of the month");
        String fourth = "withdrawn:   " + use(rewrites);

        assertThat(Files.readString(Path.of("README.md")))
                .contains("```text\n" + String.join("\n", first, second, third, fourth) + "\n```");
    }

    static String use(Rewrites rewrites) {
        try {
            rewrites.use(REWRITE, "menu", "abc");
            return "used";
        } catch (IllegalArgumentException refused) {
            return refused.getMessage();
        }
    }
}

package dev.amorphic.concierge;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Keeps the example in README.md true: three questions put to one kitchen, and the answers the page shows. */
class ReadmeTest {

    @TempDir
    Path dir;

    static String said(String wanted, Answer answer) {
        StringBuilder out = new StringBuilder(wanted);
        List<Answer.RuledOut> others = switch (answer) {
            case Answer.Directions d -> {
                out.append("\n    use ").append(d.version()).append(" at ").append(d.where()).append(": ").append(d.why());
                yield d.others();
            }
            case Answer.NoMatch n -> {
                out.append("\n    no: ").append(n.why());
                yield n.others();
            }
            case Answer.CannotTell c -> throw new AssertionError(c.why());
        };
        others.forEach(o -> out.append("\n    ").append(o.version()).append(" ").append(o.why()));
        if (answer instanceof Answer.NoMatch n) {
            n.couldBe().forEach(c -> out.append("\n    it could be ").append(c.inWords()));
        }
        return out.toString();
    }

    @Test
    void thePageShowsWhatTheConciergeSays() throws IOException {
        Kitchen kitchen = new Kitchen(dir.resolve("asked.jsonl"))
                .knows(Kitchen.GAS).knows(Kitchen.ELECTRIC).knows(Kitchen.NEW)
                .runs(Kitchen.GAS, Kitchen.CELLAR).runs(Kitchen.ELECTRIC, Kitchen.WALL).runs(Kitchen.NEW, Kitchen.CORNER)
                .table("serve", Kitchen.ELECTRIC, Kitchen.WALL).table("shadow", Kitchen.NEW, Kitchen.CORNER)
                .hasServed(Kitchen.GAS, Kitchen.CELLAR);

        String said = String.join("\n\n", List.of("pkg:kitchen/bake", "pkg:kitchen/bake?oven=gas", "pkg:kitchen/bake@1.2")
                .stream().map(w -> said(w, kitchen.ask(w))).toList());

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + said + "\n```");
    }

    @Test
    void thePageShowsWhatCouldBePutTogether() throws IOException {
        Kitchen kitchen = new Kitchen(dir.resolve("asked.jsonl"))
                .knows(Kitchen.ELECTRIC, "access: { via: envelope }").runs(Kitchen.ELECTRIC, Kitchen.WALL)
                .table("serve", Kitchen.ELECTRIC, Kitchen.WALL);

        String said = said("pkg:kitchen/bake, asked over REST", kitchen.askedWith("rest", "pkg:kitchen/bake"));

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + said + "\n```");
    }
}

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
    void thePageShowsWhereEachIsSent() throws IOException {
        Kitchen open = restaurant().runs(NearestTest.NOW, NearestTest.LONDON);
        Kitchen closed = restaurant().stands(NearestTest.NOW, NearestTest.LONDON, dev.amorphic.inventory.Binding.State.LOST, "");
        String said = String.join("\n\n",
                said("from London", open.askedFrom(NearestTest.IN_LONDON, null, NearestTest.LASAGNE)),
                said("from Paris", open.askedFrom(NearestTest.IN_PARIS, null, NearestTest.LASAGNE)),
                said("from London, when London has closed", closed.askedFrom(NearestTest.IN_LONDON, null, NearestTest.LASAGNE)),
                said("from London, when London has closed and only London will do",
                        closed.askedFrom(NearestTest.IN_LONDON, NearestTest.IN_LONDON, NearestTest.LASAGNE)));

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + said + "\n```");
    }

    /** Lasagne is made in London and in Paris. The table names London. */
    private Kitchen restaurant() {
        String now = NearestTest.NOW;
        return new Kitchen(dir.resolve("asked.jsonl")).says(NearestTest.PLACES).knows(now).table("serve", now, NearestTest.LONDON)
                .declares(now, NearestTest.LONDON).declares(now, NearestTest.PARIS).runs(now, NearestTest.PARIS)
                .isIn("oven-at-london", NearestTest.IN_LONDON).isIn("oven-at-paris", NearestTest.IN_PARIS);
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

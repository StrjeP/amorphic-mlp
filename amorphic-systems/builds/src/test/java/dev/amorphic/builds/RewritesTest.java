package dev.amorphic.builds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A rewrite taking code from one phrasebook to the next. */
class RewritesTest {

    private final Address address = Address.parse("pkg:rewrite/phrasebook-upgrade@1.0");
    private final Rewrite rewrite = new Rewrite(address, Address.parse("pkg:library/phrasebook@1.0"),
            Address.parse("pkg:library/phrasebook@2.0"), "rename hello to greet", new Rewrite.Made("a model", 600, 3500),
            List.of(new Rewrite.Example("hello()", "greet()"), new Rewrite.Example("goodbye()", null)));

    @Test
    void aRewriteMustBeProvedBeforeItIsUsedAndNotWhenWithdrawn() {
        var rewrites = new Rewrites(null);
        rewrites.write(rewrite);

        assertThatThrownBy(() -> rewrites.use(address, "greeter", "abc")).hasMessageContaining("written");
        assertThat(rewrites.prove(address, 1, 1).state()).isEqualTo(Rewrites.State.PROVED);
        assertThat(rewrites.use(address, "greeter", "abc").uses()).containsExactly(new Rewrites.Use("greeter", "abc"));

        rewrites.withdraw(address, "it reads dates the wrong way round");
        assertThatThrownBy(() -> rewrites.use(address, "greeter", "def")).hasMessageContaining("withdrawn")
                .hasMessageContaining("the wrong way round");
        assertThatThrownBy(() -> rewrites.write(rewrite)).hasMessageContaining("already been written");
    }

    @Test
    void aLaterVersionPromisesNoLessUnlessTheEarlierOneIsWithdrawn() {
        var rewrites = new Rewrites(null);
        Address next = Address.parse("pkg:rewrite/phrasebook-upgrade@1.1");
        Address major = Address.parse("pkg:rewrite/phrasebook-upgrade@2.0");
        rewrites.write(rewrite);
        for (Address later : List.of(next, major)) {
            rewrites.write(new Rewrite(later, rewrite.from(), rewrite.to(), "rename hello to greet, politely",
                    rewrite.made(), List.of(new Rewrite.Example("hello()", "greet(POLITELY)"))));
        }

        assertThat(rewrites.owed(address)).isEmpty();
        assertThat(rewrites.owed(next)).isEqualTo(rewrite.examples());
        assertThat(rewrites.owed(major)).isEmpty();

        rewrites.withdraw(address, "it was rude");
        assertThat(rewrites.owed(next)).isEmpty();
    }

    @Test
    void whatHappenedIsReadBack(@TempDir Path folder) {
        var first = new Rewrites(folder.resolve("rewrites.jsonl"));
        first.write(rewrite);
        first.prove(address, 1, 1);
        first.use(address, "greeter", "abc");

        var standing = new Rewrites(folder.resolve("rewrites.jsonl")).standing(address);

        assertThat(standing.state()).isEqualTo(Rewrites.State.PROVED);
        assertThat(standing.rewrite()).isEqualTo(rewrite);
        assertThat(standing.rewrite().made().tokens()).isEqualTo(4100);
        assertThat(standing.uses()).hasSize(1);
    }
}

package dev.amorphic.addressing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Visibility.Stage;
import dev.amorphic.addressing.Visibility.Use;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VisibilityTest {

    record Entry(Address address, Visibility visibility) implements Candidate {
        static Entry of(String a, Visibility v) {
            return new Entry(Address.parse(a), v);
        }
    }

    static final List<Entry> GREETERS = List.of(
            Entry.of("pkg:amorphic/greeter@1.0", Visibility.EVERYONE),
            Entry.of("pkg:amorphic/greeter@1.1", new Visibility(Stage.CANARY, Set.of())),
            Entry.of("pkg:amorphic/greeter@1.2", new Visibility(Stage.SHADOW, Set.of())),
            Entry.of("pkg:amorphic/greeter@1.3", Visibility.privateTo("planner")));

    static String chosen(String caller, Use use) {
        return Resolver.resolve(Address.parse("pkg:amorphic/greeter@1.*"), GREETERS, Preference.HIGHEST_VERSION, caller,
                use).chosen().map(e -> e.address().version().orElseThrow().toString()).orElse("none");
    }

    @Test
    void aPlainRequestSeesOnlyWhatEveryoneMayHave() {
        assertThat(chosen(null, Use.SERVE)).isEqualTo("1.0");
        assertThat(Resolver.resolve(Address.parse("pkg:amorphic/greeter@1.*"), GREETERS, Preference.HIGHEST_VERSION)
                .chosen().orElseThrow().address()).hasToString("pkg:amorphic/greeter@1.0");
        assertThat(chosen("someone", Use.SERVE)).isEqualTo("1.0");
    }

    @Test
    void eachUseSeesTheStagesThatAllowIt() {
        assertThat(chosen(null, Use.CANARY)).isEqualTo("1.1");
        assertThat(chosen(null, Use.SHADOW)).isEqualTo("1.2");
    }

    @Test
    void aPrivateVersionIsForItsCallersAloneForAnyUse() {
        assertThat(chosen("planner", Use.SERVE)).isEqualTo("1.3");
        assertThat(chosen("planner", Use.SHADOW)).isEqualTo("1.3");
        assertThat(chosen("someone", Use.SHADOW)).isEqualTo("1.2");
    }

    @Test
    void namedCallersNarrowEveryStage() {
        var v = new Visibility(Stage.EVERYONE, Set.of("billing"));
        assertThat(v.allows("billing", Use.SERVE)).isTrue();
        assertThat(v.allows("shop", Use.SERVE)).isFalse();
        assertThat(v.allows(null, Use.SERVE)).isFalse();
    }

    @Test
    void aPinnedRequestDoesNotGetPastVisibility() {
        var r = Resolver.resolve(Address.parse("pkg:amorphic/greeter@1.3"), GREETERS, Preference.HIGHEST_VERSION);
        assertThat(r).isInstanceOf(Resolution.NoMatch.class);
        assertThat(((Resolution.NoMatch<Entry>) r).reason())
                .contains("pkg:amorphic/greeter@1.3 (private to planner, not visible to a caller who doesn't say to serve)");
    }

    @Test
    void aPrivateVersionMustNameItsCallers() {
        assertThatThrownBy(() -> new Visibility(Stage.PRIVATE, Set.of()))
                .hasMessageContaining("must name the callers");
    }

    @Test
    void aCandidateThatSaysNothingIsForEveryone() {
        assertThat(ResolverTest.Entry.of("pkg:amorphic/greeter@1.0").visibility()).isEqualTo(Visibility.EVERYONE);
    }
}

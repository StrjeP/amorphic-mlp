package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Recipe;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A hand-written recipe replayed against the contracts: which checks add nothing, and who made each fact true. */
class ReplayTest {

    static final Address REQUEST = Address.parse("pkg:schema/kitchen-request@1.0");

    static Recipe.Step step(String name, String capability, Map<String, String> with) {
        return new Recipe.Step(name, Address.parse(capability), REQUEST, null, null, with);
    }

    /** Washes each vegetable, tosses them (keeping washed), then rinses the salad and washes the lettuce again. */
    static Recipe cautious() {
        return new Recipe(Address.parse("pkg:outcome/salad@1.0"), REQUEST, "A salad, made by a cautious cook.", List.of(
                step("wash-lettuce", "pkg:amorphic/wash", Map.of("food", "input.lettuce")),
                step("wash-tomato", "pkg:amorphic/wash", Map.of("food", "input.tomato")),
                step("wash-lettuce-again", "pkg:amorphic/wash", Map.of("food", "input.lettuce")),
                step("toss", "pkg:amorphic/toss", Map.of("first", "input.lettuce", "second", "input.tomato")),
                step("rinse", "pkg:amorphic/rinse", Map.of("salad", "toss.salad"))));
    }

    @Test
    void namesEachCheckThatAddsNothingAndWhoFirstMadeItTrue() {
        ProblemYaml kept = ProblemYaml.load("salad-kept.yaml");
        Replay replay = Replay.of(cautious(), kept.problem().have(), kept.problem().catalogued());

        assertThat(replay.complete()).isTrue();
        assertThat(replay.redundant()).extracting(Replay.Step::name).containsExactly("wash-lettuce-again", "rinse");
        assertThat(replay.redundant().get(0).alreadyHeld()).containsExactly(new Datasets.AlreadyHeld("input.lettuce",
                "washed", new Datasets.Origin("wash-lettuce", List.of())));
        // The salad was washed because both vegetables were, and tossing kept it: the first-named input's washer.
        assertThat(replay.redundant().get(1).alreadyHeld()).containsExactly(new Datasets.AlreadyHeld("toss.salad",
                "washed", new Datasets.Origin("wash-lettuce", List.of("toss"))));
    }

    @Test
    void aTransformThatKeepsNothingLeavesTheNextCheckUseful() {
        ProblemYaml salad = ProblemYaml.load("salad.yaml");
        Replay replay = Replay.of(cautious(), salad.problem().have(), salad.problem().catalogued());

        assertThat(replay.redundant()).extracting(Replay.Step::name).containsExactly("wash-lettuce-again");
    }

    @Test
    void stopsAtAStepGivenDataThatDoesntHoldWhatItRequires() {
        ProblemYaml salad = ProblemYaml.load("salad.yaml");
        Recipe careless = new Recipe(Address.parse("pkg:outcome/salad@1.0"), REQUEST, "Tossed unwashed.", List.of(
                step("toss", "pkg:amorphic/toss", Map.of("first", "input.lettuce", "second", "input.tomato"))));
        Replay replay = Replay.of(careless, salad.problem().have(), salad.problem().catalogued());

        assertThat(replay.complete()).isFalse();
        assertThat(replay.steps().get(0).fault()).contains("'first' is given input.lettuce")
                .contains("not pkg:schema/vegetable@1.0 is washed");
    }
}

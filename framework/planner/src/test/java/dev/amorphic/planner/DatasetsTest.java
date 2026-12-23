package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Recipe;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Facts held per dataset, checks and transforms, and what a contract keeps. */
class DatasetsTest {

    static final Address REQUEST = Address.parse("pkg:schema/kitchen-request@1.0");

    static Clause clause(String text) {
        return Clause.parse(text);
    }

    @Test
    void aCheckAddsToTheDatasetItIsSentAndATransformMakesANewOne() {
        Contract wash = new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is washed")), Contract.Kind.UPDATE, Map.of());
        Contract chop = new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is chopped")));
        Datasets held = Datasets.of(Map.of("carrot", clause("pkg:schema/vegetable@1.0")));

        Datasets.Applied washed = held.apply("wash", Action.of("pkg:amorphic/wash@1.0", wash),
                Map.of("food", "input.carrot"));
        assertThat(washed.after().all()).containsOnlyKeys("input.carrot");
        assertThat(washed.after().get("input.carrot")).contains(clause("pkg:schema/vegetable@1.0 is washed"));
        assertThat(washed.newSomething()).isTrue();

        Datasets.Applied chopped = washed.after().apply("chop", Action.of("pkg:amorphic/chop@1.0", chop),
                Map.of("food", "input.carrot"));
        assertThat(chopped.after().get("chop.food")).as("a transform keeps nothing it doesn't say")
                .contains(clause("pkg:schema/vegetable@1.0 is chopped"));

        Datasets.Applied again = washed.after().apply("wash-2", Action.of("pkg:amorphic/wash@1.0", wash),
                Map.of("food", "input.carrot"));
        assertThat(again.newSomething()).isFalse();
        assertThat(again.alreadyHeld()).containsExactly(new Datasets.AlreadyHeld("input.carrot", "washed",
                new Datasets.Origin("wash", List.of())));
    }

    @Test
    void aKeptConditionRemembersWhoEnsuredItAndWhoKeptIt() {
        Contract wash = new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is washed")), Contract.Kind.UPDATE, Map.of());
        Contract chop = new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is chopped")), Contract.Kind.TRANSFORM,
                Map.of("food", Contract.Keep.of(List.of("food"), List.of("washed"))));
        Datasets held = Datasets.of(Map.of("carrot", clause("pkg:schema/vegetable@1.0")))
                .apply("wash", Action.of("pkg:amorphic/wash@1.0", wash), Map.of("food", "input.carrot")).after()
                .apply("chop", Action.of("pkg:amorphic/chop@1.0", chop), Map.of("food", "input.carrot")).after();

        assertThat(held.get("chop.food")).contains(clause("pkg:schema/vegetable@1.0 is chopped, washed"));
        assertThat(held.origin("chop.food", "washed")).contains(new Datasets.Origin("wash", List.of("chop")));
    }

    @Test
    void aCheckEnsuresOnlyWhatItIsSentAndOnlyATransformSaysWhatItKeeps() {
        assertThatThrownBy(() -> new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("salad", clause("pkg:schema/salad@1.0")), Contract.Kind.CHECK, Map.of()))
                .hasMessageContaining("a check passes its data through");
        assertThatThrownBy(() -> new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is washed")), Contract.Kind.CHECK,
                Map.of("food", Contract.Keep.of(List.of("food"), List.of("chopped")))))
                .hasMessageContaining("only a transform says what it keeps");
        assertThatThrownBy(() -> new Contract(REQUEST, Map.of("food", clause("pkg:schema/vegetable@1.0")),
                Map.of("food", clause("pkg:schema/vegetable@1.0 is chopped")), Contract.Kind.TRANSFORM,
                Map.of("food", Contract.Keep.of(List.of("pan"), List.of("washed")))))
                .hasMessageContaining("keeps from 'pan'");
    }

    @Test
    void aLaterVersionIsTheSameKindAndKeepsNoLess() {
        Map<String, Clause> requires = Map.of("food", clause("pkg:schema/vegetable@1.0"));
        Map<String, Clause> ensures = Map.of("food", clause("pkg:schema/vegetable@1.0 is chopped"));
        Contract keepsWashed = new Contract(REQUEST, requires, ensures, Contract.Kind.TRANSFORM,
                Map.of("food", Contract.Keep.of(List.of("food"), List.of("washed"))));
        Contract keepsNothing = new Contract(REQUEST, requires, ensures);
        Contract check = new Contract(REQUEST, requires, Map.of("food", clause("pkg:schema/vegetable@1.0 is chopped")),
                Contract.Kind.CHECK, Map.of());

        assertThat(keepsNothing.substitutionFaults(keepsWashed)).containsExactly("keeps less: food (washed from food)");
        assertThat(keepsWashed.substitutionFaults(keepsNothing)).isEmpty();
        assertThat(check.substitutionFaults(keepsNothing)).containsExactly("is a check instead of a transform");
    }

    @Test
    void aPlanRecordsWhichDatasetEachStepTakesAndItsRecipeTakesThem() {
        ProblemYaml salad = ProblemYaml.load("salad.yaml");
        Plan plan = ((PlanResult.Found) Planner.plan(salad.problem())).plan();

        assertThat(plan.names()).containsExactly("wash", "wash-2", "toss", "rinse");
        assertThat(plan.faults(salad.problem())).isEmpty();
        Recipe recipe = PlanRecipe.of(Address.parse("pkg:outcome/salad@1.0"), REQUEST, "A washed salad.",
                salad.problem(), plan);
        assertThat(recipe.step("wash").with().get("food")).isNotEqualTo(recipe.step("wash-2").with().get("food"));
        // As each wash hands it on: were they taken from the input, tossing wouldn't wait for the washing.
        assertThat(recipe.step("toss").with().values()).containsExactlyInAnyOrder("wash.food", "wash-2.food");
        assertThat(recipe.waves().get(0)).containsExactlyInAnyOrder("wash", "wash-2");
        assertThat(recipe.step("rinse").with()).containsEntry("salad", "toss.salad");
    }

    @Test
    void theUsualChoiceIsNotPartOfThePlansContentSoExistingPlansKeepTheirAddress() {
        ProblemYaml bread = ProblemYaml.load("bread.yaml");
        Plan plan = ((PlanResult.Found) Planner.plan(bread.problem())).plan();
        assertThat(plan.json().has("with")).isFalse();

        // Wash the lettuce first instead of the tomato: an unusual choice, so it is part of the content.
        ProblemYaml salad = ProblemYaml.load("salad.yaml");
        Plan usual = ((PlanResult.Found) Planner.plan(salad.problem())).plan();
        List<Map<String, String>> swapped = List.of(Map.of("food", "input.lettuce"), Map.of("food", "input.tomato"));
        Plan unusual = new Plan(usual.name(), usual.have(), usual.want(), usual.steps(), usual.catalogueChangeNumber(),
                swapped);
        if (usual.with().get(0).equals(swapped.get(0))) {
            unusual = new Plan(usual.name(), usual.have(), usual.want(), usual.steps(), usual.catalogueChangeNumber(),
                    List.of(Map.of("food", "input.tomato"), Map.of("food", "input.lettuce")));
        }
        assertThat(unusual.faults(salad.problem())).isEmpty();
        assertThat(unusual.json().has("with")).isTrue();
        assertThat(unusual.address()).isNotEqualTo(usual.address());
    }

    @Test
    void aStepGivenDataThatDoesntHoldWhatItRequiresIsAFault() {
        ProblemYaml salad = ProblemYaml.load("salad.yaml");
        Plan usual = ((PlanResult.Found) Planner.plan(salad.problem())).plan();
        Plan bad = new Plan(usual.name(), usual.have(), usual.want(), usual.steps(), usual.catalogueChangeNumber(),
                List.of(Map.of("food", "input.lettuce"), Map.of("food", "input.lettuce")));

        assertThat(bad.faults(salad.problem())).anyMatch(f -> f.contains("step 3") && f.contains("toss"));
    }

    @Test
    void aCheckFindsWhatItEnsuresAndAPlanRestingOnItWithoutEvidenceIsAFault() {
        ProblemYaml soup = ProblemYaml.load("taste.yaml");
        Action taste = soup.problem().action("pkg:amorphic/taste@1.0").orElseThrow();

        Datasets.Applied tasted = Datasets.of(soup.problem().have()).apply("taste", taste, Map.of("soup", "input.soup"));
        assertThat(tasted.found()).singleElement().satisfies(f -> {
            assertThat(f.source()).isEqualTo("input.soup");
            assertThat(f.condition()).isEqualTo("seasoned");
        });
        assertThat(tasted.after().origin("input.soup", "seasoned").orElseThrow().found()).isTrue();

        Plan tasting = Plan.of(soup.problem(), List.of(taste));
        assertThat(tasting.faults(soup.problem())).singleElement().asString()
                .contains("step 1").contains("rests on finding input.soup seasoned");
        assertThat(tasting.faults(ProblemYaml.load("taste-passed.yaml").problem())).isEmpty();

        Action season = soup.problem().action("pkg:amorphic/season@1.0").orElseThrow();
        Datasets.Applied seasoned = Datasets.of(soup.problem().have()).apply("season", season, Map.of("soup", "input.soup"));
        assertThat(seasoned.found()).as("an update claims what it ensures").isEmpty();
        assertThat(seasoned.after().origin("input.soup", "seasoned").orElseThrow().found()).isFalse();
    }
}

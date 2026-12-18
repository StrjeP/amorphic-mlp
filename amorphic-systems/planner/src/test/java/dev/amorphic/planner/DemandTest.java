package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Recipe;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Bread that must be tasted, in a kitchen where nobody tastes. */
class DemandTest {

    static final Address TASTE = Address.parse("pkg:amorphic/taste@1.0");
    static final Address TASTE_REQUEST = Address.parse("pkg:schema/taste-request@1.0");
    static final Clause TASTED = Clause.parse("pkg:schema/bread@1.0 is tasted");

    /** The baker is sent the dough and the tin, and gives back a loaf: one thing, with no field to name it by. */
    static final Action BAKE = Action.of("pkg:amorphic/bake@1.0", new Contract(
            Address.parse("pkg:schema/bake-request@1.0"),
            Map.of("dough", Clause.parse("pkg:schema/dough@1.0"), "tin", Clause.parse("pkg:schema/tin@1.0")),
            Map.of(Contract.WHOLE, Clause.parse("pkg:schema/bread@1.0"))));
    static final Action MIX = Action.of("pkg:amorphic/mix@1.0", new Contract(
            Address.parse("pkg:schema/mix-request@1.0"), Map.of("flour", Clause.parse("pkg:schema/flour@1.0")),
            Map.of("dough", Clause.parse("pkg:schema/dough@1.0"))));

    static Problem wanting(String want, Action... actions) {
        return new Problem("bread", Map.of("flour", Clause.parse("pkg:schema/flour@1.0"),
                "tin", Clause.parse("pkg:schema/tin@1.0")), Set.of(Clause.parse(want)), List.of(actions),
                List.of(actions).stream().map(Action::address).collect(Collectors.toSet()), "1");
    }

    @Test
    void aConditionNothingEnsuresIsDemandedAsACheckRightAfterTheStepThatMakesTheData() {
        Problem problem = wanting("pkg:schema/bread@1.0 is tasted", MIX, BAKE);
        assertThat(((PlanResult.NoPlan) Planner.plan(problem)).missing()).containsExactly(TASTED);

        Demand demand = Demand.of(TASTE, TASTE_REQUEST, TASTED, problem);

        assertThat(demand.after()).contains(BAKE.address());
        assertThat(demand.contract().isCheck()).isTrue();
        assertThat(demand.contract().requires()).containsOnlyKeys("bread", "dough", "tin");
        assertThat(demand.contract().ensures()).isEqualTo(Map.of("bread", TASTED));
        assertThat(demand.without("tin").contract().requires()).containsOnlyKeys("bread", "dough");
        assertThatThrownBy(() -> demand.without("bread")).hasMessageContaining("what is checked");
    }

    @Test
    void somethingBuiltToTheDemandGivesTheProblemAPlan() {
        Problem problem = wanting("pkg:schema/bread@1.0 is tasted", MIX, BAKE);
        Contract contract = Demand.of(TASTE, TASTE_REQUEST, TASTED, problem).contract();

        Action built = Action.of("pkg:amorphic/taste@1.0?lang=java", contract);
        Problem after = new Problem("bread", problem.have(), problem.want(), List.of(MIX, BAKE, built),
                Set.of(MIX.address(), BAKE.address(), built.address()), "2", List.of(),
                List.of(new Passed(built.address(), Clause.parse("pkg:schema/bread@1.0"))));

        assertThat(((PlanResult.Found) Planner.plan(after)).plan().names()).containsExactly("mix", "bake", "taste");
    }

    @Test
    void aPlanMayRestOnACheckWhereAStoppedRunHasSomewhereToGoAndItsResultIsWhatWasChecked() {
        Problem problem = wanting("pkg:schema/bread@1.0 is tasted", MIX, BAKE);
        Action built = Action.of("pkg:amorphic/taste@1.0?lang=java", Demand.of(TASTE, TASTE_REQUEST, TASTED, problem).contract());
        Problem unhandled = wanting("pkg:schema/bread@1.0 is tasted", MIX, BAKE, built);
        assertThat(Planner.plan(unhandled)).isInstanceOf(PlanResult.NoPlan.class);

        Problem handled = new Problem("bread", unhandled.have(), unhandled.want(), unhandled.catalogued(), unhandled.available(),
                "1", List.of(), List.of(), Set.of(), true);
        Plan plan = ((PlanResult.Found) Planner.plan(handled)).plan();
        assertThat(plan.names()).containsExactly("mix", "bake", "taste");
        assertThat(plan.faults(handled)).isEmpty();
        assertThat(plan.faults(unhandled)).isNotEmpty();

        Recipe recipe = PlanRecipe.of(Address.parse("pkg:outcome/bread@1.0"), Address.parse("pkg:schema/ingredients@1.0"),
                "Bread.", handled, plan);
        assertThat(recipe.result()).isEqualTo(new Recipe.Result(Address.parse("pkg:schema/bread@1.0"),
                Map.of(Recipe.Result.WHOLE, "taste.bread")));
    }

    @Test
    void dataNothingMakesIsNotSomethingACheckCanMeet() {
        assertThatThrownBy(() -> Demand.of(TASTE, TASTE_REQUEST, TASTED, wanting("pkg:schema/bread@1.0 is tasted", MIX)))
                .hasMessageContaining("would have nothing to check");
        assertThatThrownBy(() -> Demand.of(TASTE, TASTE_REQUEST, Clause.parse("pkg:schema/bread@1.0"),
                wanting("pkg:schema/bread@1.0", MIX))).hasMessageContaining("nothing makes");
    }

    @Test
    void aWholeReplyIsNamedByItsStepInTheRecipeAndIsItsResult() {
        Action slice = Action.of("pkg:amorphic/slice@1.0", new Contract(Address.parse("pkg:schema/slice-request@1.0"),
                Map.of("loaf", Clause.parse("pkg:schema/bread@1.0")), Map.of(Contract.WHOLE, Clause.parse("pkg:schema/toast@1.0"))));
        Problem problem = wanting("pkg:schema/toast@1.0", MIX, BAKE, slice);
        Recipe recipe = PlanRecipe.of(Address.parse("pkg:outcome/toast@1.0"), Address.parse("pkg:schema/ingredients@1.0"),
                "Toast.", problem, ((PlanResult.Found) Planner.plan(problem)).plan());

        assertThat(recipe.step("slice").with()).isEqualTo(Map.of("loaf", "bake"));
        assertThat(recipe.result()).as("the last step's reply, as it is").isNull();
        assertThat(recipe.waves()).containsExactly(List.of("mix"), List.of("bake"), List.of("slice"));
        assertThatThrownBy(() -> new Contract(TASTE_REQUEST, Map.of(Contract.WHOLE, TASTED), Map.of("bread", TASTED)))
                .hasMessageContaining("field by field");
    }
}

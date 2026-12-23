package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.composer.Recipe;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Steps that work cookie by cookie, one after another in-process, share one trip over the tray. */
class BundleTest {

    private static final Problem TRAY = ProblemYaml.load("cookies.yaml").problem();

    private static Plan plan(Problem problem) {
        return ((PlanResult.Found) Planner.plan(problem)).plan();
    }

    private static Problem with(Problem p, Set<Clause> want, Set<Address> inProcess) {
        return new Problem(p.name(), p.have(), want, p.catalogued(), p.available(), p.catalogueChangeNumber(), p.weigh(),
                p.passed(), inProcess);
    }

    @Test
    void stepsOneAfterAnotherOnTheSameRowsShareAPass() {
        Plan plan = plan(TRAY);

        assertThat(plan.names()).containsExactly("glaze", "ice", "box");
        assertThat(plan.bundles()).hasSize(1);
        Bundle tray = plan.bundles().get(0);
        assertThat(tray.parts()).containsExactly("glaze", "ice", "box");
        assertThat(tray.address().toString()).startsWith("pkg:bundle/glaze-to-box@1.0?hash=");
        assertThat(tray.cost()).isEqualTo(Cost.of(Map.of("trips", 1L)));
        assertThat(plan.cost()).isEqualTo(Cost.of(Map.of("trips", 1L)));
        assertThat(Plan.of(TRAY, plan.steps()).cost()).isEqualTo(Cost.of(Map.of("trips", 3L, "trays", 2L)));
        assertThat(plan.faults(TRAY)).isEmpty();
    }

    @Test
    void aBundlesContractIsDerivedFromItsParts() {
        Contract c = plan(TRAY).bundles().get(0).contract();

        // The cookies the first part is sent, and the icing the second is: the rows between parts stay in the pass.
        assertThat(c.requires()).isEqualTo(Map.of(
                "cookies", Clause.parse("pkg:schema/cookies@1.0"),
                "icing", Clause.parse("pkg:schema/icing@1.0")));
        // What comes out of the pass, with every condition the parts made true of it on the way.
        assertThat(c.ensures()).isEqualTo(Map.of("box", Clause.parse("pkg:schema/box@1.0 is glazed, iced")));
    }

    @Test
    void stepsThatDontRunInProcessArentFused() {
        Problem remote = with(TRAY, TRAY.want(), Set.of());

        Plan plan = plan(remote);

        assertThat(plan.bundles()).isEmpty();
        assertThat(plan.cost()).isEqualTo(Cost.of(Map.of("trips", 3L, "trays", 2L)));
        // A plan can't claim a pass its steps can't share.
        Plan claimed = new Plan(plan.name(), plan.have(), plan.want(), plan.steps(), plan.catalogueChangeNumber(),
                plan.with(), plan(TRAY).bundles());
        assertThat(claimed.faults(remote)).anyMatch(f -> f.contains("can't share a pass"));
    }

    @Test
    void rowsTakenElsewhereEndThePass() {
        // The iced cookies are wanted too, so they leave the pass after icing: glaze and ice share one, box another.
        Set<Clause> want = Set.of(Clause.parse("pkg:schema/box@1.0"), Clause.parse("pkg:schema/cookies@1.0 is iced"));
        Problem both = with(TRAY, want, TRAY.available());

        Plan plan = plan(both);

        assertThat(plan.bundles()).extracting(Bundle::parts).containsExactly(List.of("glaze", "ice"));
        assertThat(plan.cost()).isEqualTo(Cost.of(Map.of("trips", 2L)));
    }

    @Test
    void aFusedPlanIsAPlanOfItsOwn() {
        Plan fused = plan(TRAY);
        Plan plain = Plan.of(TRAY, fused.steps());

        assertThat(fused.address()).isNotEqualTo(plain.address());
        assertThat(plain.fused(TRAY)).isEqualTo(fused);
    }

    @Test
    void theRecipeSaysWhichStepsShareAPass() {
        Plan plan = plan(TRAY);

        Recipe recipe = PlanRecipe.of(Address.parse("pkg:outcome/boxed-cookies@1.0"),
                Address.parse("pkg:schema/tray@1.0"), "A box of iced cookies", TRAY, plan);

        assertThat(recipe.bundles()).isEqualTo(Map.of(plan.bundles().get(0).address(), List.of("glaze", "ice", "box")));
        assertThat(recipe.step("ice").with()).containsEntry("cookies", "glaze.cookies");
    }
}

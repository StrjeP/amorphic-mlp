package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Plan;
import dev.amorphic.planner.PlanResult;
import dev.amorphic.planner.Planner;
import dev.amorphic.planner.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Appends to a catalogue by a named writer, and the planner's recipes added to the workshop (spec 05, pass 6). */
class CatalogueAppendTest {

    static final Address WORKSHOP = Address.parse("pkg:catalogue/workshop");
    static final Address PROVE_1_0 = Address.parse("pkg:amorphic/prove@1.0?lang=java");
    static final Address LOAF = Address.parse("pkg:outcome/loaf");
    static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path dir;
    Path store;
    FileCatalogue workshop;
    final List<String> heard = new ArrayList<>();

    @BeforeEach
    void open() throws IOException {
        store = dir.resolve("workshop.yaml");
        Files.writeString(store, CatalogueContractsTest.KITCHEN_LOG);
        workshop = new FileCatalogue(store, WORKSHOP, Clock.systemUTC(), Runnable::run).writers(Set.of("planner"));
        workshop.subscribe(new Subscriber() {
            @Override
            public String id() {
                return "listener";
            }

            @Override
            public void changed(Address catalogue, String version, Set<Address> changed) {
                heard.add(version + " " + changed);
            }
        });
    }

    @AfterEach
    void close() {
        workshop.close();
    }

    static Map<String, JsonNode> about(String description) {
        return Map.of("about", JSON.createObjectNode().put("kind", "capability").put("description", description));
    }

    @Test
    void onlyANamedWriterMayAppend() throws IOException {
        String before = Files.readString(store);
        assertThat(workshop.append("quote", Address.parse("pkg:amorphic/knead"), about("Kneads."), null))
                .isEqualTo(new FileCatalogue.Refused("pkg:catalogue/workshop doesn't take changes from quote; only from [planner]"));
        assertThat(new FileCatalogue(store, WORKSHOP).append("planner", Address.parse("pkg:amorphic/knead"),
                about("Kneads."), null)).isInstanceOf(FileCatalogue.Refused.class)
                .extracting(r -> ((FileCatalogue.Refused) r).reason()).asString().contains("it takes none");
        assertThat(Files.readString(store)).isEqualTo(before);
    }

    @Test
    void anAppendIsTheNextChangeAndIsAnnounced() throws IOException {
        var added = workshop.append("planner", Address.parse("pkg:amorphic/knead"), about("Kneads dough, by hand."),
                "A note: with a colon.");
        assertThat(added).isEqualTo(new FileCatalogue.Added(3, "3"));
        assertThat(workshop.current().catalogue().capabilities()).containsKey("knead");
        assertThat(heard).containsExactly("3 [pkg:amorphic/knead]");
        // The store is still a log a person can read and add to by hand.
        Files.writeString(store, Files.readString(store) + """
                  - entry: pkg:amorphic/knead@1.0?lang=java
                    placement: { locations: [local] }
                """);
        assertThat(workshop.check()).isTrue();
        assertThat(workshop.current().changeNumber()).isEqualTo("4");
    }

    @Test
    void anAppendTheRulesRefuseWritesNothing() throws IOException {
        String before = Files.readString(store);
        var refused = workshop.append("planner", Address.parse("pkg:amorphic/knead"),
                Map.of("about", JSON.createObjectNode().put("kind", "gadget")), null);
        assertThat(refused).isInstanceOf(FileCatalogue.Refused.class);
        assertThat(((FileCatalogue.Refused) refused).reason()).contains("about doesn't follow");
        assertThat(Files.readString(store)).isEqualTo(before);
        assertThat(workshop.current().changeNumber()).isEqualTo("2");
        assertThat(heard).isEmpty();
    }

    Problem problem() {
        Catalogue c = workshop.current().catalogue();
        return new Problem("loaf", Map.of("dough", Clause.parse("pkg:schema/dough@1.0")),
                Set.of(Clause.parse("pkg:schema/dough@1.0 is proved")), c.actions(), Set.of(PROVE_1_0),
                workshop.current().changeNumber());
    }

    @Test
    void thePlannersRecipeIsAddedPrivateToItAndNamingItsPlan() {
        Problem problem = problem();
        Plan plan = ((PlanResult.Found) Planner.plan(problem)).plan();
        var result = PlannedRecipes.add(workshop, workshop.current().catalogue(), LOAF,
                Address.parse("pkg:schema/loaf-request@1.0"), "A proved loaf.", problem, plan);

        assertThat(result).isInstanceOf(PlannedRecipes.Added.class);
        var recipe = workshop.current().catalogue().outcomes().getFirst();
        assertThat(recipe.address()).hasToString("pkg:outcome/loaf@1.0");
        assertThat(recipe.plan()).isEqualTo(plan.address());
        assertThat(recipe.visibility()).isEqualTo(Visibility.privateTo("planner"));
        assertThat(recipe.steps()).singleElement().satisfies(s -> {
            assertThat(s.capability()).hasToString("pkg:amorphic/prove@1.*?lang=java");
            assertThat(s.planned()).isEqualTo(PROVE_1_0);
            assertThat(s.with()).containsExactly(Map.entry("dough", "input.dough"));
        });

        // The same plan again adds nothing: the planner is told which version holds it.
        var again = PlannedRecipes.add(workshop, workshop.current().catalogue(), LOAF,
                Address.parse("pkg:schema/loaf-request@1.0"), "A proved loaf.", problem, plan);
        assertThat(again).isEqualTo(new PlannedRecipes.AlreadyHeld(recipe));
        assertThat(workshop.current().changeNumber()).isEqualTo("3");
    }

    @Test
    void theNextVersionFollowsTheHighestSeen() throws IOException {
        Files.writeString(store, Files.readString(store) + """
                  - entry: pkg:outcome/loaf@1.4
                    recipe:
                      input: pkg:schema/loaf-request@1.0
                      steps:
                        - { name: prove, capability: pkg:amorphic/prove, schema: pkg:schema/prove-request@1.0 }
                """);
        workshop.check();
        assertThat(PlannedRecipes.next(LOAF, workshop.current().catalogue())).hasToString("pkg:outcome/loaf@1.5");
        assertThat(PlannedRecipes.next(Address.parse("pkg:outcome/roll"), workshop.current().catalogue()))
                .hasToString("pkg:outcome/roll@1.0");
    }

    @Test
    void aRecipeMayGatherItsResultFromSeveralSteps() throws IOException {
        Files.writeString(store, Files.readString(store) + """
                  - entry: pkg:outcome/loaf@1.4
                    recipe:
                      input: pkg:schema/loaf-request@1.0
                      steps:
                        - { name: prove, capability: pkg:amorphic/prove, schema: pkg:schema/prove-request@1.0, with: { dough: input.dough } }
                      result: { schema: pkg:schema/loaf-result@1.0, with: { loaf: prove.dough, note: input.note } }
                """);
        workshop.check();
        var recipe = workshop.current().catalogue().outcomes().getFirst();
        assertThat(recipe.result().schema()).hasToString("pkg:schema/loaf-result@1.0");
        assertThat(recipe.result().with()).containsEntry("loaf", "prove.dough").containsEntry("note", "input.note");
    }

    @Test
    void aRecipesStepsMayNameTheBundleTheyShareAPassIn() throws IOException {
        Files.writeString(store, Files.readString(store) + """
                  - entry: pkg:outcome/loaf@1.4
                    recipe:
                      input: pkg:schema/loaf-request@1.0
                      steps:
                        - { name: mix, capability: pkg:amorphic/mix, schema: pkg:schema/mix-request@1.0, with: { dough: input.dough }, bundle: "pkg:bundle/mix-to-prove@1.0?hash=abc" }
                        - { name: prove, capability: pkg:amorphic/prove, schema: pkg:schema/prove-request@1.0, with: { dough: mix.dough }, bundle: "pkg:bundle/mix-to-prove@1.0?hash=abc" }
                """);
        workshop.check();
        var recipe = workshop.current().catalogue().outcomes().getFirst();
        assertThat(recipe.bundles()).containsOnlyKeys(dev.amorphic.addressing.Address.parse(
                "pkg:bundle/mix-to-prove@1.0?hash=abc"));
        assertThat(recipe.bundles().values()).containsExactly(java.util.List.of("mix", "prove"));
    }
}

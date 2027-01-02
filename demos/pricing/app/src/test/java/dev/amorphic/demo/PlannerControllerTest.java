package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.Lookup;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The planner in the app (spec 05, pass 6): it plans a quote over the contracts in the catalogue and what is running,
 * and adds the recipe to the workshop, private to itself. Step 4: the serving version is in-process.
 */
@SpringBootTest(properties = "amorphic.addresses=../run/addresses/stage-4.yaml")
@AutoConfigureMockMvc
@DirtiesContext
// The tests share one workshop copy: planning comes before widening what was planned.
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.MethodName.class)
class PlannerControllerTest {

    static Path workshop;

    /** The workshop is written to, so the test works on a copy, never the demo's own file. */
    @DynamicPropertySource
    static void workshopCopy(DynamicPropertyRegistry registry) throws IOException {
        workshop = Files.createTempDirectory("workshop").resolve("workshop.yaml");
        Files.copy(Path.of("../run/workshop.yaml"), workshop);
        registry.add("amorphic.workshop", workshop::toString);
        // Publishing writes to the published catalogue too: a copy, with the schemas and test cases it names.
        Path published = Files.createTempDirectory("published");
        Files.copy(Path.of("../run/catalogue.yaml"), published.resolve("catalogue.yaml"));
        for (String folder : java.util.List.of("schemas", "cases")) {
            Files.createDirectories(published.resolve(folder));
            try (var files = Files.list(Path.of("../run").resolve(folder))) {
                for (Path f : files.toList()) {
                    Files.copy(f, published.resolve(folder).resolve(f.getFileName()));
                }
            }
        }
        registry.add("amorphic.catalogue", () -> published.resolve("catalogue.yaml").toString());
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CatalogueCache catalogue;

    @Test
    void plansAQuoteAndAddsTheRecipeToTheWorkshopOnce() throws Exception {
        mvc.perform(post("/planner/plans/quote"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan.steps", contains("pkg:amorphic/pricing-calc@1.1?lang=java")))
                .andExpect(jsonPath("$.recipe.address").value("pkg:outcome/quote@1.1"))
                .andExpect(jsonPath("$.recipe.added").value(true))
                .andExpect(jsonPath("$.recipe.visibility", containsString("planner")))
                .andExpect(jsonPath("$.recipe.steps[0].capability").value("pkg:amorphic/pricing-calc@1.*?lang=java"))
                .andExpect(jsonPath("$.recipe.steps[0].planned").value("pkg:amorphic/pricing-calc@1.1?lang=java"))
                .andExpect(jsonPath("$.recipe.steps[0].with.from").value("input.from"))
                .andExpect(jsonPath("$.recipe.steps[0].with.to").value("input.to"))
                .andExpect(jsonPath("$.recipe.steps[0].with.amount").value("input.amount"));
        assertThat(Files.readString(workshop)).contains("entry: pkg:outcome/quote@1.1").contains("pkg:plan/quote?hash=");

        // The same plan again: nothing new.
        String before = Files.readString(workshop);
        mvc.perform(post("/planner/plans/quote"))
                .andExpect(jsonPath("$.recipe.address").value("pkg:outcome/quote@1.1"))
                .andExpect(jsonPath("$.recipe.added").value(false));
        assertThat(Files.readString(workshop)).isEqualTo(before);

        // Only the planner may have it; callers are still served the published recipe.
        Address quote = Address.parse("pkg:outcome/quote");
        assertThat(catalogue.lookup(Lookup.of(quote, "planner", Visibility.Use.SERVE)).chosen())
                .hasToString("pkg:outcome/quote@1.1");
        assertThat(catalogue.lookup(Lookup.of(quote, "quote", Visibility.Use.SERVE)).chosen())
                .hasToString("pkg:outcome/quote@1.0");
        // Referred to compare, a caller still can't have it: it is private until its stage is widened to shadow.
        assertThat(catalogue.lookup(Lookup.of(quote, "quote", Visibility.Use.SHADOW)).chosen())
                .hasToString("pkg:outcome/quote@1.0");
        mvc.perform(get("/quote").param("amount", "100").param("from", "GBP").param("to", "USD"))
                .andExpect(status().isOk());
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("workshopCatalogue")
    dev.amorphic.catalogue.FileCatalogue workshopCatalogue;

    @Test
    void widenedToShadowThePlannersRecipeRunsBesideThePublishedOne() throws Exception {
        mvc.perform(post("/planner/plans/quote")).andExpect(status().isOk());
        // By hand, as ./demo widen does: a change appended to the workshop.
        Files.writeString(workshop, Files.readString(workshop) + """

                  - entry: pkg:outcome/quote@1.1
                    note: Widened to shadow by hand.
                    visibility: { stage: shadow }
                """);
        // The check made every second may have read the change already, so what matters is that it was accepted.
        workshopCatalogue.check();
        assertThat(workshopCatalogue.health().problem()).isNull();

        // The change event reaches the cache on another thread; until it does, an answer held from earlier quotes
        // still says 1.0.
        Address quote = Address.parse("pkg:outcome/quote@1.*");
        long until = System.currentTimeMillis() + 5000;
        while (!String.valueOf(catalogue.lookup(Lookup.of(quote, null, Visibility.Use.SHADOW)).chosen())
                .equals("pkg:outcome/quote@1.1") && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertThat(catalogue.lookup(Lookup.of(quote, null, Visibility.Use.SHADOW)).chosen())
                .hasToString("pkg:outcome/quote@1.1");
        assertThat(catalogue.lookup(Lookup.of(quote, null, Visibility.Use.SERVE)).chosen())
                .hasToString("pkg:outcome/quote@1.0");

        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/quote").param("amount", "100").param("from", "GBP").param("to", "USD"))
                    .andExpect(status().isOk());
        }
        String path = "$.outcomes[?(@.against == 'pkg:outcome/quote@1.1')]";
        long deadline = System.currentTimeMillis() + 5000;
        while (true) {
            try {
                mvc.perform(get("/evidence"))
                        .andExpect(jsonPath(path + ".outcome", contains("pkg:outcome/quote@1.0")))
                        .andExpect(jsonPath(path + ".total", contains(5)))
                        .andExpect(jsonPath(path + ".mismatches", contains(0)));
                break;
            } catch (AssertionError e) {
                if (System.currentTimeMillis() > deadline) {
                    throw e;
                }
                Thread.sleep(50);
            }
        }
    }

    /**
     * Story 2: with the module inside the app, batch-convert is running, so the planner can plan the account report
     * as positions, batch-convert, sum. In shadow it gives the same totals as the published recipe, with 3 calls
     * where the published one makes one per position to convert.
     */
    @Test
    void theAccountReportIsPlannedWithBatchConvertAndCostsFewerCalls() throws Exception {
        mvc.perform(post("/planner/plans/account-value"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available", hasItem("pkg:amorphic/batch-convert@1.0?lang=java")))
                .andExpect(jsonPath("$.plan.steps", contains("pkg:amorphic/positions@1.0?lang=java",
                        "pkg:amorphic/batch-convert@1.0?lang=java", "pkg:amorphic/sum@1.0?lang=java")))
                .andExpect(jsonPath("$.recipe.address").value("pkg:outcome/account-value@1.1"))
                .andExpect(jsonPath("$.recipe.steps[0].with.account").value("input.account"))
                .andExpect(jsonPath("$.recipe.steps[1].with.amounts").value("positions.positions"))
                .andExpect(jsonPath("$.recipe.steps[1].with.to").value("input.currency"))
                .andExpect(jsonPath("$.recipe.steps[2].with.amounts").value("batch-convert.amounts"));

        Files.writeString(workshop, Files.readString(workshop) + """

                  - entry: pkg:outcome/account-value@1.1
                    note: Widened to shadow by hand.
                    visibility: { stage: shadow }
                """);
        // The check made every second may have read the change already, so what matters is that it was accepted.
        workshopCatalogue.check();
        assertThat(workshopCatalogue.health().problem()).isNull();
        Address report = Address.parse("pkg:outcome/account-value@1.*");
        long until = System.currentTimeMillis() + 5000;
        while (!String.valueOf(catalogue.lookup(Lookup.of(report, null, Visibility.Use.SHADOW)).chosen())
                .equals("pkg:outcome/account-value@1.1") && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }

        for (int i = 0; i < 4; i++) {
            mvc.perform(get("/accounts/A-2002/value").param("currency", "USD")).andExpect(status().isOk());
        }
        String path = "$.outcomes[?(@.against == 'pkg:outcome/account-value@1.1')]";
        long deadline = System.currentTimeMillis() + 5000;
        while (true) {
            try {
                mvc.perform(get("/evidence"))
                        .andExpect(jsonPath(path + ".total", contains(4)))
                        .andExpect(jsonPath(path + ".mismatches", contains(0)))
                        // positions, one conversion for each of the 17 positions not in dollars, and sum
                        .andExpect(jsonPath(path + ".cost.served.calls", contains(19.0)))
                        .andExpect(jsonPath(path + ".cost.against.calls", contains(3.0)))
                        .andExpect(jsonPath(path + ".cost.against.runs", contains(4)));
                break;
            } catch (AssertionError e) {
                if (System.currentTimeMillis() > deadline) {
                    throw e;
                }
                Thread.sleep(50);
            }
        }

        // Published, as the governor does on approval: it serves, and the report reads the same, naming no step.
        var planned = catalogue.lookup(Lookup.of(Address.parse("pkg:outcome/account-value@1.1"), null,
                Visibility.Use.SHADOW)).recipe().chosen().orElseThrow();
        var change = JSON.createObjectNode().put("catalogue", "pkg:catalogue/published")
                .put("entry", "pkg:outcome/account-value@1.1").put("note", "Published by the test.");
        var aspects = change.putObject("aspects");
        dev.amorphic.catalogue.PlannedRecipes.aspects(planned, null).forEach(aspects::set);
        aspects.putObject("visibility").put("stage", "everyone");
        mvc.perform(post("/admin/catalogue/changes").contentType("application/json").content(change.toString()))
                .andExpect(status().isOk());
        until = System.currentTimeMillis() + 5000;
        while (!String.valueOf(catalogue.lookup(Lookup.of(report, null, Visibility.Use.SERVE)).chosen())
                .equals("pkg:outcome/account-value@1.1") && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        mvc.perform(get("/accounts/A-1001/value").param("currency", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("pkg:outcome/account-value@1.1"))
                .andExpect(jsonPath("$.total").value("2216.22"))
                .andExpect(jsonPath("$.positions[0].value").value("916.22"))
                .andExpect(jsonPath("$.positions[0].convertedBy").value("pkg:amorphic/batch-convert@1.0?lang=java"))
                .andExpect(jsonPath("$.positions[2].value").value("250.00"))
                .andExpect(jsonPath("$.positions[2].convertedBy").value(org.hamcrest.Matchers.nullValue()));
    }

    static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    @Test
    void anUnknownProblemIsNamed() throws Exception {
        mvc.perform(post("/planner/plans/bread"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", containsString("no problem called bread")))
                .andExpect(jsonPath("$.error", containsString("[quote, account-value]")));
    }
}

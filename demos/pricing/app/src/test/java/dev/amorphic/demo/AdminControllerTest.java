package dev.amorphic.demo;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** Starts the app on the stage 0 table and changes it over HTTP, without a restart. */
@SpringBootTest(properties = "amorphic.addresses=../run/addresses/stage-0.yaml")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class AdminControllerTest {

    @org.springframework.test.context.DynamicPropertySource
    static void decisions(org.springframework.test.context.DynamicPropertyRegistry registry) throws Exception {
        java.nio.file.Path file = java.nio.file.Files.createTempDirectory("decisions").resolve("decisions.jsonl");
        registry.add("amorphic.decisions", file::toString);
    }

    static final MediaType YAML = MediaType.parseMediaType("application/yaml");

    @Autowired
    MockMvc mvc;

    static String stage(String id) throws Exception {
        return Files.readString(Path.of("../run/addresses/stage-" + id + ".yaml"));
    }

    @Test
    void showsTheStartupTable() throws Exception {
        mvc.perform(get("/admin/address-table"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generation").value(1))
                .andExpect(jsonPath("$.table.capabilities.pricing-calc.serve.address")
                        .value("pkg:amorphic/pricing-calc@1.0?lang=python"));
    }

    @Test
    void appliesAStageTableLive() throws Exception {
        mvc.perform(post("/admin/address-table").contentType(YAML).header("X-Table-Source", "stage-1.yaml")
                        .content(stage("1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generation").value(2))
                .andExpect(jsonPath("$.source").value("stage-1.yaml"))
                .andExpect(jsonPath("$.routing").value(org.hamcrest.Matchers.containsString(
                        "shadow=pkg:amorphic/pricing-calc@1.0?lang=java")));
        mvc.perform(get("/evidence")).andExpect(jsonPath("$.generation").value(2));
    }

    @Test
    void aTableAppliedByHandIsRecordedAsADecision() throws Exception {
        mvc.perform(post("/admin/address-table").contentType(YAML).header("X-Table-Source", "stage-1.yaml")
                        .header("X-Decided-By", "sam")
                        .content(java.nio.file.Files.readString(java.nio.file.Path.of(
                                "../run/addresses/stage-1.yaml"))))
                .andExpect(status().isOk());
        mvc.perform(get("/decisions"))
                .andExpect(jsonPath("$[-1].how").value("by hand"))
                .andExpect(jsonPath("$[-1].by").value("sam"))
                .andExpect(jsonPath("$[-1].why").value("stage-1.yaml"))
                .andExpect(jsonPath("$[-1].generation").value(2));
    }

    @Test
    void whatIsAskedForIsRecordedInTheWordsItWasAskedIn() throws Exception {
        mvc.perform(post("/admin/instructions").contentType(MediaType.APPLICATION_JSON).header("X-Decided-By", "sam").content("""
                        { "wanted": "pkg:amorphic/pricing-calc?lang=java", "words": "The pricing should be in Java" }"""))
                .andExpect(status().isOk());
        mvc.perform(get("/decisions"))
                .andExpect(jsonPath("$[-1].change").value("instruction"))
                .andExpect(jsonPath("$[-1].by").value("sam"))
                .andExpect(jsonPath("$[-1].why").value("The pricing should be in Java"))
                .andExpect(jsonPath("$[-1].wanted").value("pkg:amorphic/pricing-calc?lang=java"));
    }

    @Test
    void onlySomethingInTheCatalogueCanBeAskedFor() throws Exception {
        for (String bad : java.util.List.of("{}", "{ \"wanted\": \"java\", \"words\": \"Java\" }",
                "{ \"wanted\": \"pkg:amorphic/tea\", \"words\": \"Tea\" }")) {
            mvc.perform(post("/admin/instructions").contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        }
    }

    @Test
    void whatSomebodyAddsToTheCatalogueIsRecordedWithTheChangeItWas() throws Exception {
        mvc.perform(post("/admin/catalogue/added").contentType(MediaType.APPLICATION_JSON).header("X-Decided-By", "sam")
                .content("{ \"what\": \"released Java 1.1\" }")).andExpect(status().isOk());
        mvc.perform(get("/decisions"))
                .andExpect(jsonPath("$[-1].change").value("catalogue"))
                .andExpect(jsonPath("$[-1].how").value("by hand"))
                .andExpect(jsonPath("$[-1].catalogue").value("pkg:catalogue/published"))
                .andExpect(jsonPath("$[-1].catalogueChangeNumber").isNotEmpty());
    }

    @Autowired
    dev.amorphic.governor.DecisionLog decisionLog;

    @Autowired
    dev.amorphic.demo.pricing.ReloadableRouting routing;

    @Test
    void aRedeployIsRecordedOnceWithTheTableTheAppStartedWith() throws Exception {
        DeployRecorder deploy = new DeployRecorder(decisionLog, routing, java.time.Clock.systemUTC(),
                "../run/addresses/stage-0.yaml", "d-1", "sam", "stage-4a.yaml", "g7-shadow-in-process");
        deploy.record();
        deploy.record();  // the same deploy, restarted
        mvc.perform(get("/decisions"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].how").value("redeployed for an approval"))
                .andExpect(jsonPath("$[0].proposal").value("g7-shadow-in-process"))
                .andExpect(jsonPath("$[0].by").value("sam"))
                .andExpect(jsonPath("$[0].generation").value(1))
                .andExpect(jsonPath("$[0].table").value(stage("0")));
    }

    @Test
    void aDeployByHandSaysSo() throws Exception {
        new DeployRecorder(decisionLog, routing, java.time.Clock.systemUTC(),
                "../run/addresses/stage-0.yaml", "d-2", "sam", "stage-4a.yaml", "").record();
        mvc.perform(get("/decisions"))
                .andExpect(jsonPath("$[0].how").value("by hand, deploying the app"))
                .andExpect(jsonPath("$[0].why").value("stage-4a.yaml"));
    }

    @Test
    void rejectsATableItCannotHonourAndKeepsTheCurrentOne() throws Exception {
        String wrongVersion = stage("4").replace("@1.1", "@9.9");
        mvc.perform(post("/admin/address-table").contentType(YAML).content(wrongVersion))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("version 9.9")))
                .andExpect(jsonPath("$.generation").value(1));
        mvc.perform(get("/admin/address-table")).andExpect(jsonPath("$.generation").value(1));
    }

    @Test
    void rejectsMalformedYaml() throws Exception {
        mvc.perform(post("/admin/address-table").contentType(YAML).content("capabilities: ["))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}

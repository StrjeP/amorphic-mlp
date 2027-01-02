package dev.amorphic.demo;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

class InventoryControllerTest {

    /** Stage 0 in a test JVM: py-pricing isn't running, so it can't answer /health. */
    @Nested
    @SpringBootTest(properties = "amorphic.addresses=../run/addresses/stage-0.yaml")
    @AutoConfigureMockMvc
    @DirtiesContext
    @org.springframework.test.context.ContextConfiguration(initializers = LaterCatalogue.class)
    class RemoteStage {
        @Autowired
        MockMvc mvc;

        @Test
        void reportsAnAddressThatDoesNotAnswerAndTooLittleEvidence() throws Exception {
            mvc.perform(get("/inventory"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ready").value(false))
                    .andExpect(jsonPath("$.placements[0].address").value("pkg:amorphic/pricing-calc@1.0?lang=python"))
                    .andExpect(jsonPath("$.placements[0].health.status").value("DOWN"))
                    .andExpect(jsonPath("$.notReadyBecause", hasItem(containsString("isn't answering its health check"))))
                    .andExpect(jsonPath("$.notReadyBecause", hasItem(containsString("only 0 of the 100 calls"))));
        }

        @Test
        void showsTheToolingInTheCatalogue() throws Exception {
            mvc.perform(get("/inventory"))
                    .andExpect(jsonPath("$.catalogue[?(@.capability == 'inventory')].runningAs",
                            hasItem(containsString("inside the app (the default"))))
                    .andExpect(jsonPath("$.catalogue[?(@.capability == 'catalogue')].runningAs",
                            hasItem(containsString("inside the app (the default"))))
                    .andExpect(jsonPath("$.catalogueCache.where").value("in-process, from catalogue.yaml"))
                    .andExpect(jsonPath("$.catalogueCache.stale").value(false))
                    .andExpect(jsonPath("$.catalogue[?(@.capability == 'governor')].runningAs",
                            hasItem(containsString("inside the app (the default"))));
        }

        @Test
        void followsTheLiveTableAfterAHotReload() throws Exception {
            String stage1 = Files.readString(Path.of("../run/addresses/stage-1.yaml"));
            mvc.perform(post("/admin/address-table").contentType(MediaType.parseMediaType("application/yaml"))
                    .content(stage1)).andExpect(status().isOk());
            mvc.perform(get("/inventory"))
                    .andExpect(jsonPath("$.generation").value(2))
                    .andExpect(jsonPath("$.placements.length()").value(2))
                    .andExpect(jsonPath("$.problems", hasItem(containsString("withdrawn"))));
        }
    }

    /** Step 4 with core on the test classpath: the serving version is in-process, so nothing is probed. */
    @Nested
    @SpringBootTest(properties = {
            "amorphic.addresses=../run/addresses/stage-4.yaml",
            "amorphic.inventory.min-evidence=0"})
    @AutoConfigureMockMvc
    @DirtiesContext
    @org.springframework.test.context.ContextConfiguration(initializers = LaterCatalogue.class)
    class LocalStage {
        @Autowired
        MockMvc mvc;

        @Test
        void readyWithAnInProcessServing() throws Exception {
            mvc.perform(get("/inventory"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ready").value(true))
                    .andExpect(jsonPath("$.placements[0].health.status").value("IN_PROCESS"))
                    .andExpect(jsonPath("$.problems.length()").value(0));
        }
    }
}

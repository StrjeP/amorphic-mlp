package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Step 4 with the pricing module on the test classpath: Java 1.1 is inside the app, and Python isn't running. */
@SpringBootTest(properties = "amorphic.addresses=../run/addresses/stage-4.yaml")
@AutoConfigureMockMvc
@DirtiesContext
@org.springframework.test.context.ContextConfiguration(initializers = LaterCatalogue.class)
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    ResultActions ask(String wanted, String amount) throws Exception {
        return mvc.perform(get("/ask").param("wanted", wanted).param("amount", amount).param("from", "GBP")
                .param("to", "USD").param("caller", "me"));
    }

    @Test
    void theAppFollowsTheDirectionsAndLeavesNoEvidence() throws Exception {
        String before = evidence();
        ask("pkg:amorphic/pricing-calc?lang=java", "100").andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("directions"))
                .andExpect(jsonPath("$.use").value("pkg:amorphic/pricing-calc@1.1?lang=java"))
                .andExpect(jsonPath("$.where").isEmpty())
                .andExpect(jsonPath("$.amount").value("125.00"))
                .andExpect(jsonPath("$.answeredBy", containsString("host=demo-app-dev")));
        assertThat(evidence()).isEqualTo(before);
    }

    String evidence() throws Exception {
        return mvc.perform(get("/evidence")).andReturn().getResponse().getContentAsString();
    }

    @Test
    void aNoComesWithAReasonForEachVersion() throws Exception {
        ask("pkg:amorphic/pricing-calc?lang=python", "100").andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("no"))
                .andExpect(jsonPath("$.amount").doesNotExist())
                .andExpect(jsonPath("$.others[?(@.version == 'pkg:amorphic/pricing-calc@1.0?lang=python')].reason",
                        hasItem("NOT_RUNNING")))
                .andExpect(jsonPath("$.others[?(@.version == 'pkg:amorphic/pricing-calc@1.1?lang=java')].failed[0]",
                        hasItem("lang=python")));
    }

    @Test
    void aRequestThatMakesNoSenseIsRefused() throws Exception {
        ask("pricing please", "100").andExpect(status().isBadRequest());
        ask("pkg:amorphic/sum", "100").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("needs a pricing-calc")));
        ask("pkg:amorphic/pricing-calc", "lots").andExpect(status().isBadRequest());
    }
}

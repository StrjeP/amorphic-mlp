package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.Lookup;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole way from the workshop to published (spec 05, pass 7): the planner adds a recipe, private to itself; the
 * governor proposes widening it to shadow and a human approves; it runs beside the published recipe; once its results
 * have matched on enough requests the governor proposes publishing it, a human approves, and it serves. Stage 4: the
 * serving is in-process, so nothing else needs moving.
 */
@SpringBootTest(properties = {
        "amorphic.addresses=../run/addresses/stage-4.yaml",
        "amorphic.inventory.min-evidence=0"})
@AutoConfigureMockMvc
@DirtiesContext
class GovernorPublishesTest {

    static final ObjectMapper JSON = new ObjectMapper();
    static Path published;
    static Path workshop;

    /** Both catalogues are written to, so the test works on copies (the published one with the files it names). */
    @DynamicPropertySource
    static void copies(DynamicPropertyRegistry registry) throws IOException {
        published = LaterCatalogue.copy();
        workshop = published.resolveSibling("workshop.yaml");
        Files.copy(Path.of("../run/workshop.yaml"), workshop);
        registry.add("amorphic.catalogue", published::toString);
        registry.add("amorphic.workshop", workshop::toString);
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    CatalogueCache catalogue;

    JsonNode propose() throws Exception {
        return JSON.readTree(mvc.perform(post("/governor/proposals")).andReturn().getResponse().getContentAsString());
    }

    void quotes(int n) throws Exception {
        for (int i = 0; i < n; i++) {
            mvc.perform(get("/quote").param("amount", "100").param("from", "GBP").param("to", "USD"))
                    .andExpect(status().isOk());
        }
    }

    static void eventually(Supplier<Boolean> check) throws InterruptedException {
        long until = System.currentTimeMillis() + 5000;
        while (!check.get() && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertThat(check.get()).isTrue();
    }

    String chosen(Visibility.Use use) {
        return String.valueOf(catalogue.lookup(Lookup.of(Address.parse("pkg:outcome/quote@1.*"), null, use)).chosen());
    }

    @Test
    void aPlannedRecipeIsWidenedThenPublishedEachOnAHumansApproval() throws Exception {
        mvc.perform(post("/planner/plans/quote")).andExpect(jsonPath("$.recipe.added").value(true));
        mvc.perform(get("/quote").param("amount", "100").param("from", "GBP").param("to", "USD"))
                .andExpect(jsonPath("$.outcome").value("pkg:outcome/quote@1.0"));

        // Private to the planner: the governor proposes running it in shadow, a change to the workshop.
        JsonNode widen = propose();
        assertThat(widen.path("status").asText()).as(widen.toString()).isEqualTo("proposed");
        JsonNode p = widen.path("proposal");
        assertThat(p.path("rule").asText()).isEqualTo("shadow-new-recipe");
        assertThat(p.path("change").path("catalogue").asText()).isEqualTo("pkg:catalogue/workshop");
        mvc.perform(post("/governor/proposals/" + p.path("id").asText() + "/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("changed"))
                .andExpect(jsonPath("$.catalogue").value("pkg:catalogue/workshop"));
        assertThat(Files.readString(workshop)).contains("Widened to shadow: governor proposal");
        eventually(() -> chosen(Visibility.Use.SHADOW).equals("pkg:outcome/quote@1.1"));
        assertThat(chosen(Visibility.Use.SERVE)).isEqualTo("pkg:outcome/quote@1.0");

        // In shadow, short of the gate: waiting.
        quotes(10);
        eventually(() -> {
            try {
                return propose().path("status").asText().equals("waiting");
            } catch (Exception e) {
                return false;
            }
        });

        // Past it: the governor proposes publishing, a change to the published catalogue.
        quotes(100);
        JsonNode[] publish = new JsonNode[1];
        eventually(() -> {
            try {
                publish[0] = propose();
                return publish[0].path("status").asText().equals("proposed");
            } catch (Exception e) {
                return false;
            }
        });
        p = publish[0].path("proposal");
        assertThat(p.path("rule").asText()).isEqualTo("publish-recipe");
        assertThat(p.path("change").path("catalogue").asText()).isEqualTo("pkg:catalogue/published");
        mvc.perform(post("/governor/proposals/" + p.path("id").asText() + "/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("changed"))
                .andExpect(jsonPath("$.catalogue").value("pkg:catalogue/published"));
        assertThat(Files.readString(published)).contains("entry: pkg:outcome/quote@1.1")
                .contains("Published from pkg:catalogue/workshop");

        // Published, for everyone: it serves.
        eventually(() -> chosen(Visibility.Use.SERVE).equals("pkg:outcome/quote@1.1"));
        mvc.perform(get("/quote").param("amount", "100").param("from", "GBP").param("to", "USD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value("125.00"))
                .andExpect(jsonPath("$.outcome").value("pkg:outcome/quote@1.1"));

        // Nothing that runs was built for version 1.0 of the specification, which has a known problem: the last thing to do.
        eventually(() -> {
            try {
                publish[0] = propose();
                return publish[0].path("status").asText().equals("proposed");
            } catch (Exception e) {
                return false;
            }
        });
        p = publish[0].path("proposal");
        assertThat(p.path("rule").asText()).isEqualTo("withdraw-old-spec");
        mvc.perform(post("/governor/proposals/" + p.path("id").asText() + "/approve"))
                .andExpect(jsonPath("$.status").value("changed"))
                .andExpect(jsonPath("$.catalogue").value("pkg:catalogue/published"));
        Address python = Address.parse("pkg:amorphic/pricing-calc@1.0?lang=python");
        eventually(() -> catalogue.listing().catalogue().capabilities().get("pricing-calc").versions().stream()
                .filter(v -> v.address().equals(python)).allMatch(v -> v.withdrawn() != null));
        mvc.perform(post("/governor/proposals"))
                .andExpect(jsonPath("$.status").value("no-change"))
                .andExpect(jsonPath("$.reason", containsString("nowhere further to go")));
    }

    @Test
    void theAdminEndpointRefusesACatalogueItDoesNotKnow() throws Exception {
        mvc.perform(post("/admin/catalogue/changes").contentType("application/json").content("""
                {"catalogue": "pkg:catalogue/elsewhere", "entry": "pkg:outcome/quote@9.0", "aspects": {}}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.added").value(false))
                .andExpect(jsonPath("$.reason", containsString("no catalogue called pkg:catalogue/elsewhere")));
    }
}

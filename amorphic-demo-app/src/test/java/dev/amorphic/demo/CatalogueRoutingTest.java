package dev.amorphic.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.Subscriber;
import dev.amorphic.inventory.Tooling;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The catalogue goes where the address table says (spec 05), like the inventory and governor. A stub HTTP server
 * stands in for the catalogue service, serving the demo's own catalogue.
 */
@SpringBootTest(properties = {
        "amorphic.addresses=../amorphic-demo-env/addresses/stage-4.yaml",
        "amorphic.inventory.min-evidence=0"})
@AutoConfigureMockMvc
@DirtiesContext
class CatalogueRoutingTest {

    static final MediaType YAML = MediaType.parseMediaType("application/yaml");

    @Autowired
    MockMvc mvc;

    @Autowired
    CatalogueCache kept;

    FileCatalogue served;
    HttpServer stub;
    String stubUrl;
    final List<String> subscribers = new ArrayList<>();

    @BeforeEach
    void startStub() throws Exception {
        served = new FileCatalogue(Path.of("../amorphic-demo-env/catalogue.yaml"), Tooling.CATALOGUE_ADDRESS);
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/catalogue", ex -> ToolingRoutingTest.reply(ex, 200,
                CatalogueJson.copy(served.read()).toString()));
        stub.createContext("/subscriptions", ex -> {
            String id = CatalogueJson.parse(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8))
                    .path("subscriber").asText();
            subscribers.add(id);
            ToolingRoutingTest.reply(ex, 200, CatalogueJson.renewal(served.address(), served.subscribe(named(id)))
                    .toString());
        });
        stub.createContext("/health", ex -> ToolingRoutingTest.reply(ex, 200, "{\"status\":\"ok\"}"));
        stub.start();
        stubUrl = "http://127.0.0.1:" + stub.getAddress().getPort();
    }

    @AfterEach
    void stopStub() throws Exception {
        stub.stop(0);
        // Put the catalogue back in-process for the next test.
        apply(table("{ type: local }"));
    }

    static Subscriber named(String id) {
        return new Subscriber() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public void changed(dev.amorphic.addressing.Address c, String version) {}
        };
    }

    String table(String catalogue) throws Exception {
        return Files.readString(Path.of("../amorphic-demo-env/addresses/stage-4.yaml"))
                + "  catalogue:\n    champion:\n      address: " + Tooling.CATALOGUE_ADDRESS + "\n      binding: "
                + catalogue + "\n";
    }

    void apply(String yaml) throws Exception {
        mvc.perform(post("/admin/address-table").contentType(YAML).content(yaml)).andExpect(status().isOk());
    }

    @Test
    void theAppServesItsCopyWithItsState() throws Exception {
        mvc.perform(get("/catalogue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value(Tooling.CATALOGUE_ADDRESS.toString()))
                .andExpect(jsonPath("$.version", startsWith("sha256:")))
                .andExpect(jsonPath("$.catalogue.capabilities.catalogue.kind").value("tooling"))
                .andExpect(jsonPath("$.status.where").value("in-process, from catalogue.yaml"))
                .andExpect(jsonPath("$.status.stale").value(false));
    }

    @Test
    void aRemoteCatalogueIsReadAndSubscribedToWithTheSameContent() throws Exception {
        String before = kept.copy().version();
        apply(table("{ type: remote, url: " + stubUrl + " }"));
        assertThat(subscribers).contains("http://localhost:8080/admin/catalogue-changed");
        assertThat(kept.copy().version()).isEqualTo(before);
        mvc.perform(get("/catalogue"))
                .andExpect(jsonPath("$.status.where").value("remote at " + stubUrl))
                .andExpect(jsonPath("$.version").value(before));
        mvc.perform(get("/inventory"))
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.placements[?(@.capability == 'catalogue')].health.status", hasItem("UP")))
                .andExpect(jsonPath("$.catalogueCopy.where").value("remote at " + stubUrl));
        mvc.perform(get("/quote").param("amount", "10.00").param("from", "GBP").param("to", "USD"))
                .andExpect(status().isOk());
    }

    @Test
    void aCatalogueThatCannotBeReachedLeavesTheCopyStaleAndTheAppWorking() throws Exception {
        apply(table("{ type: remote, url: " + stubUrl + " }"));
        stub.stop(0);
        kept.renew();
        mvc.perform(get("/catalogue"))
                .andExpect(jsonPath("$.status.stale").value(true))
                .andExpect(jsonPath("$.status.error", containsString("can't be reached")));
        mvc.perform(get("/inventory"))
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.notReadyBecause", hasItem(containsString("the catalogue (remote at " + stubUrl
                        + ") can't be reached"))));
        // Quotes still work, on the copy the app has.
        mvc.perform(get("/quote").param("amount", "10.00").param("from", "GBP").param("to", "USD"))
                .andExpect(status().isOk());
    }

    @Test
    void aTableThatPutsTheCatalogueWhereItCannotBeReadIsRefused() throws Exception {
        mvc.perform(post("/admin/address-table").contentType(YAML)
                        .content(table("{ type: remote, url: http://127.0.0.1:1 }")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("the table puts the catalogue remote at "
                        + "http://127.0.0.1:1, but it can't be read there")));
        mvc.perform(get("/catalogue")).andExpect(jsonPath("$.status.where").value("in-process, from catalogue.yaml"));
    }

    @Test
    void aChangeEventForTheVersionTheAppHasChangesNothing() throws Exception {
        String version = kept.copy().version();
        mvc.perform(post("/admin/catalogue-changed").contentType(MediaType.APPLICATION_JSON)
                        .content(CatalogueJson.event(Tooling.CATALOGUE_ADDRESS, version).toString()))
                .andExpect(status().isNoContent());
        assertThat(kept.copy().version()).isEqualTo(version);
    }
}

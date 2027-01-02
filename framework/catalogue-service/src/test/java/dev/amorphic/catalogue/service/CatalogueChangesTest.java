package dev.amorphic.catalogue.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.RemoteCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * A catalogue service that takes changes from the governor (spec 05, section 42), over a copy of the demo's store: a
 * remote writer appends through {@code POST /changes}, and the log's rules still hold.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"amorphic.instance=catalogue-test", "amorphic.catalogue.writers=governor"})
class CatalogueChangesTest {

    static final Address NAME = Address.parse("pkg:catalogue/published");
    static Path store;

    @DynamicPropertySource
    static void copy(DynamicPropertyRegistry registry) throws IOException {
        Path env = Path.of("../../demos/pricing/run");
        Path dir = Files.createTempDirectory("catalogue");
        store = dir.resolve("catalogue.yaml");
        Files.copy(env.resolve("catalogue.yaml"), store);
        for (String folder : java.util.List.of("schemas", "cases")) {
            Files.createDirectories(dir.resolve(folder));
            try (var files = Files.list(env.resolve(folder))) {
                for (Path f : files.toList()) {
                    Files.copy(f, dir.resolve(folder).resolve(f.getFileName()));
                }
            }
        }
        registry.add("amorphic.catalogue.store", store::toString);
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate http;

    @Test
    void theGovernorMayAppendAndNoOneElse() throws Exception {
        RemoteCatalogue remote = new RemoteCatalogue(NAME, "http://localhost:" + port);
        String before = CatalogueJson.readListing(http.getForObject("/listing", String.class)).changeNumber();
        JsonNode about = new ObjectMapper().readTree("{\"description\": \"Published by a test.\"}");

        var added = remote.append("governor", Address.parse("pkg:amorphic/greeter"),
                Map.of("about", new ObjectMapper().readTree("{\"kind\": \"capability\", \"description\": \"Greets.\"}")),
                "Added by the governor.");
        assertThat(added).as(added.toString()).isInstanceOf(FileCatalogue.Added.class);
        assertThat(((FileCatalogue.Added) added).changeNumber()).isEqualTo(String.valueOf(Integer.parseInt(before) + 1));
        assertThat(Files.readString(store)).contains("entry: pkg:amorphic/greeter").contains("Added by the governor.");

        var refused = remote.append("planner", Address.parse("pkg:outcome/quote@1.0"), Map.of("about", about), null);
        assertThat(((FileCatalogue.Refused) refused).reason()).contains("planner");
        // The log's rules still hold: a version needs its capability's entry first.
        var broken = remote.append("governor", Address.parse("pkg:amorphic/nothing@1.0?lang=java"), Map.of(), null);
        assertThat(broken).isInstanceOf(FileCatalogue.Refused.class);
    }
}

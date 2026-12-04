package dev.amorphic.catalogue.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueJson;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.RemoteCatalogue;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.web.client.TestRestTemplate;

/** The service serves the demo's catalogue and takes subscriptions; a remote reader keeps a copy of it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "amorphic.instance=catalogue-test")
class CatalogueServiceTest {

    static final Address ADDRESS = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate http;

    @Test
    void servesTheWholeCatalogueWithItsVersion() {
        var copy = CatalogueJson.readCopy(http.getForObject("/catalogue", String.class));
        assertThat(copy.address()).isEqualTo(ADDRESS);
        assertThat(copy.catalogue().capabilities()).containsKey("catalogue");
        assertThat(http.getForObject("/health", String.class)).contains("\"status\":\"ok\"").contains(copy.version());
        assertThat(http.getForObject("/meta", String.class)).contains("catalogue-test").contains(ADDRESS.toString());
    }

    @Test
    void aRemoteReaderKeepsACopyAndHoldsALease() {
        RemoteCatalogue remote = new RemoteCatalogue(ADDRESS, "http://localhost:" + port);
        CatalogueCache kept = new CatalogueCache("http://localhost:9/events", remote, Clock.systemUTC());
        assertThat(kept.status().stale()).isFalse();
        assertThat(http.getForObject("/health", String.class)).contains("\"subscribers\":1");
        kept.close();
        assertThat(http.getForObject("/health", String.class)).contains("\"subscribers\":0");
    }

    @Test
    void aSubscriberMustBeAUrl() {
        var r = http.postForEntity("/subscriptions", java.util.Map.of("subscriber", "nope"), String.class);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
    }
}

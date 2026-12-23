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

/** The service answers lookups on the demo's catalogue and takes subscriptions; a remote reader keeps a cache. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "amorphic.instance=catalogue-test")
class CatalogueServiceTest {

    /** The software this service is, which /meta reports. */
    static final Address ADDRESS = Address.parse("pkg:amorphic/catalogue@0.1?lang=java");
    /** The catalogue it serves, by name, which every answer carries. */
    static final Address NAME = Address.parse("pkg:catalogue/published");

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate http;

    @Test
    void answersLookupsTheListingAndThePolicyWithTheVersion() {
        var listing = CatalogueJson.readListing(http.getForObject("/listing", String.class));
        assertThat(listing.address()).isEqualTo(NAME);
        assertThat(listing.catalogue().capabilities()).containsKey("catalogue");
        assertThat(listing.catalogue().outcomes()).extracting(r -> r.address().toString())
                .contains("pkg:outcome/quote@1.0");
        assertThat(listing.catalogue().schemas()).isEmpty();
        var answer = CatalogueJson.readAnswer(http.getForObject("/lookup?address={a}", String.class,
                "pkg:outcome/quote"));
        assertThat(answer.chosen()).hasToString("pkg:outcome/quote@1.0");
        assertThat(answer.changeNumber()).isEqualTo(listing.changeNumber());
        assertThat(CatalogueJson.readPolicy(http.getForObject("/policy", String.class)).acceptUndeclared()).isFalse();
        assertThat(http.getForEntity("/lookup?address=pkg:outcome/quote&use=often", String.class)
                .getStatusCode().value()).isEqualTo(400);
        assertThat(http.getForObject("/health", String.class)).contains("\"status\":\"ok\"").contains(listing.changeNumber());
        assertThat(http.getForObject("/meta", String.class)).contains("catalogue-test").contains(ADDRESS.toString());
    }

    @Test
    void aRemoteReaderKeepsACacheAndHoldsALease() {
        RemoteCatalogue remote = new RemoteCatalogue(NAME, "http://localhost:" + port);
        CatalogueCache kept = new CatalogueCache("http://localhost:9/events", remote, Clock.systemUTC());
        assertThat(kept.status().stale()).isFalse();
        assertThat(http.getForObject("/health", String.class)).contains("\"subscribers\":1");
        kept.close();
        assertThat(http.getForObject("/health", String.class)).contains("\"subscribers\":0");
    }

    @Test
    void takesNoChangesByDefault() {
        var r = new RemoteCatalogue(NAME, "http://localhost:" + port).append("governor",
                Address.parse("pkg:outcome/quote@1.1"), java.util.Map.of(), null);
        assertThat(r).isInstanceOf(dev.amorphic.catalogue.FileCatalogue.Refused.class);
        assertThat(((dev.amorphic.catalogue.FileCatalogue.Refused) r).reason()).contains("governor");
    }

    @Test
    void aSubscriberMustBeAUrl() {
        var r = http.postForEntity("/subscriptions", java.util.Map.of("subscriber", "nope"), String.class);
        assertThat(r.getStatusCode().value()).isEqualTo(400);
    }
}

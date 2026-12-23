package dev.amorphic.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Visibility;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** More than one catalogue (spec 05, pass 5): names, links, referrals, and a reader joining answers. Neutral examples. */
class CatalogueWorkshopTest {

    static final Address PUBLISHED = Address.parse("pkg:catalogue/published");
    static final Address WORKSHOP = Address.parse("pkg:catalogue/workshop");
    static final Address GREETER = Address.parse("pkg:amorphic/greeter@1.*");
    static final Address GREETER_1_0 = Address.parse("pkg:amorphic/greeter@1.0?lang=java");
    static final Address GREETER_1_1 = Address.parse("pkg:amorphic/greeter@1.1?lang=java");
    static final Address GREETER_1_2 = Address.parse("pkg:amorphic/greeter@1.2?lang=java");

    static final String PUBLISHED_LOG = """
            changes:
              - entry: pkg:amorphic/greeter
                about: { kind: capability, description: Says hello. }
              - entry: pkg:amorphic/greeter@1.0?lang=java
                placement: { locations: [local] }
              - entry: pkg:catalogue/workshop
                about: { description: Work in progress. }
                link: { covers: [ pkg:amorphic/greeter, "pkg:outcome/*" ], callers: [ planner ], uses: [ shadow ] }
            """;

    static final String WORKSHOP_LOG = """
            changes:
              - entry: pkg:amorphic/greeter
                about: { kind: capability, description: Says hello. }
              - entry: pkg:amorphic/greeter@1.1?lang=java
                placement: { locations: [local] }
            """;

    @TempDir
    Path dir;
    Path workshopStore;
    FileCatalogue published;
    FileCatalogue workshop;

    @BeforeEach
    void stores() throws IOException {
        Path p = dir.resolve("catalogue.yaml");
        workshopStore = dir.resolve("workshop.yaml");
        Files.writeString(p, PUBLISHED_LOG);
        Files.writeString(workshopStore, WORKSHOP_LOG);
        published = new FileCatalogue(p, PUBLISHED, Clock.systemUTC(), Runnable::run);
        workshop = new FileCatalogue(workshopStore, WORKSHOP, Clock.systemUTC(), Runnable::run);
    }

    @AfterEach
    void close() {
        published.close();
        workshop.close();
    }

    CatalogueCache cache(CatalogueSource referred) {
        return new CatalogueCache("reader", published, Catalogues.of(Map.of(WORKSHOP, referred)), Clock.systemUTC());
    }

    @Test
    void aCatalogueRefersOnlyTheCallersItsLinkNames() {
        Answer anyone = published.lookup(Lookup.of(GREETER));
        assertThat(anyone.referrals()).isEmpty();
        assertThat(anyone.chosen()).isEqualTo(GREETER_1_0);
        assertThat(anyone.catalogue()).isEqualTo(PUBLISHED);

        assertThat(published.lookup(Lookup.of(GREETER, "planner", Visibility.Use.SERVE)).referrals())
                .containsExactly(WORKSHOP);
        assertThat(published.lookup(Lookup.tooling(GREETER)).referrals()).containsExactly(WORKSHOP);
        assertThat(published.lookup(Lookup.of(Address.parse("pkg:outcome/quote"), "planner",
                Visibility.Use.SERVE)).referrals()).containsExactly(WORKSHOP);
        assertThat(published.lookup(Lookup.of(Address.parse("pkg:schema/greeting@1.0"), "planner",
                Visibility.Use.SERVE)).referrals()).isEmpty();
        // The catalogue answers from its own entries only: it refers, it doesn't ask.
        assertThat(published.lookup(Lookup.tooling(GREETER)).entries().versions("greeter")).hasSize(1);
    }

    @Test
    void anyoneIsReferredToCompareButOnlyTheCallersNamedToServe() {
        assertThat(published.lookup(Lookup.of(GREETER, "quote", Visibility.Use.SERVE)).referrals()).isEmpty();
        assertThat(published.lookup(Lookup.of(GREETER, "quote", Visibility.Use.CANARY)).referrals()).isEmpty();
        assertThat(published.lookup(Lookup.of(GREETER, "quote", Visibility.Use.SHADOW)).referrals())
                .containsExactly(WORKSHOP);

        // Followed, the workshop's version is chosen to compare, and never to serve.
        CatalogueCache cache = cache(workshop);
        assertThat(cache.lookup(Lookup.of(GREETER, "quote", Visibility.Use.SHADOW)).chosen()).isEqualTo(GREETER_1_1);
        assertThat(cache.lookup(Lookup.of(GREETER, "quote", Visibility.Use.SERVE)).chosen()).isEqualTo(GREETER_1_0);
    }

    @Test
    void theReaderFollowsAndChoosesAgainOverEverythingGiven() {
        CatalogueCache cache = cache(workshop);
        assertThat(cache.lookup(Lookup.of(GREETER)).chosen()).isEqualTo(GREETER_1_0);

        Answer planner = cache.lookup(Lookup.of(GREETER, "planner", Visibility.Use.SERVE));
        assertThat(planner.chosen()).isEqualTo(GREETER_1_1);
        assertThat(planner.entries().versions("greeter")).extracting(Catalogue.Version::address)
                .containsExactly(GREETER_1_0, GREETER_1_1);
        assertThat(planner.sources()).containsExactly(Map.entry(PUBLISHED, "3"), Map.entry(WORKSHOP, "2"));
        assertThat(planner.warnings()).isEmpty();

        Answer back = CatalogueJson.readAnswer(CatalogueJson.answer(planner).toString());
        assertThat(back.sources()).isEqualTo(planner.sources());
        assertThat(back.entries().versions("greeter")).hasSize(2);

        assertThat(cache.status().others()).singleElement()
                .isEqualTo(new CatalogueCache.Other(WORKSHOP, "2", "in-process, from workshop.yaml", false));
    }

    @Test
    void theListingTakesInEveryLinkedCatalogue() {
        CatalogueCopy listing = cache(workshop).listing();
        assertThat(listing.catalogue().versions("greeter")).hasSize(2);
        assertThat(listing.sources()).containsOnlyKeys(PUBLISHED, WORKSHOP);
        CatalogueCopy back = CatalogueJson.readListing(CatalogueJson.listing(listing).toString());
        assertThat(back.catalogue().versions("greeter")).extracting(Catalogue.Version::address)
                .containsExactly(GREETER_1_0, GREETER_1_1);
        assertThat(back.sources()).isEqualTo(listing.sources());
    }

    @Test
    void anEventFromAReferredCatalogueMarksWhatItTouches() throws IOException {
        CatalogueCache cache = cache(workshop);
        Lookup planner = Lookup.of(GREETER, "planner", Visibility.Use.SERVE);
        assertThat(cache.lookup(planner).chosen()).isEqualTo(GREETER_1_1);

        Files.writeString(workshopStore, WORKSHOP_LOG + """
                  - entry: pkg:amorphic/greeter@1.2?lang=java
                    placement: { locations: [local] }
                """);
        assertThat(workshop.check()).isTrue();
        assertThat(cache.lookup(planner).chosen()).isEqualTo(GREETER_1_2);
        assertThat(cache.status().others()).singleElement().extracting(CatalogueCache.Other::changeNumber).isEqualTo("3");
    }

    @Test
    void aReferredCatalogueThatCannotBeReachedLeavesTheRest() {
        CatalogueServingTest.CountingSource down = new CatalogueServingTest.CountingSource(workshop);
        down.down = true;
        CatalogueCache cache = cache(down);
        Answer a = cache.lookup(Lookup.of(GREETER, "planner", Visibility.Use.SERVE));
        assertThat(a.chosen()).isEqualTo(GREETER_1_0);
        assertThat(a.warnings()).singleElement().asString().contains("referred to pkg:catalogue/workshop")
                .contains("can't be reached").contains("answered without it");
        assertThat(cache.status().others()).singleElement().extracting(CatalogueCache.Other::stale).isEqualTo(true);

        Answer unknown = new CatalogueCache("reader", published, Clock.systemUTC())
                .lookup(Lookup.of(GREETER, "planner", Visibility.Use.SERVE));
        assertThat(unknown.chosen()).isEqualTo(GREETER_1_0);
        assertThat(unknown.warnings()).singleElement().asString().contains("doesn't know how to reach");
    }

    @Test
    void aLinkFollowsItsSchema() throws IOException {
        Files.writeString(dir.resolve("catalogue.yaml"), PUBLISHED_LOG + """
                  - entry: pkg:catalogue/elsewhere
                    link: { covers: [ "greeter" ] }
                """);
        assertThat(published.check()).isFalse();
        assertThat(published.health().problem()).contains("its link doesn't follow pkg:schema/catalogue-link@1.0");
    }
}

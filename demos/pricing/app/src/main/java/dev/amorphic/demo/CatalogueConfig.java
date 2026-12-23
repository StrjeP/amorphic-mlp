package dev.amorphic.demo;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.catalogue.Catalogues;
import dev.amorphic.demo.pricing.TableCatalogue;
import dev.amorphic.planner.PlanRecipe;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The catalogue (spec 05). The app keeps one copy, which every reader in the app uses: the bindings, the composer's
 * recipes, the in-process inventory and governor. It starts in-process, over the app's own catalogue.yaml; the
 * address table's {@code catalogue} entry can move it to the catalogue service. Either way the copy is read on start
 * and again only on a change event, or when renewing the lease shows a new change number.
 *
 * <p>Two catalogues (spec 05, sections 28 to 34): the published one, {@code pkg:catalogue/published}, and a private
 * workshop, {@code pkg:catalogue/workshop}, where new versions are tried before they are published. The published
 * catalogue links to the workshop for some callers; the copy follows those referrals and finds the workshop by name
 * here. The workshop always runs in-process for now.
 */
@Configuration
class CatalogueConfig {

    /**
     * The in-process catalogue: the app's own file, checked every second for edits. It takes changes from the governor
     * only, on a human's approval (spec 05, section 42).
     */
    @Bean(destroyMethod = "close")
    FileCatalogue localCatalogue(@Value("${amorphic.catalogue}") String store,
            @Value("${amorphic.catalogue-name}") String name) {
        return new FileCatalogue(Path.of(store), Address.parse(name), Clock.systemUTC(),
                Executors.newVirtualThreadPerTaskExecutor()).writers(Set.of(CatalogueWriter.GOVERNOR))
                .start(Duration.ofSeconds(1));
    }

    /**
     * The workshop: a private catalogue of its own, its own file, checked every second like the other. The planner may
     * add to it (spec 05, section 37), and the governor, on a human's approval (section 42).
     */
    @Bean(destroyMethod = "close")
    FileCatalogue workshopCatalogue(@Value("${amorphic.workshop}") String store,
            @Value("${amorphic.workshop-name}") String name) {
        return new FileCatalogue(Path.of(store), Address.parse(name), Clock.systemUTC(),
                Executors.newVirtualThreadPerTaskExecutor()).writers(Set.of(PlanRecipe.PLANNER, CatalogueWriter.GOVERNOR))
                .start(Duration.ofSeconds(1));
    }

    /**
     * The app's copy. Its subscriber id is where a remote catalogue posts change events: this app's
     * {@code /admin/catalogue-changed}, as the catalogue service reaches it.
     */
    @Bean(destroyMethod = "close")
    CatalogueCache catalogueCache(FileCatalogue localCatalogue, FileCatalogue workshopCatalogue,
            @Value("${amorphic.catalogue-events}") String events) {
        Catalogues known = Catalogues.of(Map.of(workshopCatalogue.address(), workshopCatalogue));
        return new CatalogueCache(events, localCatalogue, known, Clock.systemUTC())
                .startRenewing(CatalogueCache.RENEW_EVERY);
    }

    @Bean
    TableCatalogue tableCatalogue(CatalogueCache catalogueCache, FileCatalogue localCatalogue) {
        return new TableCatalogue(catalogueCache, localCatalogue);
    }
}

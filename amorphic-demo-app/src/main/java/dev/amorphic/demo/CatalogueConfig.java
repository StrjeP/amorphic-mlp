package dev.amorphic.demo;

import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.demo.pricing.TableCatalogue;
import dev.amorphic.inventory.Tooling;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The catalogue (spec 05). The app keeps one copy, which every reader in the app uses: the bindings, the composer's
 * recipes, the in-process inventory and governor. It starts in-process, over the app's own catalogue.yaml; the
 * address table's {@code catalogue} entry can move it to the catalogue service. Either way the copy is read on start
 * and again only on a change event, or when renewing the lease shows a new version.
 */
@Configuration
class CatalogueConfig {

    /** The in-process catalogue: the app's own file, checked every second for edits. */
    @Bean(destroyMethod = "close")
    FileCatalogue localCatalogue(@Value("${amorphic.catalogue}") String store) {
        return new FileCatalogue(Path.of(store), Tooling.CATALOGUE_ADDRESS, Clock.systemUTC(),
                Executors.newVirtualThreadPerTaskExecutor()).start(Duration.ofSeconds(1));
    }

    /**
     * The app's copy. Its subscriber id is where a remote catalogue posts change events: this app's
     * {@code /admin/catalogue-changed}, as the catalogue service reaches it.
     */
    @Bean(destroyMethod = "close")
    CatalogueCache catalogueCache(FileCatalogue localCatalogue, @Value("${amorphic.catalogue-events}") String events) {
        return new CatalogueCache(events, localCatalogue, Clock.systemUTC()).startRenewing(CatalogueCache.RENEW_EVERY);
    }

    @Bean
    TableCatalogue tableCatalogue(CatalogueCache catalogueCache, FileCatalogue localCatalogue) {
        return new TableCatalogue(catalogueCache, localCatalogue);
    }
}

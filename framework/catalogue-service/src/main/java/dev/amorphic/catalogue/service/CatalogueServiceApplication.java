package dev.amorphic.catalogue.service;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FileCatalogue;
import java.nio.file.Path;
import java.security.Security;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * The catalogue as its own service (spec 05), for a {@code remote} binding of the address table's {@code catalogue}
 * entry. It serves its store whole, with its change number, checks the store every second, and posts a change event to
 * every subscriber whose lease is current.
 */
@SpringBootApplication
public class CatalogueServiceApplication {

    public static void main(String[] args) {
        // Short DNS caching, so a restarted app is reached quickly (as in the demo app).
        Security.setProperty("networkaddress.cache.ttl", "5");
        Security.setProperty("networkaddress.cache.negative.ttl", "1");
        SpringApplication.run(CatalogueServiceApplication.class, args);
    }

    @Bean(destroyMethod = "close")
    FileCatalogue catalogue(@Value("${amorphic.catalogue.store}") String store,
            @Value("${amorphic.catalogue.name}") String name,
            @Value("${amorphic.catalogue.writers:}") java.util.List<String> writers) {
        return new FileCatalogue(Path.of(store), Address.parse(name), Clock.systemUTC(),
                Executors.newVirtualThreadPerTaskExecutor())
                .writers(writers.stream().filter(w -> !w.isBlank()).collect(java.util.stream.Collectors.toSet()))
                .start(Duration.ofSeconds(1));
    }
}

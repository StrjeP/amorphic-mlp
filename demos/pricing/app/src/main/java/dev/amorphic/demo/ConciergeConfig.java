package dev.amorphic.demo;

import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.concierge.Concierge;
import dev.amorphic.demo.pricing.AddressTable;
import dev.amorphic.demo.pricing.Asking;
import dev.amorphic.demo.pricing.BindingFactory;
import dev.amorphic.demo.pricing.MetaReader;
import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.demo.pricing.Served;
import dev.amorphic.governor.DecisionLog;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.Inventory;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Concierge (spec 07), and the caller in this app that uses it. It reads the app's copy of the catalogue and the
 * inventory, wherever the address table puts them. The caller reaches what it is sent to with the same bindings and the
 * same handshake as a table does.
 */
@Configuration
class ConciergeConfig {

    @Bean
    Concierge concierge(CatalogueCache catalogue, Inventory inventory, ReloadableRouting routing, DecisionLog decisions,
            @Value("${amorphic.concierge.record}") String record) {
        return new Concierge(() -> CatalogueView.of(catalogue).catalogue(), inventory,
                new Served(() -> routing.current().table(), decisions), Path.of(record), Clock.systemUTC());
    }

    @Bean
    Reaching reaching(CatalogueCache catalogue, Instance self, MetaReader meta,
            @Value("${amorphic.instances}") String instances) {
        ReloadableRouting.Binder binder = BindingFactory.binder(() -> Instances.load(Path.of(instances)), self, meta);
        return (version, where) -> binder.bind(version,
                new AddressTable.Binding(where == null ? "local" : "remote", where), catalogue);
    }

    @Bean
    Asking asking(Concierge concierge, Reaching reaching) {
        return new Asking(request -> concierge.ask(request, InventoryController.TIMEOUT),
                d -> reaching.reach(d.version(), d.where()));
    }
}

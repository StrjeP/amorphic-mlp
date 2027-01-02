package dev.amorphic.demo;

import dev.amorphic.demo.evidence.EvidenceRecorder;
import dev.amorphic.demo.pricing.AddressTable;
import dev.amorphic.demo.compose.LocalCapabilities;
import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.EvidenceView;
import dev.amorphic.inventory.HttpHealthProbe;
import dev.amorphic.inventory.HttpMetaProbe;
import dev.amorphic.inventory.Instances;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.Json;
import dev.amorphic.inventory.ObservedInventory;
import dev.amorphic.inventory.RoutingView;
import dev.amorphic.inventory.Tooling;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The inventory, routed by the address table's {@code inventory} entry ({@link RoutedInventory}).
 * In-process, its sources read the app's live table and evidence directly; health and who answers
 * ({@code /meta}) are asked over HTTP because the addresses it checks are remote. As its own service it reads the same things
 * over HTTP (inventory-service).
 */
@Configuration
class InventoryConfig {

    @Bean
    CaseRuns caseRuns(@Value("${amorphic.cases.record}") String record) {
        return new CaseRuns(Path.of(record), Clock.systemUTC().instant());
    }

    @Bean
    Inventory inventory(ReloadableRouting routing, EvidenceRecorder evidence, CatalogueCache catalogue, CaseRuns runs,
            @Value("${amorphic.inventory.min-evidence}") int minEvidence,
            @Value("${amorphic.inventory.record}") String record) {
        ObservedInventory local = new ObservedInventory(
                () -> routingView(routing.current()),
                () -> evidenceView(evidence.summary()),
                new HttpHealthProbe(),
                // Which version answers at each place (spec 03): only that one counts as there.
                new HttpMetaProbe(),
                // The app's copy of the catalogue, with its state: stale or a refused edit shows up here.
                () -> CatalogueView.of(catalogue),
                () -> Instances.NONE,
                minEvidence,
                Clock.systemUTC(),
                // Where the tooling runs when the address table doesn't route it, and the capabilities that
                // always run in the app.
                placements(),
                // What it saw, one line each time that changed (spec 07, section 5).
                Path.of(record),
                null,
                // How each running version did on the test cases it was sent (SendingCases).
                runs::current);
        RoutedInventory routed = new RoutedInventory(() -> routing.current().table(), local);
        // Only while this is the inventory in use: as a service, that one looks for itself.
        local.watch(ObservedInventory.EVERY, routed::here);
        return routed;
    }

    static Map<dev.amorphic.addressing.Address, String> placements() {
        Map<dev.amorphic.addressing.Address, String> m = new java.util.LinkedHashMap<>(Tooling.defaultPlacements());
        m.put(LocalCapabilities.POSITIONS, "inside the app (always)");
        m.put(LocalCapabilities.SUM, "inside the app (always)");
        if (dev.amorphic.demo.pricing.BatchConvert.ifCoreInside().isPresent()) {
            m.put(LocalCapabilities.BATCH_CONVERT, "inside the app (it came with the pricing module)");
        }
        return m;
    }

    static RoutingView routingView(ReloadableRouting.Applied applied) {
        List<RoutingView.Role> roles = new ArrayList<>();
        applied.table().capabilities().forEach((capability, c) -> {
            add(roles, capability, "serve", c.serve());
            add(roles, capability, "shadow", c.shadow());
            add(roles, capability, "canary", c.canary());
        });
        return new RoutingView(applied.generation(), applied.source(), roles);
    }

    private static void add(List<RoutingView.Role> roles, String capability, String role, AddressTable.Role r) {
        if (r == null) {
            return;
        }
        String type = r.binding() == null ? null : r.binding().type();
        String url = r.binding() == null ? null : r.binding().url();
        roles.add(new RoutingView.Role(capability, role, r.address(), type, url, r.weight()));
    }

    /** The app's evidence summary read exactly as the inventory service reads {@code /evidence} over HTTP. */
    static EvidenceView evidenceView(Map<String, Object> summary) {
        return Json.MAPPER.convertValue(summary, EvidenceView.class);
    }
}

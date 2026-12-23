package dev.amorphic.demo;

import dev.amorphic.demo.pricing.AddressTable;
import dev.amorphic.demo.pricing.AddressTableException;
import dev.amorphic.demo.pricing.ReloadableRouting;
import dev.amorphic.governor.DecisionLog;
import dev.amorphic.governor.Governor;
import dev.amorphic.governor.RuleGovernor;
import dev.amorphic.governor.RuleTable;
import dev.amorphic.governor.TableSink;
import dev.amorphic.catalogue.CatalogueCache;
import dev.amorphic.inventory.CatalogueView;
import dev.amorphic.inventory.Inventory;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The governor, routed by the address table's {@code governor} entry ({@link RoutedGovernor}).
 * In-process it reads the inventory (itself routed), the app's copy of the catalogue, and the rule
 * table (read on every proposal, so hand edits apply straight away), and an approved table goes to the app's
 * live routing; an approved catalogue change (widening or publishing a recipe the planner made) is appended as the
 * governor ({@link CatalogueWriter}). As its own service it does the same over HTTP (governor-service).
 */
@Configuration
class GovernorConfig {

    /** The record of decisions: approvals here or in the governor service, and tables applied by hand. */
    @Bean
    DecisionLog decisionLog(@Value("${amorphic.decisions}") String file) {
        return new DecisionLog(Path.of(file));
    }

    @Bean
    Governor governor(DecisionLog decisions, Inventory inventory, ReloadableRouting routing,
            CatalogueCache catalogue, CatalogueWriter writer, @Value("${amorphic.governor.rules}") String rules) {
        Path rulesPath = Path.of(rules);
        TableSink sink = (table, source) -> {
            try {
                return new TableSink.Accepted(routing.apply(AddressTable.parse(table, source), source).generation());
            } catch (AddressTableException e) {
                return new TableSink.Refused(e.getMessage());
            }
        };
        Governor local = new RuleGovernor(inventory, () -> CatalogueView.of(catalogue),
                () -> RuleTable.load(rulesPath), sink, writer, Clock.systemUTC()).recording(decisions);
        return new RoutedGovernor(() -> routing.current().table(), local);
    }
}

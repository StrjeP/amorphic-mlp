package dev.amorphic.governor;

import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.expectation.EvalRun;
import dev.amorphic.addressing.Address;
import dev.amorphic.inventory.Inventory;
import dev.amorphic.inventory.InventorySnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Puts how each running version did on every specification's test cases into what an inventory says. */
final class Answers {

    private Answers() {}

    /**
     * @param wrong the cases that a version gets wrong: {@code "<version> <spec>"} to their ids. Any other is right. One whose
     *              ids are null hasn't been sent them yet
     */
    static Inventory shown(Inventory inventory, Supplier<Catalogue> catalogue, Map<String, List<String>> wrong) {
        return timeout -> inventory.observe(timeout) instanceof Inventory.Observed o
                ? new Inventory.Observed(with(o.snapshot(), catalogue.get(), wrong)) : inventory.observe(timeout);
    }

    private static InventorySnapshot with(InventorySnapshot s, Catalogue catalogue, Map<String, List<String>> wrong) {
        List<InventorySnapshot.Shown> shown = new ArrayList<>(s.shown());
        for (Address version : s.available()) {
            List<String> instances = new ArrayList<>(s.standings().stream()
                    .filter(st -> st.usable() && st.version().equals(version.toString())).map(st -> EvalRun.who(st.instance())).toList());
            if (s.placements().stream().anyMatch(p -> "local".equals(p.bindingType()) && p.address().equals(version.toString()))) {
                instances.add("pkg:instance/" + version.name() + "?host=app");
            }
            Catalogue.Capability capability = catalogue.capabilities().get(version.name());
            for (Catalogue.Spec spec : capability == null ? List.<Catalogue.Spec>of() : capability.specs()) {
                String key = version + " " + spec.address();
                if (spec.cases() == null || wrong.containsKey(key) && wrong.get(key) == null) {
                    continue;
                }
                for (String instance : instances) {
                    shown.add(new InventorySnapshot.Shown(instance, version.toString(), spec.address().toString(),
                            spec.cases().path("address").asText(), s.observedAt(), spec.cases().path("cases").size(),
                            wrong.getOrDefault(key, List.of())));
                }
            }
        }
        return new InventorySnapshot(s.observedAt(), s.generation(), s.tableSource(), s.ready(), s.notReadyBecause(),
                s.minEvidence(), s.placements(), s.evidence(), s.catalogue(), s.problems(), s.catalogueCache(), s.standings(),
                s.declared(), s.whereabouts(), shown);
    }
}

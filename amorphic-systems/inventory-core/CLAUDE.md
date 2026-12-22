# inventory-core: what is actually available

`../inventory-service` serves it on its own.

- `:inventory-core` (`amorphic-systems/inventory-core`), plain Java.
- `Inventory.observe(timeout)` returns `Observed`/`Unavailable`; `ObservedInventory` reads table, `/health` (`HttpHealthProbe`), evidence and the catalogue as the app has it (`CatalogueView`) on every call, storing nothing.
- The catalogue lists capabilities and tooling (catalogue, inventory, governor); `Tooling` holds the tooling addresses and default placements.
- Observation is by `/health` and `/meta`, never the Docker socket (agreed design): each placement carries who answered (`MetaCheck`, `HttpMetaProbe`), and an instance realising something other than the routed address is a problem.
- `EvidenceView` keeps the app's instances, topology per comparison, outcomes and departures from plans.
- The inventory's `CatalogueView.from` and each catalogue entry's `from` name the catalogue a version came from when it isn't the published one.

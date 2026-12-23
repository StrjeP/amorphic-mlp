# inventory-core: what is actually available

`../inventory-service` serves it on its own.

- `:inventory-core` (`amorphic-systems/inventory-core`), plain Java.
- `Inventory.observe(timeout)` returns `Observed`/`Unavailable`; `ObservedInventory` reads table, `/health` (`HttpHealthProbe`), evidence and the catalogue as the app has it (`CatalogueView`) on every call, storing nothing.
- The catalogue lists capabilities and tooling (catalogue, inventory, governor); `Tooling` holds the tooling addresses and default placements.
- Observation is by `/health` and `/meta`, never the Docker socket (agreed design): each placement carries who answered (`MetaCheck`, `HttpMetaProbe`), and an instance realising something other than the routed address is a problem.
- `EvidenceView` keeps the app's instances, topology per comparison, outcomes and departures from plans.
- `Bindings` (spec 07, section 5; `docs/inventory-bindings-plan.md`, steps 1 and 2) follows each version at each place through deployments and losses. **Nothing uses it yet:** `ObservedInventory` still stores nothing.
  - One JSON-lines record of what happened (`started`, `answered`, `silent`, `stopping`), where each `Binding` stands (expected, confirmed, lost, failed, ended) read from it at any moment. Failed is time running out, so it has no line of its own.
  - Seeing the same again, or something older than the last line at that place, adds no line. How it was seen (`how`) changes nothing, so events can replace looking later.
  - `Terms` (starting, coming back) are `Expectation`s with lengths of time, written on the line that opens them. They aren't kept in `OpenExpectations`: one record can't disagree with itself.
  - `Templates` gives the terms from the catalogue: a place with a URL runs remote, and any other local. It asks for the catalogue each time.
  - The same version started again where it was expected or lost, with nothing else expected there, is a try. Answering as itself resets the count.
  - A redeployed version that never goes silent is confirmed by its next answer, since nothing tells the old process from the new.
- The inventory's `CatalogueView.from` and each catalogue entry's `from` name the catalogue a version came from when it isn't the published one.

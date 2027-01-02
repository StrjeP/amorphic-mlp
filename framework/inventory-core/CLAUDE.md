# inventory-core: what is actually available

`../inventory-service` serves it on its own.

- `:inventory-core` (`framework/inventory-core`), plain Java.
- `Inventory.observe(timeout)` returns `Observed`/`Unavailable`; `ObservedInventory` reads table, `/health` (`HttpHealthProbe`), evidence and the catalogue as the app has it (`CatalogueView`) on every call. Its answer is always from a fresh look.
- The catalogue lists capabilities and tooling (catalogue, inventory, governor); `Tooling` holds the tooling addresses and default placements.
- Observation is by `/health` and `/meta`, never the Docker socket (agreed design): each placement carries who answered (`MetaCheck`, `HttpMetaProbe`), and an instance realising something other than the routed address is a problem.
- `EvidenceView` keeps the app's instances, topology per comparison, outcomes and departures from plans.
- `Bindings` (spec 07, section 5; `docs/history/inventory-bindings-plan.md`, all five steps) follows each version everywhere it is reached (`where`: a web address, or the host a part runs inside) through deployments and losses. `ObservedInventory` keeps one, and only the inventory in use may write to its file. It reads the file again whenever its length has changed, so the app's and the service's can take over from each other.
  - It looks wherever the table points, wherever a version can be reached (not a planned one), and wherever one was still being followed. `watch(every, when)` also looks by itself, only while `when` says it is the inventory in use.
  - Where a version can be reached is one rule, `Instances.addresses(version)` (spec 10, section 3): the handles of its declared instances, or, if none has one, the `service` url in its catalogue entry. `ObservedInventory` takes the instances as a `Supplier`, read at each look; the older constructor has none. The snapshot carries them (`declared`), and `InventorySnapshot.addresses` puts those answering now first, which is what the governor uses. The pricing demo doesn't pass its instances in yet; the service would read them from `amorphic.inventory.instances`.
  - `available()` is what the table routes inside the app, what is confirmed and answered in this very look (`Standing.usable`), and tooling known to run in the app. A wrong version, or one that can't say what it is, makes it not ready.
  - An answer is recorded as of when it was asked for, so a slow look can't overrule a later one. A caller who gives less than the two seconds of a probe records no loss.
  - What runs inside the app isn't recorded: there is nobody separate to ask.
  - `Inventory.tell(Notice)` says what is about to start or be stopped on purpose; over HTTP it is `POST /inventory/notices` (`InventoryHttp`). A notice is no evidence: only an answer confirms.
  - One JSON-lines record of what happened (`started`, `answered`, `silent`, `stopping`), where each `Binding` stands (expected, confirmed, lost, failed, ended) read from it at any moment. Failed is time running out, so it has no line of its own.
  - Seeing the same again, or something older than the last line there, adds no line. How it was seen (`how`) changes nothing, so events can replace looking later.
  - `Terms` (starting, coming back) are `Expectation`s with lengths of time, written on the line that opens them. They aren't kept in `OpenExpectations`: one record can't disagree with itself.
  - `Templates` gives the terms from the catalogue: one reached at a URL runs remote, and any other local. What is made from a recipe of parts has the template that its recipe names, which is why `CatalogueView` carries `recipes`. It asks for the catalogue each time.
  - The same version started again where it was expected or lost, with nothing else expected there, is a try. Answering as itself resets the count.
  - A redeployed version that never goes silent is confirmed by its next answer, since nothing tells the old process from the new.
- **Where things run** (spec 10, section 8; `docs/history/places-plan.md`, step 2). The inventory still never asks a platform. A reader of its own writes a `PlatformReport` for one place, and `Sources.reportsIn(folder)` reads the latest of each. `docker-reader` is the only one so far.
  - The form is strict: an unknown part refuses the report, naming the part and never its value, since a platform also knows passwords. `sees` lists the kinds of place the reader would have found, which is what lets a missing one be called missing. 0 held means nothing is; null means it can't be told.
  - `Platforms` keeps the reports in a record of its own, by platform, place and the platform's identity for that place. A line is written only when something other than `used` changed. A report from the future is refused, or every later one would look older than it.
  - `Whereabouts.join` works out everything from those lines and the latest report, each time. Nothing derived is stored. `State` is `THERE`, `NOT_THERE` or `NOT_KNOWN`; an old report gives `NOT_KNOWN`.
  - The service counts: `Thing.answersAs` is set when another instance, not known to run elsewhere, answers at the labelled one's web address. Use `Thing.who()`, not `instance()`.
  - `InventorySnapshot.whereabouts` is null, and left out of the JSON, where no platforms were given (every demo today). Its problems are its own: they aren't among the snapshot's, and don't affect `ready`.
  - The service's settings are `amorphic.inventory.platforms` (the folder), `platforms-record` and `platforms-fresh`.
  - `SharedLines` is the record that another inventory may take over, used by this and by `Bindings`.
- The inventory's `CatalogueView.from` and each catalogue entry's `from` name the catalogue a version came from when it isn't the published one.
- A catalogue entry's `deprecated` (`why`, `use`) comes from its spec. It is never a problem: what runs carries on.
- **What each running version meets** (spec 05, section 54). `TestCases.due` says which spec's cases still have to be sent to what is running, and whoever can call the versions sends them (`SendingCases` in the pricing app). The same version inside the app and as a service is two instances, and each has to be sent them. The runs come back through `Sources.Runs`, and the snapshot has them as `shown`.
  - A run counts only if that instance made it since it was last confirmed (`Standing.since`). What runs inside the app has no standing, so the app itself leaves out runs from before it started.
  - `InventorySnapshot.met()`: a version meets a spec only if every running instance of it does. The planner, the governor and the Concierge all ask this.
  - Failing the spec it was built for is a problem. Failing any other isn't, since it never said that it met it.

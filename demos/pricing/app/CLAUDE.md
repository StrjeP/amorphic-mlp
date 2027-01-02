# The pricing demo's app

"Moving the work". The story, the `./demo` command and its files are in `demos/pricing/CLAUDE.md`; the framework it uses is in `framework/`. Paths are from the top of the repository unless they plainly are not.

## Code map

- App code map (`demos/pricing/app/src/main/java/dev/amorphic/demo`): `QuoteController` (`/quote`, `/evidence`) and `AccountController` (`/accounts/{account}/value`) ask `compose/Outcomes`; `pricing/ReloadableRouting` (the composer's router, live table swaps), `pricing/PricingRoutes` (serve/shadow/canary), `pricing/Bindings` (remote/local), `compose/LocalCapabilities` (positions, sum), `evidence/EvidenceRecorder` (JSON log lines on the `evidence` logger plus counters).

## Routing and folding in

- The app pulls in core (`:pricing-calc-core`) as a project dependency, not via mavenLocal.
- Hot reload: `ReloadableRouting` swaps routing when `POST /admin/address-table` applies a table.
- Each table is an evidence generation; late records from an older generation are dropped.
- Step changes are live except folding core in or out, which rebuilds the app (agreed design).
- `./demo apply <file>` pushes a table by hand.
- Fold-in: `-PfoldIn=true` puts core in the app's runtime classpath.
- Without it, core is `compileOnly`, and a `local` binding fails at startup (`Bindings`, `AddressTableFailureAnalyzer`).
- In the app, `Bindings` builds an `Invoker` from the table binding plus the catalogue; each pricing step is one envelope (`PricingEnvelopes`), which the composer sends along its route to the served leg and the compared one; evidence lines carry `served_ms`/`served_service_ms` (and shadow).
- The app sets JVM DNS caching to 5s/1s so restarted containers are seen quickly.

- `CarryingOn` asks the governor every second to make the next step of a whole move that was approved (`amorphic.governor.carry-on-every`).

## Instances, the handshake and evidence

- Instances are declared ahead in `demos/pricing/run/instances.yaml` (`Instances`); the catalogue's `accept-undeclared` is false.
- Each pricing service answers `GET /meta` (identity from `AMORPHIC_INSTANCE`, realises from its own code) and Java replies carry an `instance` aspect (`InstanceRef`, `pkg:schema/instance@1.0`).
- `Bindings.bind` shakes hands with every remote role when a table is applied (`Handshake`; a mismatch is an `AddressTableException`); `./demo` waits on `/meta` before applying.
- Evidence comparisons are keyed by the pair of instances compared (each names its latest topology), so a quote and a report on the same instances count together; `/topology?address=` and `/topology/calls?address=`.
- Records go to `.run/records/topology.jsonl`.
- What the inventory saw goes to `.run/records/bindings.jsonl` (`amorphic.inventory.record`). The app looks every five seconds while the inventory is routed to itself (`RoutedInventory.here`). As a service, it uses the same file, and looks only while the table routes it there. `POST /inventory/notices` goes to whichever is in use.
- App tests answer `/meta` from the declarations (`TestServices`).

## Asking for a version

- `AskController` (`GET /ask`) lets the app play a caller that says what it needs (spec 07). `pricing/Asking` asks the Concierge, connects through the same `Bindings.bind` and handshake as a table does, and calls. If the version has gone it asks once more. It never touches the router or the evidence.
- `pricing/Served` is the Concierge's `History`: the live table, and each table in the record of decisions that was put into use (one with a `generation`).
- Wired in `ConciergeConfig`; answers go to `.run/records/concierge.jsonl` (`amorphic.concierge.record`).

## Outcomes

- In the app, `Outcomes` asks for `pkg:outcome/quote` (`/quote`) and `pkg:outcome/account-value` (`/accounts/{account}/value`, `./demo report`); `ReloadableRouting` is the router (pricing-calc from the table via `PricingRoutes`, the canary chosen once per run; positions and sum always local, and `batch-convert` once pricing-calc-core is inside (`BatchConvert.ifCoreInside`), all in `LocalCapabilities`; positions read `demos/pricing/run/accounts.yaml`, which has `A-1001` and the 20-position `A-2002`).
- `AccountController` names no step: it finds positions and values in whichever steps' outputs hold them.
- Evidence gains `outcomes` (served result against shadow result).
- No controller names pricing.
- Evidence counts the outcome's result against it (`OutcomeCall.against`, `/evidence` `outcomes[].against`, `EvidenceView.Outcome.against`); the governor's details name it.
- `Outcomes.QUOTE`/`ACCOUNT_VALUE` ask for the major (`@1.*`).

## The catalogue, as the app has it

- In the app, `CatalogueConfig` keeps one `CatalogueCache` that every reader uses: bindings ask `entry(address, access)` (tooling) and `schema`, the handshake the policy, the composer a `Recipes` lookup per run (`recipe(outcome, caller)`), the inventory and governor the listing.
- The table's `catalogue` entry (`TableCatalogue`) moves it, asked first so a catalogue that doesn't answer refuses the table; `GET /catalogue` (the listing plus `status`, including `answers`) and `POST /admin/catalogue-changed` (events, with `changed`).
- The inventory and governor services read the listing from the app's `/catalogue`.
- A stale cache makes the inventory not ready (`catalogueCache` in the snapshot); a refused edit is a problem.
- In the demo, `catalogue.yaml` is `pkg:catalogue/published` and links (change 29) to the workshop, `demos/pricing/run/workshop.yaml` (`pkg:catalogue/workshop`, in-process in the app, `pricing-calc@1.2` planned), for the caller `planner` only; `/catalogue` status has `others`, the inventory's `catalogueCache` has `also`.
- In the app, `POST /planner/plans/{problem}` (`PlannerController`, `./demo plan <problem>`) plans a problem from `demos/pricing/run/problems.yaml` (`Problems`) and adds the recipe.
- What `pricing-calc` 1.0 and 1.1 have to do is in two specs, `pkg:amorphic/pricing-calc@1.0` and `@1.1` (spec 05, section 52). Python 1.0 and both Java versions give no contract of their own, so each has its spec's. Spec 1.0 is change 31.
- **1.0 doesn't say how half a penny is rounded, and 1.1 does** (the condition `rounded-half-even`, also on `batch-convert`, and required by `sum` and by both problems in `problems.yaml`; `RoundingContractTest`). Python was built for 1.0 and is shown to meet 1.1, so `./demo plan quote` finds a plan while only Python runs.
- **Each running version is sent the test cases of both** (spec 05, section 54): `demos/pricing/run/cases/`, 11 for 1.0 and 12 for 1.1.
  - `SendingCases` looks every two seconds (`amorphic.cases.every`) for whatever hasn't had them, reaches it with `Reaching` (the same bindings and handshake as a table, past the table, as `Asking` does) and records the run through `CaseRuns` in `.run/records/eval-runs.jsonl` (`amorphic.cases.record`). Nothing of it is evidence.
  - The app always does the sending, wherever the inventory is. The inventory service reads the results from `GET /eval-runs`.
- **The story changes the catalogue as it goes** (spec 05, section 55). `run/catalogue.yaml` has 35 changes and knows nothing of 1.1. `run/changes/spec-1.1.yaml` (1.1, and 1.0 deprecated: 36, 37) is added by `./demo answer`, and `java-1.1.yaml` (Java 1.1, and Java 1.0 withdrawn: 38, 39) by `./demo release`. `./demo step 1b` and later add what is missing and say so. Withdrawing 1.0 is the next one after that.
  - Tests that need the later catalogue use `LaterCatalogue` (a copy, or an initializer for a Spring test).
  - `RecordController`: `POST /admin/instructions` and `POST /admin/catalogue/added` put what a person asked for or added in the record of decisions.
  - `EvidenceRecorder` keeps the requests that differed (`comparisons[].differed`: three, those asked most often first), which the governor offers as test cases.
- The first contract was put into change 31 itself on 2 January 2027, and not added as a later one, because a contract is fixed once given; every run starts from the file.
- The demo runs both stores from copies, `.run/records/workshop.yaml` and `.run/records/catalogue.yaml` plus `schemas/` and `cases/` (`./demo step` makes them, `./demo down` removes them; the app and the catalogue service both read `/records`; tests use temp copies).
- `./demo widen <outcome@version> <stage>` appends a visibility change to the app's workshop by hand.

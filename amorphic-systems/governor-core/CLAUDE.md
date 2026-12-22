# governor-core: the pricing demo's governor

`../governor-service` serves it on its own. The other demos have governors of their own, recorded through `../approval`.

## Moving a capability

- `:governor-core` (`amorphic-systems/governor-core`), plain Java.
- `RuleGovernor` applies `amorphic-demo-env/governor-rules.yaml` (first match wins) to the inventory, only when it is ready, and proposes a table rendered in the exact stage-file layout (`Tables.render`; tests assert each proposal equals the next step file).
- Holds and proposals (`Proposal.seen`) name the mismatching instances, the topology and any outcome whose shadow result differed.
- A human approves (`/governor/proposals/{id}/approve`, `./demo approve`); approval is refused if the table generation changed, and bringing the module in-process returns `NeedsRebuild`.
- `Tables.guardHumanOnly` stops it changing the governor/inventory entries.
- Step 1 stays manual (Java 1.0 withdrawn).
- Folding in takes four moves: `shadow-in-process` (situation `serving-alone-remote`; redeploys the app with the module as a local shadow, step 4a; `RuleTable.NEEDS_REBUILD`), `in-process-to-canary` (situation `in-process-shadow`, 4b), `raise-canary` and `promote` (4c), `retire-service` (situation `service-shadow`, step 4).
- `GovernorHttp` defines the HTTP shapes the app, the service and `RemoteGovernor` share.

## Recording decisions

- Every decision is recorded: `RuleGovernor.recording(DecisionLog)` appends each approval (`Decision`: who from `?by=`, rule, why, evidence, result) the app's `AdminController` each table applied by hand (who from `X-Decided-By`), and the app's `DeployRecorder` the table it was deployed with (`AMORPHIC_DEPLOY_ID`/`_BY`/`_SOURCE`/`_PROPOSAL`, set by `./demo` when it creates the app; once per deploy id: by hand, or redeployed for an approval) to `.run/records/decisions.jsonl` (`amorphic.decisions`)
  - `GET /decisions`, `./demo decisions`.
- The pricing governor's `DecisionLog` writes through it, its own record whole in `details`, and `picture.py` reads either shape.

## Publishing a cheaper recipe

- Pass 7 (sections 41 to 44): the listing carries outcomes; once no capability needs moving, the governor looks at workshop recipes newer than the one serving their outcome (`recipe-private` -> `widen-to-shadow`, `recipe-shadow` with a gate of matching results -> `publish`, `recipe-mismatch` -> hold).
- Such a `Proposal` carries a `CatalogueChange` (catalogue, entry, aspects, note, the stage it expects) and leaves the table as it is; approval re-checks the step and appends through a `CatalogueSink` (`Governor.Changed`): in the app `CatalogueWriter` (the workshop, or `TableCatalogue.published()`), from the governor service `HttpCatalogueSink` to the app's `POST /admin/catalogue/changes`.
- `RuleGovernor` takes a `Supplier<CatalogueView>` (it needs `from`).
- Story 2: a run knows its `calls()` and `took`; evidence `outcomes[].cost` averages each recipe's calls and ms when one ran beside another (`EvidenceView.Cost`); `recipe-costlier` (more calls on average) holds, and the publishing proposal names the calls.
- `./demo propose`/`approve` print catalogue changes.

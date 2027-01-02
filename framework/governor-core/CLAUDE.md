# governor-core: the pricing demo's governor

`../governor-service` serves it on its own. The other demos have governors of their own, recorded through `../approval`.

## Moving a capability

- `:governor-core` (`framework/governor-core`), plain Java.
- `RuleGovernor` applies `demos/pricing/run/governor-rules.yaml` (first match wins) to the inventory, only when it is ready, and proposes a table rendered in the exact stage-file layout (`Tables.render`; tests assert each proposal equals the next step file).
- Holds and proposals (`Proposal.seen`) name the mismatching instances, the topology and any outcome whose shadow result differed.
- A version built for a deprecated spec isn't brought in (spec 05, section 53): `toBringIn()` leaves it out, and the situation `coming-in-deprecated` holds one on its way in (`State.coming()`: the canary, or a shadow that is to take over), which also ends a whole move. One that serves, or an older shadow, carries on. One shown to meet a spec that isn't deprecated doesn't count (section 54): `State.cat` is the catalogue `knowing` what was shown.
- **What a person asked for** (section 55) is a `Decision` of its own (`instruction`, with `wanted`), read from the record at each proposal (`DecisionLog.askedFor`, the last one for the capability). If just one of two versions fits it, that one is coming in, whatever the numbers (`comingIn`, `goingOut`). Otherwise the newer one is, and only if it is newer than what the serving version meets (`servingMeets`). `Proposal.asked` quotes it until everything routed fits.
- **The newest spec first** (section 55): `coming-in-misses-newest` comes before the other holds. Its proposal is `hold`, but until the version has been sent the cases `propose` answers `Waiting`, so that a whole move isn't ended by it. It covers a module coming in as the same version too. No spec with cases, no such rule to meet.
- **A request that differed is offered as a case** (`State.notCovered`), from the evidence's `Comparison.differed`, in the details of a hold for a mismatch.
- **`withdraw-spec`** (`specs()`) is looked at last, after the recipes, and needs the catalogue's state, since its `CatalogueChange` names the catalogue. `approveChange` tells it from a recipe by `from`, which is `deprecated`.
- Tests: `AskedForTest` (a kitchen) has all of that. `Answers` gives the inventories of the others their test results.
- The rule that stops comparing with the old version is `retire-shadow` (`deprecate` until 2 January 2027; older records keep that name).
- A human approves (`/governor/proposals/{id}/approve`, `./demo approve`), one proposal or a whole move (below); approval is refused if the table generation changed, and bringing the module in-process returns `NeedsRebuild`.
- `Tables.guardHumanOnly` stops it changing the governor/inventory entries.
- Step 1 stays manual (Java 1.0 withdrawn).
- Folding in takes four moves: `shadow-in-process` (situation `serving-alone-remote`; redeploys the app with the module as a local shadow, step 4a; `RuleTable.NEEDS_REBUILD`), `in-process-to-canary` (situation `in-process-shadow`, 4b), `raise-canary` and `promote` (4c), `retire-service` (situation `service-shadow`, step 4).
- `GovernorHttp` defines the HTTP shapes the app, the service and `RemoteGovernor` share.

## Approving a whole move

- `Proposal.wholeMove` says in words what is left of the move (canary, then promote; `RuleTable.sharesFrom`), or null: the last step, a withdrawn version, or a change on its own. `approveWholeMove` applies the first step and records the approval through `InAdvance` (kind `take-over`, subject the version).
- `carryOn` makes the next step, or ends the approval. Nothing here calls it: the pricing app does, every second (`CarryingOn`), through whichever governor the table routes to. So there is one caller, and the governor service has no timer of its own.
- What it rests on (`needs`): where the version runs, and the rules for taking over and for holding, as they were when it was *proposed*. The last step's table and generation have to be the live ones, which is how a table applied by hand, a restart or a step approved on its own ends it.
- One mismatch ends it even if no rule holds on a mismatch. It never moves customers back: a canary that disagrees keeps its share until a person acts.
- In the record: `approved in advance` (change `move`), `as approved in advance` for each step (`by` is who approved the move), `ended` (`by` the governor or a person). `DecisionLog.lastStep` reads the last one.
- The word is *step*, and not *stage* (`docs/terminology.md`, section 2).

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

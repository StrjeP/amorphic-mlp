# Walking Skeleton — Plan

**Status: finished, and kept as history.** Every slice, 0 to 6, is built. Started 16 November 2026, closed 22 December 2026. The framework in `amorphic-systems/` grew from it, and five demos now run on that framework. What is still open is in [what is left](../whats-left.md), and "What became of the open items" below says where each one went. The rule that the framework never depends on a demo still holds, and the build checks it.

**Where its governor lives (22 December 2026).** The pricing governor (`:governor-core`) writes its decisions through the framework's shared governor, `:approval` ([the shared governor plan](shared-governor-plan.md), slice 1). Its proposals keep their own shape for now.

*A note on words, 11 December 2026:* this plan is a dated record and keeps the words of its time. The pricing story's **stages** are now **steps** (`./demo step <id>`), and the **champion** is now the **serving** version (`serve` in address tables); stage now means only visibility. See `docs/terminology.md`.

## Intention

The MLP proved the story. A call site keeps working while what runs behind it changes shape, and it changes only on evidence. To get there quickly, the code was shaped around one capability, pricing-calc.

The next step is the framework itself. Every concept from the Amorphic Systems articles becomes a real, general component, in its thinnest form, wired end to end. The MLP stays as the demo: the first worked example that runs on the framework.

The framework is built **in this repo, beside the demo**, while its boundaries are still moving. Once they settle, the general parts move out into their own repository and the demo stays here, using them.

## What "walking skeleton" means here

- **Every part exists and is connected.** Each concept is as thin as it can be while still being real. Breadth comes before depth.
- **The skeleton knows nothing about pricing-calc.** Pricing-calc is a capability that runs on it.
- **The demo keeps working at every step.** `./demo tour` passing (stages 0 to 4, the same story) is the acceptance test for every slice.
- **Behaviour stays the same; the structure underneath changes.** If a slice changes what the tour shows, that change is deliberate and agreed beforehand.

## Layout and rules

- A new top-level directory, `amorphic-systems/`, named after the repository it will move to, so the move needs no renames. One Gradle project per concept, in packages `dev.amorphic.<concept>`.
- **Dependencies go one way.** The demo depends on the skeleton, never the reverse. A build check enforces this.
- **Where things belong:** if a file under `amorphic-systems/` mentions pricing, currency, a stage or the tour, it is in the wrong place.
- **Spec first, then build.** Each slice starts with a short pass-1 spec, now in `docs/specs/` (kept in the author's private notes, The Knowledge, `realising/specs/`, until 11 December 2026; the briefs below name them there). That keeps the two-pass approach (general spec, then JVM build) without holding up the build.

## Where we start from

Some of the framework already exists in the MLP.

| Part | Today | In the skeleton |
|---|---|---|
| `inventory-core` | Plain Java, remote-shaped (`observe(timeout)`), nothing about pricing in its design | Moves in largely as it is |
| `governor-core` | Plain Java, remote-shaped (`propose`, `approve`) | The core moves in. The rule table stays in the demo |
| Resolver and `Bindings` (in the app) | The idea is general, but the code is tied to pricing-calc | Generalised in slice 2 |
| `catalogue.yaml` | The format is general, the entries are demo | The format and loader move in. The entries stay |
| `pricing-calc-*`, stage files, `governor-rules.yaml`, golden vectors, `./demo`, the tour | Demo | Stay in the demo |

## Concepts in the skeleton

| Concept (article) | MLP today | Skeleton: thinnest real form |
|---|---|---|
| Addressing (Consistent Addressing, spec 01) | PURL-style strings with `lang=`, compared as text | An `Address` type built to spec 01: kind, name, version or range, qualifiers; narrowing and broadening; best match by a stated strategy |
| Catalogue and inventory (Catalogue) | A hand-edited file, plus an inventory that probes `/health` | Two aspects of one addressed asset, with a resolver for each kind. The catalogue gets its own address and binding, as the inventory and governor already have |
| Envelope (Envelope) | None: plain `/convert?amount=` JSON | Primary purpose, a primary aspect and the required causation-links aspect. Nothing more |
| Uniform access (Uniform Access) | `local` and `remote` bindings, for pricing-calc only | One `invoke(address, envelope) → envelope` for every binding. An adapter binding wraps a plain REST service, so the Python incumbent is unchanged |
| Composition (Directory / Composer / Concierge) | `QuoteController` calls `PricingCalc` directly | `/quote` and a new account report each state an outcome, and a composer resolves its plan: one step for a quote; load positions, convert each, sum for the report |
| Topology (Topologies) | Evidence lines record what served and what shadowed | A fixed record for each call: addresses, versions, bindings and table generation. The envelope's causation aspect links to it |
| Evidence (The Governor) | Strong already: shadow, canary, the gate | Keyed by topology id instead of address pair. Otherwise unchanged |
| Governor (The Governor) | Rule table; a human approves every move | Reads the new shapes. Behaviour unchanged |

## Out of scope for the skeleton

- Composition beyond a fixed recipe of a few steps with one fan-out, and attaching new demands to running work (DAG Amortisation).
- Planning by cost and value (MRP II).
- Expectations (Outcome to Expectation).
- Writes and state.
- Qualities as qualifiers (level 201 onward).
- Security, auth and service discovery, as in the MLP.

Two items from the MLP's "Later, not now" list come forward: the catalogue as a service with its own address, and evidence recorded as topology records.

## Slices

Each slice ends with the tour passing and the progress table below updated.

| # | Slice | Done when |
|---|---|---|
| 0 | **Groundwork.** Tag `mlp/102`, add a README line pointing Governor readers to that tag, create `amorphic-systems/`, move the inventory and governor (core and service) into it unchanged, and add the dependency check | The tag exists; the tour passes after the move; the build fails if a framework project depends on a demo project |
| 1 | **Addressing.** An `Address` type to spec 01, and a catalogue resolver. It must name every rung of the ladder (see the note below) | The demo resolves through `Address`; no string comparison of addresses remains |
| 2 | **Envelope and uniform access.** The envelope, `invoke`, and local, remote and adapter bindings | Every pricing-calc call goes through `invoke`; the Python service is unchanged |
| 3 | **Topology.** One record per call, linked from the envelope; evidence keyed on it | `/evidence` can show the topology behind any mismatch |
| 4 | **Composer.** An outcome in, a plan out: a one-step quote, and an account report of several steps | No controller names `PricingCalc`; an account's value is reported through the composer, and the stage 1 shadow shows Java 2.0 getting the total wrong |
| 5 | **Catalogue as a service.** Addressed, bindable `local` or `remote`, like the inventory and governor | All three tooling parts fold in and out the same way |
| 6 | **Settle and tidy.** The inventory and governor work on the new shapes; `guide.md`, the tour narration and the MLP plan updated | A newcomer can follow the guide from a fresh clone |

### Note: addressing the capability and the implementation

Today, `pkg:amorphic/pricing-calc@2.1?lang=java` mixes the capability (`pricing-calc`) with an implementation (`@2.1?lang=java`). Where it runs, the `local` or `remote` binding, sits beside the address in the table and has no address of its own.

Spec 01's narrowing ladder covers every rung, and slice 1 must be able to name each one:

- `pricing-calc`: the capability (logical)
- `@2.1`: the version
- `?lang=java`: the implementation
- the running service, or the in-process bean: the manifestation (this one, here)

Slice 3 depends on this. A topology record must name exactly what ran, which is the manifestation. Without an address for it, the record falls back to the binding URL, which is a location, not an identity.

**Deferred to level 301:** the capability and runtime duality as behaviour, meaning evidence per binding, and two runtimes behind one address compared live. The skeleton only has to name both levels.

## Progress

| Slice | State |
|---|---|
| 0 Groundwork | Done, 16 November 2026. Tag `mlp/102` pushed |
| 1 Addressing | Done, 17 November 2026. `:addressing` built to spec 01; the inventory, governor and app resolve through it |
| 2 Envelope and uniform access | Done, 23 November 2026. `:envelope` and `:access` built to spec 02; every pricing-calc call goes through `invoke`; Java speaks the envelope, Python is reached through an adapter that records its timings |
| 3 Topology | Done, 24 November 2026. `:topology` built to spec 03; every call records the topology it ran on, addressed by a hash of its content; instances are declared in `instances.yaml`; services report themselves on `/meta`, and a table that routes to the wrong instance is refused |
| 4 Composer | Done, 24 November 2026. `:composer` built to spec 04; `/quote` and the new account report (`/accounts/{account}/value`) ask for outcomes, and the composer runs each recipe from the catalogue with one route per step and one topology per plan; at stage 1 the shadow shows Java 2.0 valuing the sample account at 2216.23 instead of 2216.22 |
| 5 Catalogue as a service | Done, 1 December 2026. `:catalogue` and `:catalogue-service` built to spec 05; the catalogue has its own address and a `local` or `remote` table entry like the inventory and governor, and `./demo tooling remote` moves all three; the app keeps one copy, refreshed by change events and a renewed lease, carries on with a stale copy when the catalogue can't be reached, and an edit that removes an address is refused |
| 6 Settle and tidy | Part 1 done, built 2 December 2026 and merged the day after: the inventory shows who answers each placement and the evidence's instances, topologies and outcomes; the governor's holds and proposals say what it saw. Part 2 (the words) is done too, checked 22 December 2026: `guide.md` walks the whole story with outputs captured from real runs, much of it from a fresh clone, and the tour, the demo's README and the MLP plan have been kept in step with later work |

## Slice 0 brief

A handover for doing slice 0 in Claude Code. It is a move, not a change: no code changes, no renamed Gradle projects or packages.

**Goal:** the current demo is tagged, the inventory and governor (core and service) live in `amorphic-systems/`, and the build enforces that framework projects never depend on demo projects. The tour behaves exactly as before.

### Steps

1. **Tag.** Tag the current `main` as `mlp/102`, annotated: "MLP at demo level 102, as described in The Governor". Push the tag only when Stephen says so.
2. **README pointer.** Add one line near the top of `README.md`: the code as described in The Governor article is at tag `mlp/102`; `main` is moving on to the walking skeleton.
3. **Move the four projects** with `git mv`, keeping their directory names flat for now (module names are still open, see "For discussion"):
   - `amorphic-inventory/inventory-core` → `amorphic-systems/inventory-core`
   - `amorphic-inventory/inventory-service` → `amorphic-systems/inventory-service`
   - `amorphic-governor/governor-core` → `amorphic-systems/governor-core`
   - `amorphic-governor/governor-service` → `amorphic-systems/governor-service`

   Then remove the empty `amorphic-inventory/` and `amorphic-governor/` directories.
4. **Update every place that names the old paths:**
   - `settings.gradle.kts`: the four `projectDir` lines.
   - `amorphic-demo-env/compose.yaml`: the `dockerfile:` lines for `inventory` and `governor`.
   - `amorphic-systems/inventory-service/Dockerfile` and `amorphic-systems/governor-service/Dockerfile`: the `cp .../build/libs/...` line in each.
   - `README.md`: the four rows of the component table.
   - `CLAUDE.md`: the paths in the Inventory and Governor bullets.
   - `docs/history/amorphic-mlp-plan.md`: the paths in the headings of sections 5 and 6 only. The rest of that plan is the MLP's history and stays as written.
5. **Dependency check.** Add a task to the root build, wired into `check`. A framework project is any project whose directory is under `amorphic-systems/`. The task fails if a framework project has a project dependency, in any configuration, on a project outside `amorphic-systems/`. Prove it works once: add a dependency from `:inventory-core` on `:pricing-calc-core`, see the build fail with a clear message, then remove it.
6. **Check nothing still points at the old paths.** `grep -rn "amorphic-inventory\|amorphic-governor"` finds nothing outside `.git/` and build output.
7. **Verify:**
   - `./gradlew build`, and `./gradlew :amorphic-demo-app:bootJar -PfoldIn=true` (the two CI steps).
   - `docker compose -f amorphic-demo-env/compose.yaml config --quiet`.
   - Both service images build from the new paths, for example by moving the tooling remote (`./demo tooling remote`) and back (`./demo tooling local`).
   - `./demo tour` runs stages 0 to 4 with the same story and output as before.
8. **Close the slice.** Mark slice 0 done in the progress table, with the date. In IntelliJ, reload the Gradle project so the modules pick up the new paths.

### Not in slice 0

- Changing code, Gradle project names or packages.
- The text check for demo words.
- Touching the catalogue, the rules, the stage files or the tour.

## Slice 1 brief

A handover for doing slice 1 in Claude Code. The spec is "01 - Consistent Addressing" in The Knowledge (`realising/specs/`), settled on 16 November 2026 apart from section 9, which slice 1 doesn't need. Read its Decisions list first.

**Goal:** one general `Address` type, and a resolver, in a new framework project. Every place that compares, parses or orders addresses by hand goes through them instead. The tour behaves exactly as before: every address on disk and on screen is unchanged.

### What goes in `amorphic-systems/addressing`

A new Gradle project, `:addressing`, at `amorphic-systems/addressing`, package `dev.amorphic.addressing`. Plain Java, with no dependencies. It is a framework project, so it must not mention pricing: its tests use neutral examples, such as `pkg:amorphic/greeter@1.0.1?lang=java` from the notes.

1. **`Address`**: kind, name, an optional version or range, and qualifiers.
   - Parses the PURL form `pkg:<kind>/<name>[@<version or range>][?<key>=<value>&...]`. In the demo the kind is always `amorphic`.
   - Prints the canonical form, with qualifiers sorted by key. Equality is by value.
   - Says which rung it is on: capability, range, version or implementation (an implementation has at least one qualifier).
   - `narrows(other)` and `broaden()`. Broadening drops one dimension: qualifiers, then version, then range.
   - Clear errors for bad input, in the style of today's `'x' is not a valid address (expected ...)`.
2. **`Version` and `Range`**: a version is a scheme value with one scheme, dotted numbers, which is also the default. Versions compare part by part as numbers, with a missing part read as 0. A range is a wildcard: `2.*` or `*`.
3. **`Instance`**: names a manifestation, with an identity, the `Address` it realises, and an optional host `Instance`. It is the type only, with tests for the three cases in the spec: an artefact identified by its hash, a deployed service identified by a deployment id, and an in-process part identified by its host plus the part's name. It has no text form yet. Slice 3 decides that, when topology records need it.
4. **`Resolver`**: chooses one candidate for a requested address.
   - The highest version that satisfies the request, with qualifiers matching exactly.
   - A floating request skips withdrawn and planned candidates. A pinned request still resolves to a withdrawn candidate, with a warning in the result.
   - No match returns an error naming what was asked for and what is available. It never falls back.
   - Candidates are anything with an `Address` and a withdrawn or planned state, so the resolver doesn't depend on the catalogue.
   - It takes the caller's preference as a parameter, with one preference for now (highest version).

### Where it replaces string handling

5. **Root build:** add `:addressing` to `settings.gradle.kts`. `:inventory-core`, `:governor-core` and `:amorphic-demo-app` depend on it.
6. **`inventory-core`:**
   - `Catalogue` parses each version's address when it loads, so a bad address fails the load with its file and the reason.
   - `Catalogue.find` matches by `Address`, not text, and gains a `resolve(request)` that uses the `Resolver`.
   - `ObservedInventory` matches routed roles to catalogue entries by `Address`.
   - `Tooling`'s three addresses become `Address` values.
7. **`governor-core`:**
   - `RuleGovernor.newest()` asks the catalogue to resolve `pkg:amorphic/<capability>@*`. The "can run remote" check stays in the governor: it is about where a version runs, not what it is.
   - Every `Tables.compareVersions` becomes a `Version` comparison, and `compareVersions` is deleted.
8. **The demo app:**
   - Delete `dev.amorphic.demo.pricing.Address` and use `dev.amorphic.addressing.Address`.
   - `Bindings` reads the `lang` qualifier and the version from it.
   - The app's tests gain a check that every address in the stage files and the catalogue reads and prints back exactly. That check lives in the demo, not the framework.
9. **On the wire:** the HTTP and JSON shapes (`RoutingView`, `EvidenceView`, `InventorySnapshot`, the evidence log) keep addresses as canonical text. They are parsed at the edges, and nothing compares the text.

### Verify

- `./gradlew build` and `./gradlew :amorphic-demo-app:bootJar -PfoldIn=true`. `checkFrameworkDependencies` passes with `:addressing` included.
- `git grep -n "compareVersions\|address().equals\|indexOf('@')"` finds nothing in main code.
- `./demo tour` runs stages 0 to 4 with the same story, and the governor sequence in the guide's Part 2 proposes the same six steps.

### Not in slice 1

- Resolving a kind alias to its specification's address (spec 4.1). The kind is held as text for now.
- A text form for `Instance`, and anything that records what ran: that is slice 3.
- Other version schemes, comparison ranges and other caller preferences (spec section 10).
- Changing any address on disk, the catalogue format, or the evidence keys.

## Slice 2 brief

A handover for doing slice 2 in Claude Code. Read the slice 2 decisions under "Decided" first.

**Goal:** every pricing-calc call goes through one `invoke(address, envelope)`, whatever the binding. The Java service speaks the envelope natively; the Python service is reached through an adapter and is unchanged. The tour behaves exactly as before: same stages, same numbers, same addresses and stage files.

### Step 0: spec

1. **Done, 23 November 2026.** Spec "02 - Envelope and Uniform Access" in The Knowledge (`realising/specs/`) is settled. Read its Decisions list first. It follows the notes: a header plus named aspects, not a flat shape.

### What goes in `amorphic-systems/`

2. **`:envelope`** (`amorphic-systems/envelope`, package `dev.amorphic.envelope`). Depends on `:addressing` and Jackson only.
   - `Envelope`: a header, an `id` and a `purpose` (the `Address` of the envelope's own specification), plus `aspects`, keyed by name. Each `Aspect` has a `schema` (an `Address`) and a `body` (a JSON tree). Nothing else at the top level.
   - Two purposes, as constants: `pkg:envelope/request@1.0` and `pkg:envelope/reply@1.0`. Each must contain a `primary` and a `causation` aspect (`causedBy`: a list of ids); building or reading one without them is an error. Extra aspects are kept and ignored.
   - A reply's causation holds the request envelope's id. A failure is a reply whose primary aspect is an error (`{"error": "..."}`) under its own schema.
   - Reads and writes the JSON form, with addresses as canonical text, parsed at the edges. Example, from spec 02:

     ```json
     {"id": "e-7f3a", "purpose": "pkg:envelope/request@1.0",
      "aspects": {
        "primary":   {"schema": "pkg:schema/greeting-request@1.0", "body": {"name": "Ada"}},
        "causation": {"schema": "pkg:schema/causation@1.0", "body": {"causedBy": ["r-0042"]}}}}
     ```
3. **`:access`** (`amorphic-systems/access`, package `dev.amorphic.access`). Depends on `:addressing` and `:envelope`.
   - `Invoker`: `Reply invoke(Address address, Envelope request)`. `Reply` holds the reply envelope and its `Timing` (total time; for the adapter, also the time spent in the service, so adapter time = total minus service). Timings stay with the binding and go to evidence; they are not an aspect (spec 02).
   - **`LocalBinding`**: calls a `Handler` (envelope in, envelope out) in the same process.
   - **`RemoteBinding`**: `POST {url}/invoke` with the envelope as JSON; the reply is an envelope.
   - **`AdapterBinding`**: wraps a plain REST service. Its `AdapterSpec` says the method and path, which fields of the primary aspect become query parameters, and which response fields become the reply's primary aspect. Error responses become error replies. It times the service call.
   - Framework tests use neutral examples (`greeter`), with a tiny in-test HTTP server for the remote and adapter bindings.
4. **Schemas in the catalogue.** The catalogue format gains a `schemas:` section: each entry is an address and a file path relative to the catalogue. `Catalogue.schema(Address)` resolves one with the `Resolver`. A schema file is JSON Schema. The framework's own schemas (the two purposes and `causation@1.0`) ship as resources in `:envelope`, and the catalogue resolves them too. Each capability version says how it is reached: `access: envelope` or `access: adapter`, with the adapter's spec.

### In the demo

5. **Schemas.** `amorphic-demo-env/schemas/` holds `pricing-calc-convert-request@1.0` and `-reply@1.0` as JSON Schema files (failures use the framework's built-in `pkg:schema/error@1.0`), listed in `catalogue.yaml`. Python 1.0 gets `access: adapter` (`GET /convert`, `amount`, `from`, `to` → query, `amount`, `currency` ← body). Java 2.0 and 2.1 get `access: envelope`.
6. **Java service.** `ConvertController` gains `POST /invoke`, using `:envelope`. `GET /convert` and `/health` stay, because the tour asks both services directly for 732.98.
7. **Java images.** `build_java_image` in `./demo` builds from the current tree, with `pricing-calc-java/pricing-calc-core` taken from the tag (`git archive` HEAD, then overlay core from `refs/tags/pricing-calc-java/<version>`). So 2.0 keeps HALF_UP and its version, and the service shell speaks the envelope. Say this in a comment beside the function.
8. **The app.**
   - `PricingEndpoint`, `RemotePricingEndpoint` and `LocalPricingEndpoint` give way to `Invoker`s. `Bindings` picks one from the table's binding and the catalogue's `access`: `local` → `LocalBinding` around a demo `Handler` that calls `PricingCalcCore`; `remote` → `RemoteBinding` or `AdapterBinding`. The stage files and binding types don't change.
   - `RoutingPricingCalc` builds one request envelope per call (`causation` = the request id) and sends the same envelope to champion and shadow. An error reply becomes `PricingRejectedException`, as today.
   - Fail fast at startup if a routed address's schema or adapter spec can't be resolved, in the style of today's `AddressTableException`.
9. **Evidence.** Each record gains `served_ms` and, on the adapter path, `served_service_ms` (and the same for the shadow). The log line carries them; `/evidence` and the tour stay as they are. This is the data for the future story "the adapter costs, so go native".

### Verify

- `./gradlew build` and `./gradlew :amorphic-demo-app:bootJar -PfoldIn=true`; `checkFrameworkDependencies` passes with `:envelope` and `:access`.
- `git diff main --stat -- pricing-calc-py` is empty.
- A Java 2.0 image built the new way still answers 916.23 for 732.98, and `POST /invoke` returns a reply envelope.
- `./demo tour` runs stages 0 to 4 with the same story; the governor sequence in the guide's Part 2 proposes the same six steps.
- The evidence log shows `served_service_ms` on Python calls.

### Not in slice 2

- A telemetry aspect: timings travel beside the envelope, not in it.
- Topology records. `causation` holds the request id only; slice 3 links it to a topology record.
- Validating primary aspects against their schemas at run time. Schemas are named and resolved; validating comes later.
- A schema registry (Apicurio): to revisit, not a must-have.
- Python speaking the envelope natively, and the "rewrite to native" story.
- New Java versions or tags, and any change to addresses, stage files, the tour or the guide's output.

## Slice 3 brief

A handover for doing slice 3 in Claude Code. Read the slice 3 decisions under "Decided" first. **Settled, 24 November 2026**, with spec 03.

**Goal:** every call leaves a fixed record of exactly what ran, so `/evidence` can show the topology behind any mismatch. The tour behaves as before: same stages, same numbers, same addresses and stage files.

**Why (from "Framework to manage processing through the use of topologies").** A topology is a fixed definition of the resources an activity used: the exact versions and instances. It is like a prepared query against an ad hoc one: the ad hoc call resolves the best route now, and the record keeps what that route was. With it you can replay a call on exactly the same resources, and when a defect is found in one instance, you can find everything it produced.

### Step 0: spec

1. **Done, 24 November 2026.** Spec "03 - Topology" in The Knowledge (`realising/specs/`), from the note above and this brief, settled with Stephen. It builds on spec 01 (instances) and spec 02 (causation).

### The shape

2. **A topology is the resolved shape, not the call.** For one call it lists each role (champion, shadow, canary) with its requested address, the address it resolved to, the binding, and the instance that ran it, plus the caller (the app's instance). The table generation is not part of it: it goes in the call record, so a table change that leaves the shape alone keeps the same topology. **Settled:** its id is a hash of that content, so calls that ran on the same shape share one topology, and evidence keyed by topology id still counts like today's address pairs, just more exactly.
   - **A topology has an address,** like everything else: kind `topology`, named after the capability, with the hash as a qualifier, for example `pkg:topology/pricing-calc?hash=5f2c1a9e`. This needs no change to the grammar or `Address`. Broadening it to `pkg:topology/pricing-calc` asks for every topology pricing-calc has run on, which is the question to ask once a defect is found. A topology is always looked up by its exact address, not through the `Resolver` (which picks among versions).
   - When the composer lands (slice 4), a topology covers a whole plan, and the name becomes the outcome (for example `quote`).
   - **Later:** the hash as a version under a second version scheme (for example `pkg:topology/pricing-calc@#5f2c1a9e`). That is the second scheme spec 01 defers until one is needed (section 5's symbol idea); it changes spec 01, `Version` and the parser, so not now.
3. **A call record names its topology.** One line per call: the call's envelope id, its `causedBy`, the table generation, the topology's address, and the timestamp. The topology itself is written once, the first time it is seen. This is how "causation links to a topology record" works: the record holds the envelope id, so nothing extra rides in the envelope.
4. **Instances in text.** **Settled:** no new address syntax. An instance is written as a small JSON object, `{"identity", "realises", "host"}`, with `realises` as a canonical address and `host` as the host's identity. PURL has nowhere for "realises" or "host" (discussion item 7), and this avoids inventing a form before one is needed.
5. **Instances are declared before they appear (spec 01, section 8).** **Settled:** the system allocates an identity when it declares an instance, not when the instance turns up.
   - `amorphic-demo-env/instances.yaml` (checked in, beside the catalogue; the inventory's half of it) declares each instance: its `identity`, the address it `realises`, and its `handle` (the binding URL). For example `java-pricing-v2.1` realises `pkg:amorphic/pricing-calc@2.1?lang=java` at `http://java-pricing:8080`. Java 2.0 and 2.1 are two declared instances behind the same URL, which is how the demo swaps them.
   - The app is declared too: `demo-app-remote` and `demo-app-foldin`, one per build, realising `pkg:amorphic/demo-app@0.1?lang=java`, and `demo-app-dev` for running from a checkout. A folded-in core is a part of it: `Instance.part(app, "pricing-calc")`. *As built:* the app's address is not added to the catalogue yet, so the inventory's output is unchanged.
   - `./demo` allocates nothing. It deploys what is declared and passes each service its declared identity (`AMORPHIC_INSTANCE`). The image id is a property of the instance (what it was built from), not its identity, so redeploying the same image keeps the same instance.
   - **Appearing without a declaration** is allowed only where the catalogue says so: one setting, `accept-undeclared` (false in the demo). When it is true, the thing is recorded as *undeclared*, with what it reported, and is never given a made-up identity. This is the thin form of a namespace configured to accept that pattern.

### The handshake

6. **A service says who it is: `GET /meta`.** Java and Python both gain it. It returns the instance as JSON (point 4): `identity` from `AMORPHIC_INSTANCE`, and `realises` from the code itself (the core's own version), so a lingering 2.0 can't claim to be 2.1 even if it is mislabelled. `/health` stays as it is. Python's `/convert` is untouched.
7. **Checked when a table is applied, and at startup.** For each remote role, the app reads `/meta` and checks that the service realises the routed address and that its identity is declared for that handle. A mismatch refuses the table, naming both sides, for example: "routed to `pricing-calc@2.1`, but `http://java-pricing:8080` is `java-pricing-v2.0`, which realises `pricing-calc@2.0`". No silent fallback (spec 01, section 7). `./demo` waits until `/meta` reports what it deployed before it applies a table.
8. **Checked on every call where the service speaks the envelope.** Java's reply carries an extra `instance` aspect (`pkg:schema/instance@1.0`, built in; spec 02 allows extra aspects). The topology records who actually answered, not who was expected. A container swapped between calls shows up as a different topology, so evidence keeps it apart. The adapter path (Python) has the handshake only.

### What goes in `amorphic-systems/`

9. **`:envelope`** gains the built-in `pkg:schema/instance@1.0` and `InstanceJson`, the text form in point 4, read and written at the edges.
10. **`:access`** gains `Meta.read(url)`: `GET {url}/meta` into an `Instance`, over the same HTTP/1.1 client.
11. **`:inventory-core`** gains `Instances`: loads `instances.yaml` and answers "what is declared for this handle and address?" `Catalogue` gains `acceptUndeclared`. *As built:* the inventory's snapshot doesn't list the declared instances yet; `Handshake` (the check in point 7) lives here instead.
12. **`:topology`** (`amorphic-systems/topology`, package `dev.amorphic.topology`). Depends on `:addressing`, `:envelope` and Jackson only.
   - `Topology` (caller, roles) with a content-hash `id()` and an `address()` (`pkg:topology/<name>?hash=<id>`), and `CallRecord` (envelope id, `causedBy`, generation, topology address, time).
   - `TopologyLog`: append-only JSON lines in one file. `record(call, topology)` writes the topology once and the call every time; `topology(address)` and `calls(address)` read back, and `topologies(name)` lists every topology under a broader address. It survives a restart: on start it reads the file to learn which topologies it has already written.

### In the demo

13. **The services.** Java's `InvokeController` adds the `instance` aspect to every reply. Both services serve `/meta`.
14. **The app.** The handshake runs where tables are applied (`ReloadablePricingCalc`) and at startup; a refused table is reported like today's `AddressTableException`. `RoutingPricingCalc` builds the topology for each call from the resolved targets, the handshake and any `instance` aspect, and hands it to `TopologyLog` with the call. `GET /topology?address=<address>` returns a topology, or, for a broader address such as `pkg:topology/pricing-calc`, the list of them; `GET /topology/calls?address=<address>` returns a topology's calls.
15. **Evidence.** Counters are keyed by topology id. `/evidence` keeps today's fields (served and shadow addresses come from the topology), and each comparison and `lastMismatch` gains `topology`, its address. The log line gains `topology` too.
16. **`./demo`.** Passes declared identities as in point 5 and waits on `/meta` as in point 7. The app's records go to `.run/records/topology.jsonl` (a writable mount; the app's view of `.run/` itself stays read-only). Restarting the app keeps the file; `./demo down` removes it with the rest of `.run/`.

### Verify

- `./gradlew build` and `./gradlew :amorphic-demo-app:bootJar -PfoldIn=true`; `checkFrameworkDependencies` passes with `:topology`.
- `./demo tour` runs stages 0 to 4 with the same story.
- At stage 1, `/evidence`'s `lastMismatch.topology` resolves through `/topology` to `java-pricing-v2.0` as the shadow, by identity, not URL.
- **A lingering 2.0:** with the Java 2.0 container still running, applying a table that shadows to 2.1 is refused, naming both sides.
- **A swap between calls:** replacing the Java container behind a live table shows up as a new topology on the next call.
- After `docker compose restart app`, the same topology address still resolves; redeploying the same image keeps the same instance.

### Not in slice 3

- Replaying a call from its topology, and finding everything a defective instance produced. The records make both possible; neither is built.
- The inventory or governor reading topology records. Evidence's governor-facing shape stays the same.
- Services registering themselves in the inventory, metadata beyond identity and realises, and a lifecycle state machine (see "Future stories").
- The handshake for the tooling services (inventory, governor) when remote.
- A text address form for instances (discussion item 7), and realms (item 8).
- Carrying the topology id inside the envelope (an aspect). The record points at the envelope instead.
- Rotating or pruning the records file.

## Slice 4 brief

A handover for doing slice 4 in Claude Code. Read the slice 4 decisions under "Decided" first. **Settled, 24 November 2026**, with spec 04.

**Goal:** the app stops calling pricing directly. Each endpoint states the outcome it wants, and a composer works out the plan, resolves each step's address and invokes it. `/quote` becomes a one-step plan. A new account report is a plan of several steps: load an account's positions, convert each to USD, and add them up. The tour's pricing story runs unchanged underneath, and at stage 1 the shadow shows Java 2.0 getting an account's total wrong, not just one price.

**Why (from the Directory, Composer and Concierge articles).** A caller should say what it wants, not how to get it. The composer turns an outcome into a plan of addressed steps, so any step can be moved, replaced or checked without the caller changing. One step proves only that the call goes through a new layer; several steps with a fan-out prove the layer composes.

### Step 0: spec

1. **Done, 24 November 2026.** Spec "04 - Composition" in The Knowledge (`realising/specs/`), from this brief and the composition notes, settled with Stephen. It builds on spec 01 (addresses), spec 02 (causation) and spec 03 (a topology covers a whole plan).

### The account report

2. **The outcome.** `GET /accounts/{account}/value?currency=USD` returns the account's value in one currency, with each position's converted amount, who converted it, and the total.
3. **The positions.** A new capability, `pkg:amorphic/positions@1.0`, returns an account's holdings: amount and currency for each. In the demo it is a local handler in the app, reading `amorphic-demo-env/accounts.yaml` (checked in). It is always local, so it needs no service, no stage files and no handshake. **Settled:** local only. The plan still uses two capabilities; making positions a service is for later.
4. **The sample account.** Chosen so the half-penny case lands in the total:

   | Position | Amount | In USD (Python 1.0, Java 2.1) | Java 2.0 |
   |---|---|---|---|
   | Pounds | 732.98 GBP | 916.22 | 916.23 |
   | Euros | 1000.00 EUR | 1050.00 | 1050.00 |
   | Cash | 250.00 USD | 250.00 (no conversion) | 250.00 |
   | **Total** | | **2216.22** | **2216.23** |

   The pricing services convert only GBP to USD, EUR to USD and GBP to EUR, and nothing to itself. So a position already in the report's currency needs no convert step, and the plan leaves it out. That is a small, real planning decision.

### The composer

5. **Outcomes are addressed.** **Settled:** their own kind, `pkg:outcome/quote@1.0` and `pkg:outcome/account-value@1.0`. An outcome is what a caller asks for, not a capability that runs, so the kinds stay apart. The topology is named after the outcome (`pkg:topology/account-value?hash=…`, spec 03, section 3). Spec 01's list of kinds (section 4.1) gains `outcome`.
6. **Recipes live in the catalogue.** Each outcome lists its steps; each step names a capability address and where its input comes from. One fan-out form, "for each item of an earlier step's output", with a pass-through: items meeting one stated condition (a field equal to a value from the outcome's input, such as the currency) go on unchanged with no call. Then one reduce step, the sum. This is a fixed recipe, not a planner: there is no choosing between recipes and no cost model. **Settled:** the sum is its own local capability, `pkg:amorphic/sum@1.0`, so every step is an addressed `invoke`, appears in the topology, and could be swapped like any other.
7. **Each step goes through what's there today.** A convert step is resolved and routed exactly as now: the address table, champion, shadow, canary, the handshake and evidence. The composer doesn't know about stages.
8. **Routing is decided once per plan.** **Settled:** at the canary stage, the champion is chosen once when a plan starts, and all of its conversions go there. A report is answered by one consistent set of resources and runs on one topology, like a prepared query (spec 03). A quote is a one-step plan, so it behaves as today.
9. **Causation.** The outcome request has its own envelope id. Each step's envelope names it as `causedBy`, so from a report you can reach every call it made, and from any call the report that caused it.
10. **One topology for the plan.** A report's topology is named after its outcome and lists each step's roles (spec 03 already allows this). Call records stay one per call, as now. A quote's topology is the one-step case.

### What goes in `amorphic-systems/`

11. **`:composer`** (`amorphic-systems/composer`, package `dev.amorphic.composer`). Depends on `:addressing`, `:envelope`, `:access` and `:topology`. `Recipe` (read from the catalogue), `Plan` (a recipe applied to an input: the steps with their resolved addresses) and `Composer.run(outcome, input) -> result`, which invokes each step through an `Invoker` it is given. Framework tests use neutral examples (`greeter`, `shout`), never pricing.
   - *As built:* there is no `Plan` type. The plan is the `Router.Route` the composer chooses for each step from one `Routing` snapshot (`Router.begin()`); a route is the leg that serves plus an optional compared leg. `Composer.run(outcome, envelope)` returns a `Run`: the reply, each step with its calls, and `completed`, which finishes once the comparisons are in, with the shadow result and the plan's recorded topology. Recipe expressions are dotted paths starting with `input`, `item` or an earlier step's name, checked when the catalogue loads. The last step can't fan out.
12. **`:inventory-core`'s `Catalogue`** gains `outcomes` with their recipes. *As built:* so `:inventory-core` depends on `:composer`, for `Recipe`.

### In the demo

13. **The app.** `QuoteController` asks the composer for `pkg:outcome/quote`; a new `AccountController` asks for `pkg:outcome/account-value`. Neither names `PricingCalc`. The pricing routing becomes the invoker the composer is given for pricing-calc steps; positions and sum are bound local.
14. **Evidence** stays per convert call, so the tour's numbers don't change. A report also states the shadow's total where there is a shadow, so stage 1 can show "this account would have been valued at 2216.23".
   - *As built:* the shadow total isn't in the report's reply (it arrives after the reply is sent). It is in `/evidence` under `outcomes`, which counts each outcome's served result against its shadow result; the tour reads it from there.
   - *As built, a change to slice 3:* comparisons are now counted per pair of instances compared, not per topology. A report's topology differs from a quote's, so keying by topology would give each report its own bucket with a handful of matches, and the gate (every comparison needs 1000 in a row) would hold back any stage in which someone asked for a report. The evidence is about the two instances, whichever plan they served. Each comparison still names the latest topology it was seen on, and a swapped instance is still counted apart.
   - *As built:* a quote's topology is now `pkg:topology/quote?hash=…`, not `pkg:topology/pricing-calc`, and each role names its step. When a shadowed step comes before other steps, the composer runs those again on the shadow's answers; those calls are recorded on the same topology.
   - *As built:* the inventory lists positions and sum as capabilities running in-process in the app (always).
15. **`./demo`** gains `./demo report [account]`. The tour asks for the sample account's value at stage 1 (Python and Java 2.0 disagree by a cent) and at stage 4 (inside the app), in plain words. `guide.md` and the README gain the report, with captured output.

### Verify

- `./gradlew build` and the fold-in build; `checkFrameworkDependencies` passes with `:composer`.
- `./demo tour` runs stages 0 to 4 with the same story and numbers, plus the report at stages 1 and 4.
- At stage 1, the report's total is 2216.22, and its shadow total is 2216.23.
- From a report's envelope id, `/topology/calls` lists the conversions it caused; the report's topology names both capabilities.
- A position already in USD makes no convert call.

### Not in slice 4

- Choosing between recipes, planning by cost or value, and the Concierge.
- Recipes beyond one fan-out and one reduce; conditional steps other than the fan-out's pass-through.
- Attaching new demands to running work (DAG Amortisation).
- Evidence or a governor gate on whole outcomes. Evidence stays per call.
- Writes: the positions are read only.

## Slice 5 brief

A handover for doing slice 5 in Claude Code. Read the slice 5 decisions under "Decided" first. **Settled, 1 December 2026**, with spec 05.

**Goal:** the catalogue becomes a part like the inventory and governor. It has its own address and an entry in the address table, `local` (in-process, the default) or `remote` (its own service), and only a human moves it. Readers keep a copy and are told when it changes, so moving it changes nothing they do. All three tooling parts fold in and out the same way: `./demo tooling remote` moves all three.

**Why (from the catalogue notes).** Everything asks the catalogue what exists: routing, the composer, the inventory and the governor. Today each of them reads `catalogue.yaml` from disk on every use, so the catalogue is a file, not a part: it can't move, it has no address that runs, and nothing is told when it changes. Making it a served part, with copies and change events, is the thin start of the catalogue the notes describe. Lookups by address are the next pass (spec 05, section 7).

### Step 0: spec

1. **Done, 1 December 2026.** Spec "05 - Catalogue" in The Knowledge (`realising/specs/`), from this brief and the catalogue notes, settled with Stephen. It builds on spec 01 (addresses), spec 02 (bindings), spec 03 (instances) and spec 04 (recipes).

### The catalogue as a part

2. **Address.** `pkg:amorphic/catalogue@0.1?lang=java`, kind tooling, `locations: [local, remote]`, service `catalogue` at `http://catalogue:8080`. It replaces `pkg:amorphic/catalogue@1.0?lang=yaml` (`locations: [file]`): the file is now the catalogue's store, not the catalogue.
3. **One read gives the whole catalogue**, with its version (a SHA-256 hash of the content served) and the schemas' content inlined. Remotely: `GET /catalogue`. **Settled:** whole catalogue for now; the lookups that would replace it are listed in spec 05, section 7, and moving to them is raised until it's done.
4. **Copies and change events.** **Settled:** built thin, and the same in-process and remote.
   - A reader reads the catalogue on start and keeps the copy.
   - It subscribes. Remotely that's `POST /subscriptions` with a callback URL; in-process it's a listener.
   - The catalogue checks its store every second. When the content's hash changes, it sends a change event (`{address, version}`) to every subscriber, and the reader reads again.
   - A subscription is a lease. The reader renews it every 5 seconds and the reply carries the current version, so a lost event, or a catalogue restarted with no subscribers, is put right within one renewal. A lease that isn't renewed for 15 seconds is dropped.
   - If the catalogue can't be reached, the reader keeps its copy and marks it **stale**, with the time it was last confirmed.
5. **Append only, enforced.** **Settled.** The catalogue only grows: a version that should no longer be used is withdrawn (a logical delete), never removed. So the current content is the catalogue as of now, and its history is the catalogue as of earlier times. When the store changes, the catalogue checks that every address it served before is still there. If one is missing, the edit is refused: it keeps serving the previous version, sends no event, and reports the refused edit (on `/health` and in the inventory) with the missing addresses until the file is put right. Pass 1 keeps no history, so the check compares with what the catalogue has served since it started: an entry deleted while it is stopped isn't caught.
6. **Tooling services read through the app.** **Settled.** The inventory and governor services call the app's `GET /catalogue`, which answers with the copy the app is using and its version. They already read the app's table and evidence this way, so they still only need the app's URL, and all three agree on the version.

### What goes in `amorphic-systems/`

7. **`:catalogue`** (`amorphic-systems/catalogue`, package `dev.amorphic.catalogue`), plain Java plus Jackson.
   - `Catalogue` moves here from `:inventory-core`, unchanged apart from its package. `:inventory-core` depends on `:catalogue`.
   - *As built:* schemas carry their `content`, and the file and the wire share one parse path: `Catalogue.tree(path)` reads the YAML into a JSON tree with each schema's text added, and `Catalogue.fromTree` reads that tree, from a file or from the wire. The version is a SHA-256 of the tree's JSON text. `Catalogue.addresses()` is what the append-only check compares. The framework libraries log through the JDK's `System.Logger`, so `:catalogue` adds no logging dependency.
   - `CatalogueCopy`: the content plus its version.
   - `CatalogueJson`: the wire form, with schemas inlined.
   - `CatalogueSource`: `read()` and `subscribe(listener)`. `FileCatalogue` is the in-process one: it reads the store, works out the version, and watches for changes. `RemoteCatalogue` reaches a catalogue service over HTTP, including the lease.
   - `CatalogueCache`: a reader's copy. It reads on start, re-reads on an event or a renewal that shows a new version, keeps the copy when the catalogue can't be reached, and reports whether it is current or stale.
   - Framework tests use neutral examples (`greeter`), never pricing.
8. **`:catalogue-service`** (`amorphic-systems/catalogue-service`): a small Spring Boot service over a `FileCatalogue`. It answers `GET /catalogue`, `POST /subscriptions`, `GET /health` and `GET /meta` (an instance declared in `instances.yaml`, like the pricing services), and sends change events to subscribers.

### In the demo

9. **The address table's `catalogue` entry.** Champion only, `local` or `remote`, and no entry means local, exactly like `inventory` and `governor` (`AddressTable.checkTooling`). When a table is applied, the catalogue entry is applied first, so the rest of the table is checked against the catalogue it names. A table that routes the catalogue to a service that doesn't answer is refused, as a failed handshake is.
10. **The app keeps one copy.** Every reader in the app (bindings, the composer's recipes, `accept-undeclared`, the local inventory and governor) uses the app's `CatalogueCache`, never `Catalogue.load`. When the table moves the catalogue, the app reads from the new place and subscribes there. New: `GET /catalogue` (the copy, its version, whether stale) and `POST /admin/catalogue-changed` (where change events arrive).
   - *As built:* `TableCatalogue` turns the table's `catalogue` entry into a source (the app's own `FileCatalogue`, or a `RemoteCatalogue` per url), and `ReloadableRouting.apply` prepares it first and commits it only when the rest of the table resolves. Bindings are handed the catalogue the table names (`ReloadableRouting.Binder`). The app's in-process `FileCatalogue` keeps watching its file even while the catalogue is remote, so moving back is immediate. The catalogue's old address, `pkg:amorphic/catalogue@1.0?lang=yaml`, is withdrawn in `catalogue.yaml`, not removed.
11. **The inventory** shows the catalogue like the other tooling: where it runs, its version, and whether the app's copy is stale. A stale copy makes the inventory not ready, so the governor holds, as it does on missing evidence. `Tables.guardHumanOnly` covers the catalogue entry too.
12. **`./demo tooling local|remote [inventory|governor|catalogue]`.** With no name, it moves all three. `compose.yaml` gains the `catalogue` service, which mounts `catalogue.yaml` read-only.
13. **The tour is unchanged.** **Settled:** the tour tells the same story; the demo gets reworked after Thursday's demo. `guide.md` and the demo README gain the catalogue: moving it out, an edit to `catalogue.yaml` reaching the app through a change event, and stopping the catalogue service while the app carries on with a stale copy. All with captured output.

### Verify

- `./gradlew build` and the fold-in build; `checkFrameworkDependencies` passes with `:catalogue` and `:catalogue-service`.
- `./demo tour` exits 0, with the same story and numbers.
- `./demo tooling remote` moves all three; quotes and reports keep working; `./demo tooling local` brings them back.
- With the catalogue remote, an edit to `catalogue.yaml` changes the version the app reports within about a second, and only one catalogue read follows it.
- Deleting a version from `catalogue.yaml` is refused: the version stays as it was, and the inventory names the missing address. Putting it back (or withdrawing it instead) clears it.
- With the catalogue service stopped, quotes still work, the app's copy shows as stale, and the inventory isn't ready. Starting it again puts things right within one renewal.

### Not in slice 5

- Lookups by address, and change events that name what changed (spec 05, section 7).
- More than one catalogue, and catalogues working together.
- Writing through the catalogue: `catalogue.yaml` is still edited by hand (append only is checked, not enforced at the source).

*Since (spec 05 pass 3, 5 December 2026):* `catalogue.yaml` is a log of changes, each setting aspects of one entry (`CatalogueLog`, `Entry`, `Aspect`, `Aspects`), and the catalogue's version is the number of the last change, not a SHA-256 of the content. Append only now means earlier changes are never edited; `Catalogue.tree(path)` is gone, and entries are read as the typed `Catalogue` by `Entries`. Lookups may ask for some aspects; routing asks only for `access`. *Pass 4 (same day):* the definition is in the catalogue: definitions (`pkg:definition/<sort>@<version>`) and aspect schemas are entries, a built-in root holds them at 1.0, and every aspect body is checked against its schema. *Pass 5 (same day):* a second, private catalogue, the workshop (`workshop.yaml`, `pkg:catalogue/workshop`). Catalogues have names (`pkg:catalogue/<name>`), apart from the software that serves them; an entry for another catalogue carries a `link` (what it covers, for which callers), and answers carry referrals. The reader (`CatalogueCache`) follows them through `Catalogues`, joins the answers and chooses again, subscribes to each catalogue it reads, and answers without one it can't reach, with a warning. Only the planner (and tooling) is referred to the workshop. *Pass 6 (same day):* links refer by use too (`uses: [shadow]`: anyone may be sent to the workshop to compare, only the planner to serve); the workshop takes appends from the planner (`FileCatalogue.writers`, `append`); the planner's recipe is added there (`PlannedRecipes`, `POST /planner/plans/{problem}`, `./demo plan`, `problems.yaml`), with a `plan` aspect; `pricing-calc` 1.0 and 2.1 carry contracts; the inventory marks versions from the workshop; the app's workshop is `.run/records/workshop.yaml`. *Then (same day):* a recipe widened to shadow runs beside the served one (spec 04, section 10): `Recipes.recipe(outcome, caller, use)`, `Run.RecipeShadow`, evidence `outcomes[].against`, `./demo widen`; callers ask for an outcome's major. *Pass 7 (same day):* the governor proposes widening a workshop recipe to shadow and, once its results have matched the served recipe's on enough requests, publishing it; a human approves each. Such a proposal is a catalogue change, not a table (`CatalogueChange`, `CatalogueSink`, `Governor.Changed`); the published catalogue takes appends from the governor only (`POST /changes` on the service, `POST /admin/catalogue/changes` on the app); the listing carries outcomes; the demo runs both catalogues from copies in `.run/records`.
- Reading the catalogue as of an earlier time: only the catalogue as of now is served.
- Declared instances (`instances.yaml`) and the governor's rules stay files read as they are today.
- Reading the catalogue through the envelope. It's plain HTTP, like the other tooling; moving the tooling onto the new shapes is slice 6.

## Slice 6 brief

A handover for doing slice 6 in Claude Code. Read the slice 6 decisions under "Decided" first. **Part 1 settled, 2 December 2026.** No spec: the inventory and governor read shapes specs 03 and 04 already define.

**Goal:** the inventory and governor see the system in the shapes slices 1 to 5 built: who answered (instances, spec 03), what each comparison ran on (topologies), and what each outcome came to (spec 04). Today the app records all of that, but the inventory's view of evidence drops it, so the governor holds on "a mismatch" without being able to say between which instances or on which topology. Then the words: `guide.md`, the tour narration and the MLP plan, so a newcomer can follow the guide from a fresh clone.

**Split in two (Stephen, 2 December 2026).** Thursday's demo runs on `main` as it is. The code half is built now on a branch and merged after Thursday; the words follow on Friday with the demo cleanup.

### Part 1: the inventory and governor on the new shapes

1. **Evidence as the app has it.** `EvidenceView` gains, per comparison, the two instances compared and the topology it was last seen on, and a list of outcomes (served result against shadow result: total, matches, mismatches). In-process (`InventoryConfig.evidenceView`) and over HTTP (`HttpSources.evidence`) read the same fields from the app's `/evidence`. The old constructors stay.
2. **Who answers each placement.** For each remote role the inventory asks `GET /meta` beside `/health`, and the placement carries the instance that answered (identity and what it realises). If it realises something other than the routed address, that is a problem, naming both sides, as the handshake does. A local role runs in the app. `/meta` not answering while `/health` does is reported on the placement, not a reason to be not ready.
   - *As built:* `MetaCheck` and `HttpMetaProbe` (`Sources.Meta`), asked in parallel with `/health`. The inventory and governor services now answer `/meta` too, like the catalogue service, declared in `instances.yaml` as `inventory-v0.1` and `governor-v0.1`, so with the tooling remote every placement says who answers.
3. **The governor says what it saw.** A hold on a mismatch names the instances compared and the topology (`pkg:topology/…`), and any outcome whose shadow result differed (at stage 1: the account valued at 2216.23 instead of 2216.22). A proposal's evidence names the instances its gate counted. The rules and the tables proposed are unchanged: each proposal still equals the next stage file.
   - *As built:* at stage 1 the governor doesn't hold; it first proposes replacing the withdrawn Java 2.0 shadow (stage 1b). So a proposal also carries `seen`: the same mismatch lines a hold gives (empty when there are none), and `./demo propose` prints them. The outcome's last mismatch (served result, shadow result, topology) comes through in `EvidenceView.OutcomeMismatch`.
4. **`./demo inventory` and `./demo propose`** print the instance beside each placement, the outcomes, and the hold's details. `./demo tour` tells the same story with the same numbers; only these lines gain detail.

### Part 2: the words (Friday)

5. `guide.md` rerun from a fresh clone and recaptured; the tour narration and the demo README brought in step; the MLP plan (`docs/history/amorphic-mlp-plan.md`) points to the skeleton for what has moved on. Briefed on Friday, with the demo cleanup.

### Verify

- `./gradlew build` and the fold-in build; the governor's stage-file tests unchanged and passing.
- `./demo tour` exits 0, with the same story and numbers.
- At stage 1, `./demo propose` proposes stage 1b and, under "seen", names the Python and Java 2.0 instances, the topology and the account valued at 2216.23 instead of 2216.22; `/topology?address=` finds that topology. *Checked 2 December 2026.*
- With the inventory and governor remote, `./demo inventory` and `./demo propose` show the same. *Checked 2 December 2026.*

### Not in slice 6

- Catalogue lookups by address (spec 05, section 7). Done after slice 6, as spec 05's pass 2 (4 December 2026): lookups with a caller and use, a listing and a policy for tooling, a reader's cache of answers, and change events naming what changed.
- The tooling reached through the envelope rather than plain HTTP.
- Governor rules that use topologies or outcomes to decide; they are only reported.

## Moving out

**When:** the first time something other than the pricing demo needs the skeleton. Likely candidates are the level 202 Quarkus capability or the reference implementation itself. A second sign is that slices stop changing the skeleton's interfaces.

**How:** move `amorphic-systems/` into the `amorphic-systems` repository, and switch this build to `includeBuild`. Publish artefacts later, if they're needed at all. The demo stays here.

## Decided

16 November 2026, slice 0:

- **Name.** The framework lives in `amorphic-systems/`, named after the repository it will move to. Packages are `dev.amorphic.<concept>`. Only `dev.amorphic.demo` belongs to the demo, so the rest of the namespace is free.
- **Tooling moves now.** The inventory and governor move into `amorphic-systems/` in slice 0, both the cores and the services (`inventory-core`, `inventory-service`, `governor-core`, `governor-service`), as a straight relocation with no code change.
- **Dependency rule.** A small Gradle check in the root build fails if any framework project depends on a demo project. A text check for demo words comes later; ArchUnit once there is more code.
- **Governor readers.** Tag `mlp/102` and add one README line pointing to it. The article stays as it is for now.

Found while checking the move: none of the four projects depends on a demo project. `governor-core` mentions pricing-calc and stage files only in comments (`Tables.java`, `Proposal.java`); the rest mention neither. The demo's files (catalogue, rules, address table) reach the services as configuration, not code. `governor-core`'s version comparison parses address strings by hand, which slice 1 replaces.

16 November 2026, slice 1:

- **Grammar.** An own grammar to spec 01, with PURL read and written as one form of it. No purl library: PURL argues for the concept but is aimed elsewhere (versions are opaque, ranges live in the separate `vers:` spec, and there is no narrowing).
- **Versions.** A version is a scheme value. One named scheme for now (dotted numbers), used for both versions and ranges, so more can be added without changing `Address`.
- **Manifestation.** It gets its own address, pointing to the logical address it realises and to the host it runs in, which keeps "it is a" apart from "it is the". So the host (the app) needs an address too. Slice 1 only names these; slice 3 records what ran.
- **Best match.** The highest version that satisfies the range, with qualifiers matching exactly.
- **Module.** `amorphic-systems/addressing`, package `dev.amorphic.addressing`.

23 November 2026, slice 2:

- **Order.** The envelope comes before topology (discussion item 5).
- **Envelope.** JSON, with addresses as canonical text.
- **Schemas.** Addressed assets, kept as files listed in the catalogue for now. A registry such as Apicurio can be a store behind the same addresses later; it isn't a must-have.
- **On the wire.** The Java service speaks the envelope natively; the Python service is reached through an adapter and is unchanged (discussion item 1). The adapter path records timings.
- **Envelope shape (spec 02).** A header (id, purpose) plus named aspects, each with its own schema, as in the notes. The purpose is the envelope's own specification; the primary aspect's schema names the operation, and the address passed to `invoke` names the capability.
- **Timings.** Kept by the binding and handed to evidence. A telemetry aspect is for later.
- **Java images.** Built from the core at the tag and the service shell from the current tree. The version names the core's behaviour (the rounding); the shell is how it is reached. A later version of the story will revisit this (see "Future stories").

23 November 2026, slice 3:

- **Topology records** live in a simple append-only file (JSON lines), so a record that is meant to be fixed outlives the process (discussion item 3).
- **Topology identity and address.** The id is a hash of the topology's content, without the table generation (that goes in the call record, 24 November); the topology is addressed like anything else, with the hash as a qualifier (`pkg:topology/pricing-calc?hash=…`). The hash as a second version scheme is noted for later.
- **Declared instances.** The system allocates an identity when it declares an instance (`instances.yaml`), ahead of it appearing; `./demo` allocates nothing. Appearing undeclared is allowed only where the catalogue's `accept-undeclared` says so, and is recorded as undeclared.
- **Handshake.** Each service reports itself on `GET /meta` (identity, and `realises` from its own code). The app checks every remote role when a table is applied and refuses a mismatch; envelope replies also carry an `instance` aspect, so each call records who actually answered.
- **Instances in text.** A small JSON object (`identity`, `realises` as a canonical address, `host` as the host's identity), not a new address syntax, since PURL has nowhere for "realises" or "host" (discussion item 7).

24 November 2026, slice 4:

- **Composition depth.** One step doesn't show that composition is real (discussion item 2). The app gains an account report as a second outcome beside `/quote`, in the same app and on the same pricing services and stages: load an account's positions, convert each to USD, and sum them. That gives two capabilities in one plan, a fan-out, and causation from one request down to every call it made.
- **Positions are local only.** `pkg:amorphic/positions@1.0` is a local handler in the app reading `accounts.yaml`: no service, stage files or handshake.
- **Outcomes have their own kind.** `pkg:outcome/<name>@<version>`, apart from the capabilities that serve them; a plan's topology is named after its outcome.
- **The sum is a capability.** `pkg:amorphic/sum@1.0`, bound local, so every step of a plan is an addressed `invoke`; the composer computes nothing itself.
- **Routing once per plan.** The canary's choice of champion is made once when a plan starts, so every step of one report goes the same way and the report has one topology.
- **A shadow result for the outcome.** Where a step has a shadow, the composer also finishes the plan on the shadow's answers and records the result (never returned), so stage 1 can say what the account would have been valued at.
- **Evidence is counted per pair of instances** (decided while building, kept by Stephen, 30 November 2026). A comparison is keyed by the two instances compared, not by topology, so a quote and a report on the same instances count together and a report can't hold back the gate. Each comparison names its latest topology. This changes slice 3's keying.
- **The primary aspect, not a payload** (Stephen, 1 December 2026). The aspect that carries what an envelope is for (what is asked, or the result or error) is the primary aspect, named `primary` on the wire (`Envelope.PRIMARY_ASPECT`, `primary()`). "Payload" suggested one typed body with everything else as wrapping, which is the shape spec 02 moves away from: every aspect is a peer, and one of them is primary. This changes slice 2's wire form; spec 02 says the same.

1 December 2026, slice 5, with Stephen:

- **The whole catalogue, for now.** One read returns all of it, with its version. The lookups that would replace it are listed in spec 05, section 7, and moving to them is raised at every wrap-up until it's done. *Done 4 December 2026: spec 05, pass 2.*
- **Copies and change events, built thin.** Readers keep a copy and read again only on start, on a change event, or when a lease renewal shows a new version. If the catalogue can't be reached they carry on with a stale copy, and the inventory says so.
- **Append only, enforced.** The catalogue only grows; withdrawing is the logical delete. The current content is the catalogue as of now, and history is the catalogue as of earlier times. An edit that removes an address is refused and the previous version kept.
- **Tooling services read the catalogue through the app**, so all three agree on the version and they still only need the app's URL.
- **The tour stays as it is.** The demo is reworked after Thursday's demo (reminder set for Friday 4 December).

2 December 2026, slice 6, with Stephen:

- **Code now, words Friday.** Thursday's demo runs on `main` as it is. The inventory and governor half is built on a branch and merged after Thursday; `guide.md`, the tour narration and the MLP plan follow on Friday with the demo cleanup.

8 December 2026, story 1:

- **The story is told from the side of the person in charge.** They have taken over an app whose pricing runs in a separate Python service (built for reuse) and want one Java app: less to run, fewer calls, less time and CPU. No customer may get a wrong price, that has to be evidenced, and there is no big-bang release.
- **Folding in earns its way like any other move.** Fold-in is no longer one step. The app is redeployed with the module inside as a local shadow of the Java service (stage 4a, `shadow-in-process`, the only rebuild), then the module serves as a canary (4b, 10% then 50%), becomes the champion with the service checking it (4c), and the service is retired (4, `retire-service`). New situations `in-process-shadow` and `service-shadow`; `RuleTable.NEEDS_REBUILD` names the proposals that need a redeploy.
- **Every decision is recorded.** An approval (who, rule, why, evidence, result) or a table applied by hand (who, source) is appended to a JSON-lines decision log (`DecisionLog`, `.run/records/decisions.jsonl`), read with `GET /decisions` and `./demo decisions`. Who decided comes from `?by=` on approve and the `X-Decided-By` header on a hand-applied table; `./demo` sends `DEMO_APPROVER` (the tour says "you").

9 December 2026, story 2:

- **What makes a planner's recipe better: fewer calls.** The account report's hand-written recipe converts each holding with its own call (one per holding not in the report's currency). A batch converter, `pkg:amorphic/batch-convert@1.0?lang=java`, converts a list in one call, each amount rounded on its own (so totals can't change) and same-currency amounts passed through. It is in-process in the app and needs pricing-calc-core, so it runs only once the module is inside (stage 4a on). With contracts for positions, batch-convert and sum, the planner plans `account-value` (`problems.yaml`) as positions, batch-convert, sum: 3 calls for any account. Before the fold-in, it answers no plan, naming batch-convert as what would help. The planner can't fan out, so the batch is also what lets it reach the goal in a straight line.
- **The cost is evidence.** Each run records its calls and how long its steps took (`Run.calls()`, `Run.took`). Where a recipe runs beside the served one, `/evidence` `outcomes[].cost` gives the average calls and milliseconds of each, over the runs where both answered; the governor's publishing proposal names the calls. A new hold, `recipe-costlier`, keeps in shadow a recipe that makes more calls on average, however well it matches. Calls are the measure. Time is recorded but not compared: in-process calls cost microseconds, and the recipe beside runs in the background after the served one has answered, so its time isn't like for like.
- **A pension fund account.** `A-2002` holds 20 positions, 17 not in dollars, so the published recipe makes 19 calls to value it in USD and the planner's 3.
- **The report names no step.** `AccountController` read the hand-written recipe's `convert` step, so publishing any other recipe broke it (found walking story 2). It now lists the positions from the step whose output holds them, and each value from the last step before the total that gives one amount per position.
- **The tour's third act.** Story 2 is act 3 of `./demo tour`, from story 1's end: a checked stream of account reports joins the quotes, the planner plans, and the governor proposes shadow then publish.

9 December 2026, versions name the behaviour (future story 2, done):

- **Python and Java share the behaviour's numbers.** Python is `pricing-calc@1.0?lang=python`. The first Java build, the one with the rounding bug, is `@1.0?lang=java`, so stage 1 shows two implementations of 1.0 disagreeing. The fix is Java `@1.1`, and the workshop's planned version is `@1.2`. Instances, stage tables, the catalogue and workshop, image tags and tests all moved. The decisions above keep the numbers they were written with: their 2.0 is today's Java 1.0, and 2.1 is 1.1.
- **New tags, old ones kept.** `pricing-calc-java/v1.0` is the core as first built (HALF_UP, with no regression test or half-penny golden case), numbered 1.0. It is on no branch. `pricing-calc-java/v1.1` is the fix. `v2.0` and `v2.1` stay for the Governor article (`mlp/102`).
- **Still open:** how Python shows it implements 1.1 too. Answered in principle by future story 7: a build earns each specification version it realises, from evidence.

## What became of the open items

Checked against the code on 22 December 2026. The items themselves are below, as they were written, because other documents refer to them by number.

| Item | Now |
|---|---|
| Discussion 1 to 6 | Settled at the time (see "Decided") |
| Discussion 7 and 8: how an address is written, and its realm | Open. Instance addresses were built within the `pkg:` form |
| Discussion 9: a service's URL is written twice | Open. The address table and the catalogue still both hold it |
| Discussion 10: the catalogue knows the end of act 1 | Open. Java 1.0 is still marked withdrawn before the story starts |
| Story 1: the adapter costs, so go native | Not started. The timings it needs are recorded |
| Story 2: versions name the behaviour | Done, 9 December 2026 |
| Story 3: declared before it appears | Partly. Instances are declared ahead and answer `/meta`; they don't register themselves |
| Story 4: a gate that checks coverage | Not started |
| Story 5: the redeploy as a goal | Not started |
| Story 6: a decision record that would stand up to an audit | Partly. Every demo records decisions in one shape; nobody proves who they are, and the records aren't chained |
| Story 7: a build earns the versions it realises | Partly. The forced change demo keeps evidence for each build (`:builds`); the pricing demo still declares what an instance realises |
| Story 8: see the topology as a graph | Done: `./pricing-demo picture`, and the pipeline demo's `touches` and `without` |
| Story 9: work planned back from objectives | Parked, with a draft plan |

## For discussion

1. **Envelope on the wire.** Should the Java service speak the envelope natively while Python goes through an adapter? Or should both go through adapters at first, so slice 2 changes only the app? *Settled for slice 2: see Decided.*
2. **Composition depth.** Is one step enough to show the composer exists, or does the skeleton need two (for example, quote = convert, then add a fee) to show that composition is real? *Settled for slice 4: see Decided.*
3. **Where topology records live.** In memory and logs only, like evidence today, or in a simple append-only file? *Settled for slice 3: see Decided.*
4. **Address grammar.** Should the address parse with purl-spec, or with an own grammar to spec 01 that reads PURL as one form? (Shared grammar, not shared standard.) *Settled for slice 1: see Decided.*
5. **Slice order.** Should topology come before the envelope, since evidence is already most of the way to a topology record? *Settled: envelope first.*
6. **Module names.** One project per concept inside `amorphic-systems/`: what is each one called? *Settled for slice 1: see Decided.*
7. **PURL is one form, not the grammar.** PURL got slice 1 going, but it will get in the way. Its type slot is a short word, not an alias for a spec. It has `@` and nothing else for versions, so it can't declare a scheme. It has nowhere to put an instance's "realises" or "host". And it is flat, so it can't hold a composition. Today only `Address` reads or writes the `pkg:` text; the code uses `Address` objects everywhere else, but the data files (stage files, catalogue, rules) all hold `pkg:` strings. So the cost of changing the form grows with the data. *Due when kind-as-alias or instance addresses land.*
8. **The address carries its realm.** In `pkg:amorphic/greeter`, `pkg` is a realm (PURL's) and `amorphic` is a type in it. Today `Address` treats `pkg:` as fixed punctuation, so the realm can't be seen. Making it explicit fits "a catalogue defines its aliases": the realm says whose aliases the kind is looked up in, and a hierarchy is a chain of those lookups that ends at the root kind. Examples: `pkg.amorphic/greeter@1.0` (today, made explicit), `pkg.maven/org.foo/bar@2.1` (an ordinary PURL), `amorphic.service/greeter@1.0` (our own realm). In code, `Address` gains a `realm()` or a kind path, and its callers keep asking for `kind()`.
9. **The URL is written twice.** A remote binding in the address table carries its URL (`binding: { type: remote, url: http://java-pricing:8080 }`), and the catalogue's `placement` for the same version carries it too. In practice the table wins for routing and the catalogue says where a version may run, but nothing says which is in charge. Should the table say only `remote` and take the URL from the catalogue's placement? This touches every stage file and the governor's byte-for-byte rendering (`Tables.render`), so it waits. The governor already takes a new shadow's URL from the catalogue's placement (`RuleGovernor`, `shadow-newest`), so the table only repeats it. Raised walking story 1, 8 December 2026.
10. **The catalogue knows the end of act 1 before it starts.** `catalogue.yaml` has 2.0 withdrawn and 2.1 catalogued from the first change the demo reads, so at stage 0 the catalogue already says the bug was caught. The tour says "2.0 is marked withdrawn", but nothing happens then; the withdrawal (the key human call in act 1) is not in `./demo decisions`, and "stage 1 stays manual" only holds because 2.0 is already withdrawn. Truer: start with 1.0 and 2.0 only, so the governor proposes shadowing 2.0 from stage 0; after the catch, a human appends the withdrawal and 2.1 to the live catalogue, recorded as a decision with who made it. Costs: catalogue version numbers in captured runs, tests that count changes, and the tour and guide's act 1. After the walk. Raised walking story 1, 8 December 2026.

## Future stories

Stories the framework should be able to tell later. Nothing here is in a slice yet.

1. **The adapter costs, so go native.** The adapter path records its timings (slice 2). The system notices what the adapter costs and proposes rewriting the service to speak the envelope natively. The build proves the rewrite gives the same answers (golden vectors) and is faster, and, if feasible, estimates the saving in total cost of ownership.
2. **Versions name the behaviour spec, not the code.** A version should name the specification of how the capability behaves, not a release of one implementation. Retold that way: Python implements pricing-calc 1.0, and the first Java implementation is also 1.0. The rounding mismatch causes a spec update, 1.1 (round HALF_EVEN), with new tests, and Java 1.1 follows. The API contract stays stable; only the behaviour spec changes. Python can then prove it implements 1.1 too. The open question is how it shows that: claim a range (`1.*`), or point to evidence, the commit that adds the tests (the evidence producer) and the passing run, which is what proves it implements 1.1. Evidence is the leaning. This changes the demo's addresses and story, so it is a new version of the story, not a slice. *Agreed 8 December 2026: Python and Java both start at 1.0 and the fix is 1.1. Done as a fuller clean-up once story 2 works, since moving every address, tag, image and captured run is a big change.* *Done 9 December 2026. The open question, how Python proves 1.1, is taken up by future story 7.*
3. **Declared before it appears, then governed through its life.** A concept is registered with its ownership and governance (for example `/stephen/data/table/employees`), a specification version is attached to it (inputs, outputs and behaviour), and manifestations are then created against it in a particular place, with a particular technology, language and version. Identity is allocated ahead of appearing; appearing first and registering after is allowed where the namespace is configured to accept it. Each service reports its metadata on its own endpoint (not `/health`) and registers itself in the inventory as it starts. Everything follows one lifecycle state machine, including unmanaged and not deployed, and can report its state. Slice 3 has the thin start: `instances.yaml`, `accept-undeclared` and `/meta`. Links to the realm (discussion item 8).
4. **The gate checks coverage, not just a count.** Today a gate is consecutive matching calls on the weakest comparison, which says nothing about which inputs were seen: a bug on a rare currency pair could pass 1000 matches unseen. A validation specification would say which test cases must be covered (each pair, the known edge cases), and each call would be fingerprinted against those cases, so a gate passes only when every case has been seen and matched. Raised walking story 1, 8 December 2026; counts are fine for now.
5. **The redeploy is a goal, planned like any other.** Today `NeedsRebuild` hands over to `./demo`, which can redeploy only when the proposal matches a stage file (`cmd_approve`). Instead, "the app, built with pricing-calc-core inside, is running and answering" becomes a goal the planner reaches (goal-oriented action planning; the planner is already A* over actions with contracts), and the way there is a catalogued recipe: build the app's image, start it, wait on `/health` and `/meta`, apply the table. That recipe mostly exists already, as `cmd_stage`'s rebuild; it needs to be parameterised by the build (which modules go inside) rather than by stage. It is the planner plan's "a plan may be to build a topology" (`docs/history/planner-plan.md`, "Plans and topologies"), proposed by the governor and approved by a human, and it pairs with routing between app versions (`docs/story.md`, stage 4a). Raised walking story 1, 8 December 2026.
6. **A decision record that would stand up to an audit.** The decision log (`DecisionLog`, `./demo decisions`) is honest for a demo, with three known limits. Who decided is whatever the caller says (`?by=`, `X-Decided-By`, `amorphic.deploy.by`): real accountability needs authenticated identity. A change is applied first and recorded second, so a failed write leaves a move unrecorded: an audit log writes the intent, then the outcome. And the file is append-only by convention only: chaining each decision to the hash of the one before, as topologies and plans are content-addressed, would make an edit visible (or the decisions could be a log like the catalogue, which refuses edits). Raised walking story 1, 8 December 2026.
7. **A build earns the specification versions it realises.** A version is a specification, the logical definition of how a capability behaves, with its contract and golden cases. A build is one physical manifestation of it. Python 1.0.123, for example, is the original 1.0.0 with patched external libraries. There can be many builds of one specification, and one build can realise several. Python 1.0.123 realises 1.0, and also 1.1, because it always rounded half to even and 1.1 only made that definition stricter.

   Today an instance declares what it realises (`instances.yaml`), and the handshake checks the declaration. The story inverts this: a build *evidences* each specification version it realises, and the claim becomes a conclusion from evidence rather than a label.

   - **Specification versions** stay in the catalogue. The planner and contracts work only at this level, and never see builds.
   - **Builds** are artefacts identified by their hash (spec 01's `Instance` for an artefact). A build's own number (`1.0.123`) is a label, not a version. Kept out of the `Version` scheme, it can't be read or sorted as specification 1.0.
   - **`realises` becomes a link with evidence.** Each link names the build, the specification version and the evidence for it:
     - **Conformance:** a recorded run of that version's golden cases against that build. For 1.1 this includes the half-penny case 1.1 added.
     - **Behaviour:** live answers compared with a build already shown to realise that version, as shadowing does today. This only backs up conformance, because matching an incumbent isn't proof.
   - **Patches earn their place again.** A patched build is a new artefact. It inherits no evidence, so it shows again which versions it realises. This is the forced-change case: a dependency patch earns its place quickly, but it still earns it.
   - **Routing follows evidence.** A request for `pricing-calc@1.*` can be served by any build with evidence for 1.1, with no relabelling. The inventory and evidence answer which builds realise a version now, and the governor connects that to what the planner and catalogue ask for.
   - **Withdrawal splits in two.** A specification version can be withdrawn (every build loses it), or one build's claim to a version can be (that build only). Today they are the same thing.

   In the framework this needs a record of builds (hash plus label), `realises` links that carry their evidence (which run, against which test set), and a handshake that checks the link has evidence, not just a declaration. It settles the question left from future story 2 in favour of evidence over claiming a range. *Written 9 December 2026, from a discussion after the renumbering. Not in a slice.*
8. **See the topology as a graph.** Consider loading the recorded topologies into a [NetworkX](https://networkx.org) graph, so they can be drawn and asked questions. Callers, steps and instances would be the nodes, and "called" and "answered by" the edges. *Noted 18 December 2026, to consider. Not in a slice.* A draft plan is in [topology-picture-plan.md](topology-picture-plan.md): draw the shapes first, and bring NetworkX in only for questions.

   - **What it could show:** the shape a run really had; two topologies side by side, with what changed between them (a step folded in, a service retired); and the plan beside the topology, the intended shape against the one that ran.
   - **What it could answer:** which outcomes an instance is part of, so what a defect or a retirement would touch (spec 03, section 8).
   - **Where it would sit:** NetworkX is Python, so it would be a separate tool that only reads what is already written (`topology.jsonl` and the catalogue), and the framework would not depend on it.
   - **To settle first:** a topology lists its caller and roles but not which step feeds which. That order is in the recipe (`Recipe.feeds()`), so drawing a run as a flow needs both. NetworkX is also stronger on graph questions than on pictures, so the drawing may want another tool, such as Graphviz or a page in the browser.
9. **The next demo: work planned back from objectives.** A draft plan is in [objectives-demo-plan.md](../objectives-demo-plan.md); nothing is built. The user's idea, 20 December 2026: a broader data processing demo that shows MRP II (article 12 of the series) and lets a person watch progress towards objectives, with a simple UI if possible. It would take up what `docs/series-comparison.md` lists as missing there: the value of what an outcome unlocks, the latest safe time to start, and batching of demands. Value is also what would set priorities when there isn't time for everything, which the forced change demo leaves out.

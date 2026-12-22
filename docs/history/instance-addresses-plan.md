# Instance addresses

**Status: all four slices built, 20 December 2026** (the app's catalogue entry waits, slice 3). The destination was decided on 20 December 2026 and parked for a week ([topology-picture-plan.md](topology-picture-plan.md), "Parked: one way to name things"). The user took it up again the same evening.

## Intention

Every physical thing is named by an address, everywhere, in place of the plain name it has today. Then a logical thing (what the catalogue says exists) and a physical thing (what is running) are written the same way, read by the same code, and can be told apart by their kind.

| | Today | As an address |
|---|---|---|
| A service | `java-pricing-v1.1` | `pkg:instance/java-pricing-v1.1` |
| A part inside the app | `demo-app-foldin/pricing-calc` | `pkg:instance/pricing-calc-1.1?host=demo-app-foldin` |
| The app | `demo-app-foldin` | `pkg:instance/demo-app-foldin` |

## Decided

Decided by the user, 20 December 2026:

1. **Old records are read both ways.** Nothing already recorded is rewritten, which matters most for the agent demo's records and their history of approvals. Readers take a plain name and an address and treat them as the same thing. A plain `java-pricing-v1.1` is read as `pkg:instance/java-pricing-v1.1`, and an old part `demo-app-foldin/pricing-calc` as `pkg:instance/pricing-calc?host=demo-app-foldin`. A shape recorded before keeps the hash it was recorded with: it is never worked out again.
2. **One level of parts, for now.** A host must be an instance with no host. A part inside a part is refused, with a message that says so, until a real case needs one.
3. **The framework and the pricing demo first.** The Python pricing service changes with them. The agent demo's prompt instances follow as a slice of their own, and their recordings keep their file names.

And from the parked notes:

- **No change to what an address may contain.** `instance` is a kind of its own (`pkg:instance/...`), so a lookup in the catalogue never finds a running thing by mistake. The catalogue refuses an entry of that kind.
- **A part's name gains its version** (`pricing-calc-1.1`), so two versions of a part inside the same app are two names.
- **The app gets a catalogue entry** (`pkg:amorphic/demo-app@0.1?lang=java`), so everything an instance realises is catalogued.
- **What travels changes,** so the wire form is a new version, `pkg:schema/instance@1.1`: `{ "address", "realises" }`, the host being in the address. Readers still take 1.0.

## Suggested

1. **One place that reads both forms:** `Instance.name(text)` in `:addressing`, and `InstanceRef.read` for the wire. Everything else asks them, so "both ways" is written once.
2. **`instances.yaml` says `address:`** in place of `identity:`, and `AMORPHIC_INSTANCE` carries the address. The reader still takes `identity:`.
3. **The handshake's messages name addresses,** for example "routed to `pricing-calc@1.1`, but `http://java-pricing:8080` is `pkg:instance/java-pricing-v1.0`".

## Slices

| | What | Done when |
|---|---|---|
| 1 | **Addressing.** `Instance.address()` and `Instance.name(text)` (both forms), the one-level rule, `Instance.partName` (a part's name with its version, used by the demos in their own slices). The catalogue refuses `pkg:instance/`. Spec 01 | Framework tests (a greeter) read old and new names as the same instance |
| 2 | **What travels and what is recorded.** `pkg:schema/instance@1.1`, `/meta`, the handshake, `Instances`, `MetaCheck`, topologies and call records. Specs 02 and 03 | A recorded shape names addresses; an old `topology.jsonl` still reads |
| 3 | **The pricing demo.** `instances.yaml`, `compose.yaml`, the Python service, the app's parts and its catalogue entry, `picture.py`, and the guides with output captured again | The tour runs, and `./demo picture` draws both the kept tour and a new run |
| 4 | **The agent demo.** Its prompt instances as addresses, its records read both ways, its recordings keeping their file names | Its tests pass and its existing records still read |

## Out of scope

- Rewriting any record already made.
- Parts inside parts.
- The pipeline, capacity and forced change demos, which name no instances this way.

## Progress

| Slice | State |
|---|---|
| 1 | Built 20 December 2026. `Instance.address()` names an instance `pkg:instance/<name>`, a part `pkg:instance/<part>?host=<host's name>` (a part given a plain name and its host beside it gets the host in its address). `Instance.name(text)` reads either form into the address, and `Instance.same` compares two names written either way. An instance is checked when it is made: its identity must read as a name, a part's host has no host, and an identity that names a host must name the one it runs in. `Instance.partName(realises)` gives `greeter-1.0.1`. The catalogue refuses an entry of kind `instance` (`Aspects.Sort.of`). Nothing records or sends addresses yet, so no demo's output changes; the whole build passes, so every demo's names already read. Tests: `InstanceTest` (a greeter at a front desk), `CatalogueInstanceTest`. Spec 01, section 8. |
| 2 | Built 20 December 2026. `InstanceRef` writes `pkg:schema/instance@1.1`, `{address, realises}`, and reads 1.0 too; two refs are equal when their addresses and what they realise are, however each was written, and `identity()` stays the name as given (so the agent demo's recordings and eval runs, keyed by plain names, are untouched until slice 4). Every `/meta` answers 1.1, the Python service included (`AMORPHIC_INSTANCE` may be plain or an address). `Instances` takes `address:` or `identity:` and finds a declaration by a name written either way. `HttpMetaProbe` reads either. The handshake's refusals name addresses. `TopologyLog` keeps the address a shape was recorded with when it reads it back, since an old shape read into the newer form would hash differently. New shapes hash differently from before, because what they hold changed. The pricing app keys its evidence by address (`Outcomes`). `picture.py` reads either form. Tests: `InstanceRefTest` (the form written before reads as the same instance), `TopologyTest` (a shape recorded before keeps its address and its calls), `HandshakeTest` (`address:` and `identity:` both declare, saying both is refused), the handshake and the services' `/meta` tests, the Python `/meta` tests, and a picture test. Spec 03, section 5. |
| 3 | Built 20 December 2026, except the app's catalogue entry (below). `instances.yaml` declares every instance by `address:`, `compose.yaml` passes each its address as `AMORPHIC_INSTANCE`, and `./demo` waits for `/meta` to report it (`.address`, or `.identity` from an image built before). The app's own default is `pkg:instance/demo-app-dev`. A host named by its address names its parts by theirs (`Instance.part`), and the pricing app's parts carry their versions (`Instance.partName`): `pkg:instance/pricing-calc-1.1?host=demo-app-foldin`, `positions-1.0`, `sum-1.0`, `batch-convert-1.0`. A host with a plain name still gives `<host>/<part>`, so the other demos record what they always did. A fresh tour (`--no-pause`) passed with every instance in `topology.jsonl` an address and none written the old way; `./demo picture` draws it and the kept tour. The guide and README show the new names, and their dated captured runs say how they were written then. **Not done: the app's catalogue entry.** A capability's `about.kind` is `capability` or `tooling` (root schema `catalogue-capability-about@1.0`), and the app is neither: it hosts them. A new kind changes that schema, which a definition in major 1 may not do (it must keep each aspect's schema), so it waits. **Decided by the user, 20 December 2026: leave it for now,** and add a kind for a host when lenses make a new major possible. |
| 4 | Built 20 December 2026. `agent-demo-env/instances.yaml` declares each prompt by `address:` (`pkg:instance/classify-1.0-3020b1ea5465`); a prompt runs on a model, outside the app, so it has no host. Its recording keeps its file name, the name without its kind (`recordings/classify-1.0-3020b1ea5465.jsonl`), and `record.py` is unchanged. The app is `pkg:instance/agent-app`, so its code steps are `pkg:instance/policy-1.3?host=agent-app`. What is kept reads both ways: `EvalRun.who` reads a plain name as an instance's address (and a part's `host/part` too), and leaves a plan's address or the words naming a recipe not yet tried as they are; an eval run, the instances beside it, the log's latest run and a live ticket's sides all go through it, so a run kept before is the same run, and is not kept again. Checked over a copy of the user's own records, with the app from `main` beside it on a copy of its own: the same answers once names are read alike, and neither kept a run the other didn't. A fresh tour runs. |

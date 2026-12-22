# The pricing demo in detail

**You don't need this page to follow the demo.** It is the reference: every command, endpoint and setting, with output from real runs. New here? Read the [short page](README.md) and run the tour, then follow the [step-by-step guide](../docs/guide.md) if you want to do it by hand.

Each captured run is kept as it was on its date. The governor's reasons (the `why:` lines) were put into plainer words on 22 December 2026, so runs from before then show the old ones.

Everything runs from this directory with one command, `./demo`. A step is a different address table plus a different set of running containers. The app's code is the same in every step. For the narrative, see [../docs/story.md](../docs/story.md).

The outputs below were captured from a real run on 2026-11-06. Request IDs, timestamps and the exact counts change on every run, because the traffic is random.

## Prerequisites

- Docker with Compose v2, `curl`, `jq`.
- The git tags `pricing-calc-java/v1.0` and `pricing-calc-java/v1.1`. `./demo` builds each Java image with the core (the rounding) from its tag and the service shell from the current commit (`REBUILD=1` forces a rebuild), so the working tree never has to change to replay the bug.

## Rates and edge cases

| Pair | Rate |
|---|---|
| GBP→USD | 1.25 |
| EUR→USD | 1.05 |
| GBP→EUR | 1.19 |

Some amounts convert to exactly half a penny, for example 10.02 GBP → 12.525 USD. When the digit before the 5 is even, HALF_EVEN (Python) rounds down to 12.52, while HALF_UP (Java 1.0) rounds up to 12.53. `traffic/edge-inputs.txt` lists such inputs, and `./demo traffic` mixes them in (20% by default). Random amounts hit the case too: about 1 in 8 GBP→USD amounts does.

## Commands

| Command | What it does |
|---|---|
| `./demo tour [--no-pause]` | Stories 1 and 2 in about ten minutes, narrated in plain words, under a steady stream of checked quotes. You have taken charge of an app whose pricing is a Python service. Act 1: Java 1.0's bug is caught in shadow, then the governor proposes each move until Java serves alone and Python is retired. Act 2: the module comes inside the app the same way (redeploy as a local shadow, canary, serving, retire the service). Act 3 (story 2): the planner plans the account report in 3 calls instead of one per holding, and the governor shadows the recipe beside the published one (checked account reports join the quotes), then publishes it. You approve each proposal with Enter (`--no-pause` approves them all), and it ends with the decisions recorded. The full output goes to `.run/tour.log`. |
| `./demo step <id> [--weight N]` | Bring up a step of the story: start the services it routes to and wait for their `/health` and for `/meta` to report the identity they were deployed with, print the address-table change, switch the app's routing **without a restart**, then stop services the new routing no longer uses. Only folding core in (steps 4a to 4) or out rebuilds the app. Every applied table starts a new evidence generation. |
| `./demo apply <file>` | Push any address table to the running app. Routing only: it doesn't start or stop containers. A table the app can't honour is rejected and the current routing stays live. |
| `./demo diff <from> <to>` | Show what the governor changes between two steps. |
| `./demo quote <amount> [from] [to]` | One `/quote` call. |
| `./demo report [account] [currency]` | Value an account (default `A-1001` in USD) by whichever recipe is published: the hand-written one converts each holding, the planner's batch-converts them (see [Outcomes and the account report](#outcomes-and-the-account-report)). |
| `./demo traffic [--requests N] [--edge-share PCT]` | Steady load (default 1200 requests). |
| `./demo evidence` | The `/evidence` summary. |
| `./demo inventory [--json]` | Observe the system now: routing, `/health` of each address, readiness and the catalogue (see [Inventory](#inventory)). |
| `./demo plan <problem>` | Ask the planner for a plan for a problem in `problems.yaml`, and add the recipe it makes to the workshop (see [The catalogue](#the-catalogue)). |
| `./demo widen <outcome@v> <step>` | Widen a workshop recipe by hand (the governor proposes this itself once nothing else needs moving). |
| `./demo propose` | Ask the governor for the next address table, with the rule and evidence behind it (see [Governor](#governor)). |
| `./demo approve [id]` | A human approves a proposal: start what it needs, then apply it live (or redeploy the app, when the proposal brings the module in-process). Who approved is recorded (`DEMO_APPROVER`, default your login name). |
| `./demo picture [--list]` | Draw the shapes the system really had, from the run's records (`.run/records/topology.jsonl` and `decisions.jsonl`): one picture for each change to the routing, with who answered and what share, what changed and who decided; then the account report, each recipe drawn as its steps with the calls a report took. Writes `.run/picture.html` and opens it. Before any run it draws the tour kept in `pictures/` (`scripts/picture.py`, plain Python; `docs/history/topology-picture-plan.md`). |
| `./demo decisions` | Every decision recorded so far: each approval (who, the rule, why, the evidence, the result) and each table applied by hand. |
| `./demo tooling <local\|remote> [catalogue\|inventory\|governor]` | Move the tooling in-process or to its own services; with no name, all three (see [Where the tooling runs](#where-the-tooling-runs)). Only a human does this. Step changes keep the tooling where it is. |
| `./demo gate [N]` | The governor's gate. It passes only with ≥ N consecutive matches (default 1000) and 0 mismatches. |
| `./demo status` / `logs` / `down` | Show the active step, follow logs, or stop everything. |

## Walkthrough

### Step 0: Baseline

```bash
./demo step 0
./demo quote 10.02
```

```json
{
  "amount": "12.52",
  "currency": "USD",
  "servedBy": "pkg:amorphic/pricing-calc@1.0?lang=python",
  "binding": "remote",
  "outcome": "pkg:outcome/quote@1.0",
  "requestId": "b8c63e85-90b2-4db6-b83d-08158df8b12b"
}
```

### Step 1: Shadow

```bash
./demo step 1
./demo traffic
./demo gate
```

```text
Comparisons since last reset (need >= 1000 consecutive matches, 0 mismatches):
  pkg:amorphic/pricing-calc@1.0?lang=python  vs  pkg:amorphic/pricing-calc@1.0?lang=java
    total 1200  matches 860  mismatches 340  consecutive 1
GATE FAIL
  last mismatch: 732.98 GBP->USD  served 916.22  shadow 916.23  (request traffic-1793973261-1199)
```

Customers only ever got Python's answers. The caught input wasn't one of the hand-picked edge cases: 732.98 was an ordinary random amount (× 1.25 = 916.225). The evidence log line for that call (`./demo logs app`):

```json
{"timestamp":"2026-11-06T13:54:43.135433423Z","requestId":"traffic-1793973261-1199","input":{"amount":"732.98","from":"GBP","to":"USD"},"address_served":"pkg:amorphic/pricing-calc@1.0?lang=python","binding_served":"remote","role_served":"serve","address_shadow":"pkg:amorphic/pricing-calc@1.0?lang=java","served_value":"916.22","shadow_value":"916.23","match":false}
```

This input became `RoundingRegressionTest` in Java 1.1, and a new case in `golden/vectors.json`.

### Step 1b: Fix

```bash
./demo step 1b
./demo traffic
./demo gate
```

```diff
     shadow:
-      address: pkg:amorphic/pricing-calc@1.0?lang=java
+      address: pkg:amorphic/pricing-calc@1.1?lang=java
```

```text
  pkg:amorphic/pricing-calc@1.0?lang=python  vs  pkg:amorphic/pricing-calc@1.1?lang=java
    total 1200  matches 1200  mismatches 0  consecutive 1200
GATE PASS
```

### Step 2: Canary

At 10% only about one call in ten is served by Java and compared, so the gate runs with a lower bar there:

```bash
./demo step 2
./demo traffic --requests 1500
./demo gate 100
```

```text
  pkg:amorphic/pricing-calc@1.1?lang=java  vs  pkg:amorphic/pricing-calc@1.0?lang=python
    total 129  matches 129  mismatches 0  consecutive 129
GATE PASS
```

Then raise the weight and use the full bar:

```bash
./demo step 2 --weight 50
./demo traffic --requests 2500
./demo gate
```

```text
  pkg:amorphic/pricing-calc@1.1?lang=java  vs  pkg:amorphic/pricing-calc@1.0?lang=python
    total 1198  matches 1198  mismatches 0  consecutive 1198
GATE PASS
```

`./demo evidence` shows the split: Java served 1198 calls and Python served 1302.

### Step 3: Promote

```bash
./demo step 3
./demo traffic
./demo gate
```

```diff
     serve:
-      address: pkg:amorphic/pricing-calc@1.0?lang=python
-      binding: { type: remote, url: http://py-pricing:8000 }
-    canary:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }
-      weight: 50
+    shadow:
+      address: pkg:amorphic/pricing-calc@1.0?lang=python
+      binding: { type: remote, url: http://py-pricing:8000 }
```

```text
  pkg:amorphic/pricing-calc@1.1?lang=java  vs  pkg:amorphic/pricing-calc@1.0?lang=python
    total 1200  matches 1200  mismatches 0  consecutive 1200
GATE PASS
```

### Step 3b: Deprecate

```bash
./demo step 3b
./demo traffic --requests 200
./demo evidence
```

```json
{"served":[{"address":"pkg:amorphic/pricing-calc@1.1?lang=java","binding":"remote","total":200}],"comparisons":[]}
```

Only `app` and `java-pricing` are running. `./demo gate` reports that nothing is being compared, which is expected here.

### Steps 4a, 4b and 4c: the module comes inside

Folding in earns its way like any other move. Step 4a redeploys the app with pricing-calc-core inside, as a local shadow of the Java service (the only redeploy); 4b lets the module serve a share (`--weight 10`, then 50); 4c makes it the serving version, with the service checking it.

```bash
./demo step 4a
./demo traffic
./demo gate
```

```text
Rebuilding the app with pricing-calc-core folded in (a binding change can't add code to a running app)
Step 4a is up. Running: app java-pricing
  pkg:amorphic/pricing-calc@1.1?lang=java  vs  pkg:amorphic/pricing-calc@1.1?lang=java
    total 1200  matches 1200  mismatches 0  consecutive 1200
GATE PASS
```

The evidence's `instances` tell the two apart: `pkg:instance/java-pricing-v1.1` (the service) and `pkg:instance/pricing-calc-1.1?host=demo-app-foldin` (the module inside the app; before 20 December 2026 they were written `java-pricing-v1.1` and `demo-app-foldin/pricing-calc`). At 4b, `./demo gate 100` passed with 163 canary calls compared at 10%; at 4c, 1200 of 1200 (captured 2026-12-08).

### Step 4: the service is retired

```bash
./demo step 4
./demo quote 732.98
./demo evidence
```

```diff
-    shadow:
-      address: pkg:amorphic/pricing-calc@1.1?lang=java
-      binding: { type: remote, url: http://java-pricing:8080 }
```

```json
{"amount":"916.22","servedBy":"pkg:amorphic/pricing-calc@1.1?lang=java","binding":"local"}
```

```json
{"served":[{"address":"pkg:amorphic/pricing-calc@1.1?lang=java","binding":"local","total":202}],"comparisons":[]}
```

Only `app` (image `amorphic/demo-app:foldin`) is running. The app built without fold-in refuses the step 4 table (or 4a, 4b or 4c) at startup:

```text
APPLICATION FAILED TO START

Description:

address pkg:amorphic/pricing-calc@1.1?lang=java has a local binding, but pricing-calc-core is not in this build. Rebuild the app with -PfoldIn=true (./demo step 4 does this).
```

Going back works too: `./demo step 3b` after step 4 puts the remote binding back, rebuilding the app without core. Moves between 4a, 4b, 4c and 4 are live.

```bash
./demo down
```

## Switching without a restart

The app holds its routing behind one reference. A new address table is resolved and checked first, then swapped in, so requests never see a half-applied table. Each applied table is a new **generation**, and evidence restarts with it. A comparison that was still running under the old table when the switch happened carries the old generation, and is dropped instead of being counted against the new one.

In the run below (2026-11-09), the app container started once in step 0 and kept running through steps 1, 1b, 2 (10% and 50%), 3 and 3b: generations 2 to 7. The gate results matched the restart-per-step run above.

```text
Step 1:  Applied without restart: generation 2   ->  GATE FAIL (366 mismatches of 1200)
Step 1b: Applied without restart: generation 3   ->  GATE PASS (1200 of 1200)
Step 2:  Applied without restart: generation 4   ->  GATE PASS at 10% (156 Java-served, all matched)
Step 2:  Applied without restart: generation 5   ->  GATE PASS at 50% (1238 Java-served, all matched)
Step 3:  Applied without restart: generation 6   ->  GATE PASS (1200 of 1200)
Step 3b: Applied without restart: generation 7   ->  Python stopped, Java serves alone
```

The one step change that can't be made live is bringing the module in (step 4a; going to 4 straight from 3b is the same), because a running app can't load code it was built without. Asking the remote-only build for a local binding is rejected, and the current routing keeps serving:

```text
$ ./demo apply addresses/stage-4.yaml
The app rejected the table (HTTP 400):
  address pkg:amorphic/pricing-calc@1.1?lang=java has a local binding, but pricing-calc-core is not in this build. Rebuild the app with -PfoldIn=true (./demo step 4 does this).
Still live (generation 7): serve=pkg:amorphic/pricing-calc@1.1?lang=java (remote)
```

`./demo step 4` then says why it rebuilds:

```text
Rebuilding the app with pricing-calc-core folded in (a binding change can't add code to a running app)
```

### Admin endpoints

| Endpoint | What it does |
|---|---|
| `GET /admin/address-table` | The live table, its generation, when it was applied and where it came from. |
| `POST /admin/address-table` | Apply a YAML table (`Content-Type: application/yaml`, optional `X-Table-Source` header to name it). Returns the new generation, or 400 with the reason and the routing that stayed live. |
| `POST /evidence/reset` | Clear evidence without changing the table. |

There is no authentication on these; security is out of scope for the MLP.

## Inventory

`./demo inventory` asks the app what is actually running right now. It looks at three things every time you ask, and keeps nothing between asks:

1. **The live address table**: what each role (serve, shadow, canary) is supposed to be routed to.
2. **A `/health` check of every remote address in that table** (see below).
3. **`/evidence`**: how many calls have been served and compared under the current table.

It compares what it finds with **`catalogue.yaml`**, the hand-edited log of every version and where it may run, and reports **ready** or **not ready**, with the reasons.

The catalogue lists two kinds of entry. **Capabilities** do the business work and are routed by the address table: pricing-calc 1.0 in Python, and 1.0 (withdrawn) and 1.1 in Java. **Tooling** runs the system itself: the catalogue (this file), the inventory, and the governor. The address table can route the inventory and governor too (see [Where the tooling runs](#where-the-tooling-runs)), and then the inventory reports them like any routed address. With no entry they run in-process in the app, and the inventory says so. The catalogue is a file.

**Ready** means all three of these are true:

- every remote address in the table answers `/health`;
- the evidence belongs to the table that's live now (it didn't change mid-look);
- there are at least 100 evidence records (`amorphic.inventory.min-evidence`), enough to judge.

**Problems** are mismatches between the table and the catalogue, such as a withdrawn version still being routed. They are reported, not acted on, and they don't affect readiness. The [governor](#governor) reads both: it proposes nothing until the inventory is ready, and it replaces a withdrawn version first.

### What `/health` is for

Every service in the demo answers `GET /health` with `{"status":"ok"}`. It does no work; it only proves the service is running and can take requests. The address table says what *should* be running. `/health` tells the inventory what *is*, the way knocking on a door tells you more than reading the floor plan.

- **Answers with 200**: the service is **UP**, and the inventory records how long it took.
- **No answer, an error, or no answer within 2 seconds**: it is **DOWN**, with the reason.
- **A `local` binding**: nothing to knock on, because it runs inside the app. It is **IN PROCESS**, and up whenever the app is.

Two reasons for checking this way rather than asking Docker. First, it works the same whether the inventory runs inside the app or as its own service later. Second, it is safe: a `/health` call can only ask, while access to Docker would let a container control the whole machine. It also tests what matters. A container can be "running" while the service in it has crashed or is still starting, but `/health` only answers once requests can be served. `./demo step` uses the same check to wait for new services before routing to them.

### Captured output (2026-11-09)

Captured in phase 2, and three lines have changed since. The governor's tooling line read `PLANNED` until phase 3; it is shown below as it reads now. Since phase 4 the inventory and governor lines add "(no address-table entry, so the default)", and the catalogue is read from `/env/catalogue.yaml`.

Step 1, after 150 calls. Ready, and it flags Java 1.0 because the catalogue marks it withdrawn:

```text
Inventory: READY  (generation 2, table from stage-1.yaml)

Routing and health:
  serve    pkg:amorphic/pricing-calc@1.0?lang=python  remote  UP (1 ms)
  shadow   pkg:amorphic/pricing-calc@1.0?lang=java  remote  UP (1 ms)

Evidence: 150 calls served in generation 2 (ready needs 100)

Problems (reported, not acted on):
  - pkg:amorphic/pricing-calc@1.0?lang=java is routed as shadow but is withdrawn: Rounds HALF_UP; shadow caught it disagreeing with Python 1.0 in step 1. Replaced by 1.1.

Catalogue, capabilities:
  pkg:amorphic/pricing-calc@1.0?lang=python  routed as serve
  pkg:amorphic/pricing-calc@1.0?lang=java  WITHDRAWN, but still routed as shadow
  pkg:amorphic/pricing-calc@1.1?lang=java  not routed

Catalogue, tooling:
  pkg:amorphic/catalogue@1.0?lang=yaml  file /catalogue/catalogue.yaml
  pkg:amorphic/inventory@0.1?lang=java  in-process in the demo app (this inventory)
  pkg:amorphic/governor@0.1?lang=java  in-process in the demo app
```

Step 3b with the Java service stopped by hand (`docker compose stop java-pricing`). The table still routes to it, but `/health` gets no answer, so the inventory says why it isn't ready:

```text
Inventory: NOT READY  (generation 1, table from /config/addresses.yaml)
  serve    pkg:amorphic/pricing-calc@1.1?lang=java  remote  DOWN: unreachable: connection refused or host not found
Not ready because:
  - pkg:amorphic/pricing-calc@1.1?lang=java (serve, http://java-pricing:8080) is not answering /health: unreachable: connection refused or host not found
```

About 2 seconds after the service is started again, it shows `UP` again. The app keeps DNS answers for 5 seconds, and failed lookups for 1 second, so a restarted container is seen quickly.

Step 4, folded in. Nothing to probe:

```text
Inventory: READY  (generation 1, table from /config/addresses.yaml)

Routing and health:
  serve    pkg:amorphic/pricing-calc@1.1?lang=java  local  IN PROCESS

Evidence: 150 calls served in generation 1 (ready needs 100)
```

`./demo inventory --json` (or `GET /inventory`) returns the full snapshot. If the inventory can't observe at all, it returns 503 with the reason.

## Governor

The governor looks at what the inventory observes, applies the rule table in [`governor-rules.yaml`](governor-rules.yaml), and proposes the next address table, with the rule and the evidence behind it. **It never applies anything on its own.** A human approves each proposal.

- `./demo propose` asks for a proposal. The answer is one of four:
  - **a proposal**, with its rule, the reason, the evidence, which step it is, and the diff;
  - **waiting**: the inventory isn't ready, or the rule's evidence gate isn't met yet;
  - **holding**: a rule says nothing should move, for example because versions disagree;
  - **no proposal**: no rule applies.
- `./demo approve [id]` approves it (default: the last proposal). It starts or updates the containers the proposed table routes to and waits for their `/health`. Then the governor checks that the table hasn't changed since the proposal, and the table is applied live. Services the new table no longer uses are then stopped. Bringing the module in-process can't be applied live, so the governor says the app needs redeploying and `./demo approve` redeploys it with the module inside (as `./demo step 4a`). Every approval is recorded with who approved it, the rule, the reason and the evidence; so is every table applied by hand (`./demo decisions`, `GET /decisions`).

The rules are tried in order and the first match wins. Each rule names a *situation*, an optional *gate* (consecutive matches with zero mismatches) and what to *propose*:

| Rule | When | Gate | Proposes |
|---|---|---|---|
| `replace-withdrawn-shadow` | the shadow is withdrawn in the catalogue | | shadow the newest version |
| `hold-on-mismatch` | any comparison disagrees | | hold |
| `start-shadow` | a serving version alone, and a newer version is catalogued | | shadow the newest version |
| `shadow-to-canary` | the shadow is newer than the serving version | 1000 | canary at 10% |
| `raise-canary` | a canary below 50% | 100 | canary at 50% |
| `promote` | a canary at 50% or more | 1000 | canary becomes serving version, old serving version becomes shadow |
| `deprecate` | the shadow is older than the serving version | 1000 | stop shadowing |
| `shadow-in-process` | a remote serving version alone, nothing newer, catalogue allows local | | redeploy the app with the module inside, as a local shadow of the service |
| `in-process-to-canary` | the module inside the app shadows the service, same version | 1000 | the module as canary at 10% |
| `retire-service` | the module inside the app serves, the service shadows it | 1000 | stop the service |

`raise-canary` and `promote` also carry the module in-process from 10% to serving (step 4c). The bar for raising the canary is 100, not 1000, because at 10% only about one call in ten is compared.

Two things only a human does:

- **Step 1.** Java 1.0 is withdrawn in the catalogue, so the governor never proposes it. The planted bug is shown by hand with `./demo step 1`, and the governor takes over from there.
- **The governor's and inventory's own entries.** The governor may never propose a change to either; every proposal is checked, and checked again before it is applied. Only a human can change them, with `./demo tooling` or `./demo apply`.

### Captured run (2026-11-10)

Step 1 is set up by hand. From then on there is only `./demo traffic`, `./demo propose` and `./demo approve`.

Before there is any traffic, and again straight after every approval, the governor waits for the inventory to rebuild its picture:

```text
Waiting: the governor won't propose yet
  - only 0 evidence records for generation 1 (need 100)
```

In step 1, shadow is catching the bug (`./demo gate`: 120 mismatches in 400 calls). The withdrawn-shadow rule comes before the hold rule, so the governor proposes the replacement:

```text
Proposal g1-replace-withdrawn-shadow
  rule:      replace-withdrawn-shadow
  why:       A human withdrew the shadowed version. Shadow the newest version instead.
  this is:   step 1b

Proposed change:
--- live (generation 1)
+++ proposal g1-replace-withdrawn-shadow
@@ -4,5 +4,5 @@
       address: pkg:amorphic/pricing-calc@1.0?lang=python
       binding: { type: remote, url: http://py-pricing:8000 }
     shadow:
-      address: pkg:amorphic/pricing-calc@1.0?lang=java
+      address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }

Nothing changes until a human approves it:  ./demo approve g1-replace-withdrawn-shadow
```

```text
$ ./demo approve
Starting services (the first build of each image takes a few minutes)
Approving g1-replace-withdrawn-shadow
Applied without restart: generation 2
Now running: app py-pricing java-pricing  (step 1b)
```

The approval brought Java up as `amorphic/pricing-calc-java:v1.1` before switching the routing. Each later step went the same way:

| From | Proposal | Evidence behind it | Approved to |
|---|---|---|---|
| 1b | `g2-shadow-to-canary` | 1200 consecutive matches (needs 1000) | step 2, canary 10% |
| 2 at 10% | `g3-raise-canary` | 116 consecutive matches (needs 100) | step 2, canary 50% |
| 2 at 50% | `g4-promote` | 1233 consecutive matches (needs 1000) | step 3 |
| 3 | `g5-deprecate` | 1200 consecutive matches (needs 1000) | step 3b; Python stopped |
| 3b | `g7-shadow-in-process` | serving alone, nothing newer, may run local | step 4a, app redeployed |
| 4a | `g1-in-process-to-canary` | 2626 consecutive matches (needs 1000) | step 4b, the module serves 10% |
| 4b at 10% | `g2-raise-canary` | 314 consecutive matches (needs 100) | step 4b at 50% |
| 4b at 50% | `g3-promote` | 2645 consecutive matches (needs 1000) | step 4c |
| 4c | `g4-retire-service` | 2660 consecutive matches (needs 1000) | step 4; the Java service stopped |

(The in-process rows are from the tour's run on 2026-12-08; the generation restarts at 1 after the redeploy.)

**A stale approval is refused.** A proposal was made at generation 1, a table was then applied by hand (generation 2), and the old proposal was approved (captured 2026-11-10):

```text
Not applied: the address table has changed since this proposal (generation 1 -> 2). Ask for a new one.
```

Bringing the module in, approved:

```text
Approved g7-shadow-in-process. The governor says it needs a rebuild:
  This runs pricing-calc in-process, and the running app wasn't built with it. Redeploy the app with the module inside, then apply this table (./demo approve does both).
Rebuilding the app with pricing-calc-core folded in (a binding change can't add code to a running app)
Step 4a is up. Running: app java-pricing
```

Every decision is on record (`./demo decisions`, or `GET /decisions` for the JSON lines in `.run/records/decisions.jsonl`), oldest first:

```text
  2026-12-08 17:48:02  you approved g7-shadow-in-process (rule shadow-in-process), which needs the app redeployed
      why:       The serving version stands alone, nothing newer is catalogued, and it may run in-process. Redeploy the app with the module inside, and compare it with the service before it serves anyone.
      result:    step 4a, once the app is redeployed
  2026-12-08 17:48:12  the app was redeployed for g7-shadow-in-process, as you approved
      result:    generation 1, step 4a
  2026-12-08 17:48:27  you approved g1-in-process-to-canary (rule in-process-to-canary)
      why:       The module inside the app has matched the service on enough consecutive calls. Let it serve a small share.
      evidence:  2635 consecutive matches, 0 mismatches (rule needs 1000)
      result:    generation 2, step 4b
```

The name comes from `DEMO_APPROVER` (the tour sets it to `you`), or your login name. A table the app is deployed with, rather than sent, is recorded by the app once it is up: by hand (`./demo step 4a`, or the first step after `./demo down`), or as the outcome of an approval that needed the redeploy.

After step 4:

```text
No proposal
  no rule applies (pricing-calc: serving pkg:amorphic/pricing-calc@1.1?lang=java local: folded in, nothing further to propose)
```

### Governor endpoints

| Endpoint | What it does |
|---|---|
| `POST /governor/proposals` | Look at the system now and propose. Returns `status`: `proposed`, `waiting`, `holding` or `no-change` (503 `unavailable` if it can't look). |
| `GET /governor/proposals/{id}` | A pending proposal, or 404. |
| `POST /governor/proposals/{id}/approve` | Apply it live (`applied`, with the new generation), or 409 with `needs-rebuild` (and how) or `rejected` (and why). |

## Where the tooling runs

The catalogue, inventory and governor have addresses in the address table, like pricing-calc. Each has one entry, `serve`, bound `local` (in-process in the app) or `remote` (its own service). With no entry, it runs in-process. The call sites don't change: `./demo inventory` and `./demo propose` still call the app's `/inventory` and `/governor/...`, and the app sends each call where the live table says, as it does for `/quote`.

```bash
./demo tooling remote              # all three to their own services (inventory :8100, governor :8110, catalogue :8120)
./demo tooling local governor      # just the governor back in-process
./demo tooling local               # all three back in-process
```

`./demo tooling` starts the services the new table needs, waits for their `/health`, applies the table live, and stops the ones it no longer uses. Step files hold only pricing-calc. `./demo` adds the current tooling entries to every table it applies, so `./demo step` and `./demo approve` never move the tooling, and neither can the governor. Moving the tooling is a new table, so evidence starts again and the governor waits for fresh evidence.

As services:

- **The catalogue service** serves `catalogue.yaml` and tells the app when it changes (see [The catalogue](#the-catalogue)).
- **The inventory service** observes exactly what the in-process one does. It reads the app's `/admin/address-table`, `/evidence` and `/catalogue` over HTTP and probes `/health`, so it sees the catalogue at the same change as the app. It stores nothing.
- **The governor service** asks the app's `/inventory` (which the app routes to wherever the inventory is) and `/catalogue`, and sends approved tables to the app's `/admin/address-table`. Its pending proposals live in the service, so moving the governor drops them; they would be stale anyway, because moving it is a new table.
- All three answer `/health`, so the inventory checks them like any remote address. A tooling service that is down holds readiness back, and the error says which hop failed.
- Every call hands on its deadline, so a chain of remote calls finishes within the caller's time.

### Captured run (2026-11-10)

Step 1b, both moved out:

```text
$ ./demo tooling remote
Address table change (1b -> tooling: inventory remote, governor remote):
@@ -6,3 +6,11 @@
     shadow:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }
+  inventory:
+    serve:
+      address: pkg:amorphic/inventory@0.1?lang=java
+      binding: { type: remote, url: http://inventory:8080 }
+  governor:
+    serve:
+      address: pkg:amorphic/governor@0.1?lang=java
+      binding: { type: remote, url: http://governor:8080 }

Starting tooling services: inventory governor
Applying the table (tooling: inventory remote, governor remote)
Applied without restart: generation 2
```

After 1,200 calls the inventory service reports the tooling as routed and up:

```text
Inventory: READY  (generation 2, table from tooling: inventory remote, governor remote)

Routing and health:
  serve    pkg:amorphic/pricing-calc@1.0?lang=python  remote  UP (3 ms)
  shadow   pkg:amorphic/pricing-calc@1.1?lang=java  remote  UP (3 ms)
  serve    pkg:amorphic/inventory@0.1?lang=java  remote  UP (4 ms)
  serve    pkg:amorphic/governor@0.1?lang=java  remote  UP (5 ms)
```

The governor service proposed `g2-shadow-to-canary` (step 2), with the tooling entries unchanged, and `./demo approve` applied it through the service (generation 3).

With the inventory service stopped, nothing pretends. Each hop is named:

```text
$ ./demo inventory
Inventory unavailable: inventory at http://inventory:8080: unreachable: connection refused or host not found
$ ./demo propose
The governor couldn't look at the system: inventory unavailable: inventory at http://app:8080: inventory at http://inventory:8080: unreachable: connection refused or host not found
```

Then `./demo tooling local governor`, `./demo step 3b`, and an approved fold-in. The rebuilt app kept the inventory remote and the governor in-process:

```text
Inventory: READY  (generation 1, table from /config/addresses.yaml)

Routing and health:
  serve    pkg:amorphic/pricing-calc@1.1?lang=java  local  IN PROCESS
  serve    pkg:amorphic/inventory@0.1?lang=java  remote  UP (6 ms)
  serve    pkg:amorphic/governor@0.1?lang=java  local  IN PROCESS
```

`./demo quote 732.98` served 916.22 with the `local` binding, and `./demo tooling local` stopped the last tooling container.

## The catalogue

Everything asks the catalogue what exists: routing (which versions there are, where each may run, how it is reached), the composer (each outcome's recipe), the inventory and the governor. The catalogue is a part like the inventory and governor (spec 05): it has an address, `pkg:amorphic/catalogue@0.1?lang=java`, and an address-table entry, `local` (in-process in the app, the default) or `remote` (the catalogue service). `catalogue.yaml` is its store.

- **A log of changes.** `catalogue.yaml` is a list of changes, in order. A change names an entry by its address and sets some of its **aspects**: where a version may run (`placement`), how it is reached (`access`), its `contract`, who may have it (`visibility`), whether it is withdrawn (`lifecycle`); a capability's `about`, an outcome's `recipe`, a schema's `content`. Changes are numbered from 1, and the catalogue's **version is the number of the last change**, so "version 28" means "as of change 28", and the file reads as the catalogue's history: `pricing-calc@1.0` is added near the top and withdrawn further down, with the reason.
- **The definition is in the catalogue too.** Which aspects each kind of entry may have is itself an entry, a definition (`pkg:definition/version@1.0`), and each aspect's schema is a schema entry; every change is checked against them. They come built in, and a change can add a schema and a later definition naming a new aspect, so the catalogue can say something new about its entries without new code.
- **Readers ask, and keep the answers.** A reader asks the catalogue a lookup: an address at any rung, who is asking and what for ("the recipe for `pkg:outcome/quote`, to serve"). The catalogue answers with the entries that match and that the caller may see, and its choice. The app keeps each answer in its cache (`CatalogueCache`), so a quote doesn't wait on the catalogue once its recipe has been asked for. Every answer carries the catalogue's change number. A lookup can ask for only some aspects: routing asks only for a version's `access`. The inventory, the governor and the planner need everything, so they read the listing (every capability and its versions); the handshake reads the policy (`accept-undeclared`). The inventory and governor services read the listing from the app's `GET /catalogue`, so all three agree on the version.
- **Changes are announced, naming what changed.** The catalogue checks its file every second. When changes are added, it sends a change event to its subscribers naming the addresses that changed, and the app marks only the answers those touch (a new version counts against the ranges that would now include it). They are asked again when next wanted. Every 5 seconds the app also renews its subscription, and the reply carries the current version, so a lost event or a restarted catalogue is put right within one renewal.
- **Append only.** Add a change at the end; never edit or remove an earlier one. To stop using a version, add a change that withdraws it. An edit that alters or removes an earlier change, that changes a published contract or a schema's file in place, or that can't be read is refused: the catalogue keeps serving what it had, sends no event, and reports the problem until the file is put right. When the catalogue became a part, its old address (`catalogue@1.0?lang=yaml`) was withdrawn, not removed.
- **If it can't be reached**, the app carries on with the answers it holds and marks its cache stale. Quotes and reports keep working; the inventory isn't ready until the catalogue answers again.

- **A second catalogue: the workshop.** `catalogue.yaml` is the published catalogue (`pkg:catalogue/published`): what is in it may be routed and offered. `workshop.yaml` is a private one (`pkg:catalogue/workshop`) where new versions and recipes are tried first, with the same rules (a log, append only, the same definitions). The published catalogue has an entry for the workshop with a `link`: it covers `pkg:amorphic/pricing-calc` and every outcome, for the caller `planner` (to serve or anything else), and for anyone asking only to compare (`uses: [shadow]`). When a lookup like that comes, the answer carries a referral, and the app asks the workshop too and puts the answers together, choosing again over both. Anyone asking to serve gets the published answer alone, so nothing in the workshop ever answers a caller. Tooling (the inventory, the governor) is always referred, so the inventory lists the workshop's planned `pricing-calc@1.2`, marked "(from pkg:catalogue/workshop)". The link names the workshop, not where it runs: the app knows that (in-process, for now). The app subscribes to every catalogue it reads from, so a change to the workshop reaches it like any other.
- **The planner writes to the workshop.** `./demo plan quote` asks the planner for a plan for a problem in `problems.yaml` (what is held, what is wanted, in the terms of the contracts `pricing-calc`'s versions now carry), over the catalogue and what is running. It turns the plan into a recipe and adds it to the workshop as the next version of the outcome (`pkg:outcome/quote@1.1`), visible only to the planner and naming its plan. Only the planner and the governor may add to the workshop, and only the governor to the published catalogue, on a human's approval. An addition is checked by the same rules as a hand edit, and the same plan again adds nothing. Because both catalogues are written to, the app and the catalogue service work on copies, `.run/records/workshop.yaml` and `.run/records/catalogue.yaml` (with its `schemas/`), made when a step first comes up and kept until `./demo down`. Edit those copies by hand to see a change reach the app.

- **A workshop recipe runs in shadow.** The planner's recipe starts private to it. Widening it to shadow is a change appended to the workshop setting `visibility: { stage: shadow }`: the governor proposes it (below), or `./demo widen quote@1.1 shadow` makes it by hand. From then on, for every quote the composer asks for the outcome twice, to serve and to compare (callers ask for `pkg:outcome/quote@1.*`, a major). To serve it gets the published `quote@1.0`; to compare, the link refers it to the workshop too, and it gets `quote@1.1`. Once 1.0 has answered, 1.1 runs in the background on the same input, as a plan of its own (its own request and topology, naming its plan), and its result is counted against the answer the caller got, never returned.

- **The governor proposes widening and publishing; a human approves each.** Once no version of a capability needs moving, the governor looks at the recipes the planner made in the workshop, each newer than the recipe serving its outcome, with four rules in `governor-rules.yaml`. A recipe still private to the planner: propose widening it to shadow (`shadow-new-recipe`). A recipe in shadow whose results have matched the served recipe's on 100 requests, none differing: propose publishing it (`publish-recipe`), naming the calls a run of each made. Any differing: hold (`hold-recipe-on-mismatch`). Making more calls on average than the served recipe: hold (`hold-costlier-recipe`), however well it matches. A proposal like this changes a catalogue, not the address table. Approving the widening appends it to the workshop; approving the publication appends the recipe to the published catalogue (where the table puts it: in the app, or on the catalogue service through `POST /changes`) for everyone, and from then on callers asking for `quote@1.*` are served it. Before appending, the governor checks the recipe is still where it was when proposed.

### Captured run: story 2, a cheaper account report (2026-12-09)

The account report's hand-written recipe makes one conversion call per holding not in the report's currency. `batch-convert@1.0` converts a list in one call (in-process, once pricing-calc-core is inside the app), and with contracts for it, positions and sum, the planner plans `account-value` in three steps. At step 4 (before step 4a the planner answers no plan, naming `batch-convert` as what would make one):

```text
$ ./demo plan account-value
Plan pkg:plan/account-value?hash=17a9f53f753d…, 3 step(s):
  1. pkg:amorphic/positions@1.0?lang=java
  2. pkg:amorphic/batch-convert@1.0?lang=java
  3. pkg:amorphic/sum@1.0?lang=java

Added to the workshop (now at change 3) as pkg:outcome/account-value@1.1, visible only to the planner (private to planner):
  step positions: asks for pkg:amorphic/positions@1.*?lang=java (the plan chose pkg:amorphic/positions@1.0?lang=java), sent account = input.account
  step batch-convert: asks for pkg:amorphic/batch-convert@1.*?lang=java (the plan chose pkg:amorphic/batch-convert@1.0?lang=java), sent amounts = positions.positions, to = input.currency
  step sum: asks for pkg:amorphic/sum@1.*?lang=java (the plan chose pkg:amorphic/sum@1.0?lang=java), sent amounts = batch-convert.amounts, currency = batch-convert.currency
```

After approving `shadow-new-recipe` and valuing `A-2002` (20 holdings, 17 not in dollars) and `A-1001` 60 times each:

```text
$ ./demo inventory | grep 'outcome pkg'
  outcome pkg:outcome/account-value@1.0 against the recipe pkg:outcome/account-value@1.1: 120 served, the shadow's result differed in 0; calls per run 11.5, the recipe against it 3.0

$ ./demo propose
Proposal g1-publish-recipe-account-value
  rule:      publish-recipe
  why:       The planner's recipe has matched the published one on enough requests, making no more calls. Publish it, so it serves.
  evidence:  120 results from pkg:outcome/account-value@1.1 matched pkg:outcome/account-value@1.0's, 0 differed (rule needs 100); pkg:outcome/account-value@1.1 made 3.0 calls a run, pkg:outcome/account-value@1.0 11.5 calls a run
```

Once approved, `./demo report A-2002` says `"outcome": "pkg:outcome/account-value@1.1"`, the same total (978425.67), and each converted holding `"convertedBy": "pkg:amorphic/batch-convert@1.0?lang=java"`. The guide's Part 5 walks it step by step.

### Captured run: the planner adds a recipe (2026-12-05)

At step 4:

```text
$ ./demo plan quote
Planning quote, over catalogue change 32 and what is running now:
  have:    amount (pkg:schema/amount@1.0), from (pkg:schema/currency@1.0 is source), to (pkg:schema/currency@1.0 is target)
  want:    pkg:schema/amount@1.0 is converted
  running: pkg:amorphic/catalogue@0.1?lang=java, pkg:amorphic/governor@0.1?lang=java, pkg:amorphic/inventory@0.1?lang=java, pkg:amorphic/positions@1.0?lang=java, pkg:amorphic/pricing-calc@1.1?lang=java, pkg:amorphic/sum@1.0?lang=java

Plan pkg:plan/quote?hash=9f3b5521d0eee19f3e12…, 1 step(s):
  1. pkg:amorphic/pricing-calc@1.1?lang=java

Added to the workshop (now at change 3) as pkg:outcome/quote@1.1, visible only to the planner (private to planner):
  step pricing-calc: asks for pkg:amorphic/pricing-calc@1.*?lang=java (the plan chose pkg:amorphic/pricing-calc@1.1?lang=java), sent amount = input.amount, from = input.from, to = input.to
```

Asked again, it found the same plan and said `Already in the workshop as pkg:outcome/quote@1.1; nothing added`. `./demo quote 100` still answered 125.00 USD from the published recipe. The inventory showed:

```text
Catalogue cache: change 32, in-process, from catalogue.yaml, up to date
  also read pkg:catalogue/workshop at change 3 (by referral)
...
  pkg:amorphic/pricing-calc@1.2?lang=java  PLANNED (after 1.1 has served for a while)  (from pkg:catalogue/workshop)
```

At step 1, where Python 1.0 and Java 1.1 both run, the planner chose Python 1.0 (every plan is one step, and the planner counts only steps for now), a different plan, and added it as `pkg:outcome/quote@1.2`.

### Captured run: the governor publishes the planner's recipe (2026-12-05)

At step 4, after `./demo plan quote` and 120 quotes (the inventory needs 100 calls before the governor looks):

```text
$ ./demo propose
Proposal g1-shadow-new-recipe-quote
  rule:      shadow-new-recipe
  why:       The planner made a newer recipe in the workshop. Run it beside the published one to gather evidence, without serving it.

Proposed change to pkg:catalogue/workshop:
  widen pkg:outcome/quote@1.1 to shadow in pkg:catalogue/workshop: it runs beside pkg:outcome/quote@1.0 on every request, never serving
  appends:   entry pkg:outcome/quote@1.1, setting visibility

Nothing changes until a human approves it:  ./demo approve g1-shadow-new-recipe-quote

$ ./demo approve
Approving g1-shadow-new-recipe-quote
Changed pkg:catalogue/workshop, now at change 4: widen pkg:outcome/quote@1.1 to shadow in pkg:catalogue/workshop: it runs beside pkg:outcome/quote@1.0 on every request, never serving

$ ./demo propose
Waiting: the governor won't propose yet
  - rule publish-recipe needs 100 results from pkg:outcome/quote@1.1 in shadow matching pkg:outcome/quote@1.0's, with none differing; 0 so far
```

After `./demo traffic --requests 120`:

```text
$ ./demo propose
Proposal g1-publish-recipe-quote
  rule:      publish-recipe
  why:       The planner's recipe has matched the published one on enough requests. Publish it, so it serves.
  evidence:  120 results from pkg:outcome/quote@1.1 matched pkg:outcome/quote@1.0's, 0 differed (rule needs 100)

Proposed change to pkg:catalogue/published:
  publish pkg:outcome/quote@1.1 in pkg:catalogue/published for everyone: callers asking for quote@1.* are served it instead of pkg:outcome/quote@1.0
  appends:   entry pkg:outcome/quote@1.1, setting about, recipe, visibility, plan

Nothing changes until a human approves it:  ./demo approve g1-publish-recipe-quote

$ ./demo approve
Approving g1-publish-recipe-quote
Changed pkg:catalogue/published, now at change 33: publish pkg:outcome/quote@1.1 in pkg:catalogue/published for everyone: callers asking for quote@1.* are served it instead of pkg:outcome/quote@1.0
```

`.run/records/catalogue.yaml` ended with change 33, `entry: pkg:outcome/quote@1.1` at `visibility: { stage: everyone }` with its plan. The quotes after it were served by the planner's recipe: every call record named `pkg:plan/quote?hash=9f3b5521…` (before, the served calls named no plan and the shadow's did). `./demo propose` then had nothing to do.

### Captured run: the planner's recipe in shadow (2026-12-05)

At step 4, after `./demo plan quote`:

```text
$ ./demo widen quote@1.1 shadow
Widened pkg:outcome/quote@1.1 to shadow in the workshop
```

Then 20 quotes (`./demo quote 100`), each still answered by the published recipe:

```text
$ ./demo inventory
...
Evidence: 22 calls served in generation 1 (ready needs 100)
  outcome pkg:outcome/quote@1.0 against the recipe pkg:outcome/quote@1.1: 20 served, the shadow's result differed in 0
```

### Captured run: the workshop (2026-12-05)

Captured before the planner's changes (30 to 32). The catalogue's log said "version" then; today it says "change". At step 4 with `./demo tooling remote` (the published catalogue on its service, the workshop in-process in the app):

```text
$ ./demo inventory
...
Catalogue cache: change 29, remote at http://catalogue:8080, up to date
  also read pkg:catalogue/workshop at change 2 (by referral)
...
Catalogue, capabilities:
  pkg:amorphic/pricing-calc@1.0?lang=python  not routed
  pkg:amorphic/pricing-calc@1.0?lang=java  WITHDRAWN
  pkg:amorphic/pricing-calc@1.1?lang=java  routed as serve
  pkg:amorphic/pricing-calc@1.2?lang=java  PLANNED (after 1.1 has served for a while)
  pkg:amorphic/positions@1.0?lang=java  not routed
  pkg:amorphic/sum@1.0?lang=java  not routed
```

The catalogue service refers the planner to the workshop, and nobody else:

```text
GET http://catalogue:8080/lookup?address=pkg:amorphic/pricing-calc@1.*&caller=planner&use=serve
  chosen pkg:amorphic/pricing-calc@1.1?lang=java, referrals [pkg:catalogue/workshop]
GET http://catalogue:8080/lookup?address=pkg:amorphic/pricing-calc@1.*&caller=quote&use=serve
  chosen pkg:amorphic/pricing-calc@1.1?lang=java, no referrals
```

A change added to the workshop (a placement for 1.2) reached the app within a second; its log:

```text
catalogue changed: version 2 -> 3 (pkg:amorphic/pricing-calc@1.2?lang=java); telling 1 subscriber(s)
pkg:catalogue/workshop changed: 2 -> 3; 2 answer(s) to ask again
```

### Captured run (2026-12-05)

Captured after the catalogue became a log of changes (spec 05, pass 3), before the workshop's link was added (so at change 28, not 29). The catalogue's log said "version" then; today it says "change".

At step 4, with `./demo tooling remote` (all three tooling parts moved to their services):

```text
$ ./demo inventory
Inventory: NOT READY  (generation 2, table from tooling: catalogue remote, inventory remote, governor remote)

Routing and health:
  serve    pkg:amorphic/pricing-calc@1.1?lang=java  local  IN PROCESS
  serve    pkg:amorphic/catalogue@0.1?lang=java  remote  UP (13 ms)
           answered by catalogue-v0.1
  serve    pkg:amorphic/inventory@0.1?lang=java  remote  UP (14 ms)
           answered by inventory-v0.1
  serve    pkg:amorphic/governor@0.1?lang=java  remote  UP (11 ms)
           answered by governor-v0.1

Evidence: 0 calls served in generation 2 (ready needs 100)
Catalogue cache: change 28, remote at http://catalogue:8080, up to date
```

A change added at the end of `catalogue.yaml`, giving `pkg:amorphic/sum` a new description:

```yaml
  - entry: pkg:amorphic/sum
    about: { kind: capability, description: Adds up amounts in one currency. }
```

reached the app in under a second. The catalogue service's log, then the app's:

```text
catalogue changed: version 28 -> 29 (pkg:amorphic/sum, pkg:amorphic/sum@1.0?lang=java); telling 1 subscriber(s)
catalogue changed: 28 -> 29; 2 answer(s) to ask again
```

Removing that change again was refused, and the version stayed where it was:

```text
$ ./demo inventory
...
Catalogue cache: change 29, remote at http://catalogue:8080, up to date
Problems (reported, not acted on):
  - the catalogue refused an edit to catalogue.yaml: it removes change 29. The catalogue is append only: add a change at the end instead. Still serving version 29.
```

Putting the change back cleared the problem. Then, with only the catalogue remote (`./demo tooling remote catalogue`) and its service stopped (`docker stop amorphic-catalogue-1`), `./demo quote 100` still answered 125.00 USD, and:

```text
$ ./demo inventory
...
Catalogue cache: change 29, remote at http://catalogue:8080, STALE since 2026-12-05T07:46:18.781424846Z
  - the catalogue (remote at http://catalogue:8080) can't be reached since 2026-12-05T07:46:18.781424846Z: the catalogue at http://catalogue:8080 can't be reached: no answer within 2s. Carrying on with the answers held, at 29
```

Started again, the cache was up to date at the next renewal, within about 12 seconds of the restart. `./demo tooling local` brought all three back in-process and stopped their services.

Lookups are spec 05's pass 2 (sections 9 to 14). Remotely: `GET /lookup?address=pkg:outcome/quote&caller=…&use=serve` (or `&tooling=true` for the system's own reads, which see every entry), `GET /listing` and `GET /policy`. Still to come: asking for one part of an entry (its access, contract or visibility), and more than one catalogue.

## Outcomes and the account report

The app never names what prices its answers. Each endpoint asks for an **outcome** (spec 04): `/quote` asks for `pkg:outcome/quote@1.0`, and `/accounts/{account}/value` asks for `pkg:outcome/account-value@1.0`. The composer finds the outcome's recipe in `catalogue.yaml`, chooses a route for every step once, and runs the steps in order:

- **quote:** one step, `convert` (pricing-calc).
- **account-value:** three steps. `positions` loads what the account holds (from `accounts.yaml`), `convert` runs once for each position, and `total` adds them up (`sum`). A position already in the report's currency passes through with no call. In story 2 the planner's `account-value@1.1` replaces the fan-out with one `batch-convert` call. The report lists each position's value and what converted it from whichever step gives them, so it works with either recipe.

pricing-calc is routed by the step's address table as before, so shadow, canary and fold-in all apply to every conversion. At the canary step a report's conversions all go the same way: the choice is made once per plan. Positions and sum always run inside the app.

Every call in a plan is caused by the outcome request, and the whole plan runs on one topology, named after the outcome. When a step is shadowed, the composer also finishes the plan on the shadow's answers. That **shadow result** is never sent back; it goes to `/evidence` under `outcomes`.

- `./demo report [account] [currency]`: value an account (default `A-1001` in USD).

### Captured run (2026-11-24)

Captured before instances had addresses (20 December 2026). The topology below names them `{identity}` as they were then; today ask for `.instance.address`, which gives `pkg:instance/py-pricing-v1.0`, and for a part inside the app `pkg:instance/positions-1.0?host=demo-app-remote`.

Step 1. The customer gets Python's conversions; the cash needs none:

```console
$ ./demo report
{
  "account": "A-1001",
  "currency": "USD",
  "total": "2216.22",
  "positions": [
    { "name": "Pounds", "amount": "732.98", "currency": "GBP", "value": "916.22",
      "convertedBy": "pkg:amorphic/pricing-calc@1.0?lang=python" },
    { "name": "Euros", "amount": "1000.00", "currency": "EUR", "value": "1050.00",
      "convertedBy": "pkg:amorphic/pricing-calc@1.0?lang=python" },
    { "name": "Cash", "amount": "250.00", "currency": "USD", "value": "250.00",
      "convertedBy": null }
  ],
  "outcome": "pkg:outcome/account-value@1.0",
  "requestId": "8110dbaf-a2f9-42ce-9bab-027f93a92884"
}
```

On Java 1.0's conversions the account would have been worth a cent more:

```console
$ curl -s localhost:8080/evidence | jq -c '.outcomes[] | select(.outcome == "pkg:outcome/account-value@1.0") | {outcome, mismatches, served: .lastMismatch.served.amount, shadow: .lastMismatch.shadow.amount}'
{"outcome":"pkg:outcome/account-value@1.0","mismatches":1,"served":"2216.22","shadow":"2216.23"}
```

The report's topology names every step, and who answered in each role:

```console
$ T=$(curl -s localhost:8080/evidence | jq -r '.outcomes[] | select(.outcome == "pkg:outcome/account-value@1.0") | .lastMismatch.topology')
$ curl -s --get localhost:8080/topology --data-urlencode "address=$T" | jq -c '.roles[] | {step, role, instance: .instance.identity}'
{"step":"positions","role":"serve","instance":"demo-app-remote/positions"}
{"step":"convert","role":"serve","instance":"py-pricing-v1.0"}
{"step":"convert","role":"shadow","instance":"java-pricing-v1.0"}
{"step":"total","role":"serve","instance":"demo-app-remote/sum"}
```

Its calls, with envelope ids cut short. The tour's act 2 report (from step 1) and this one ran on the same topology. Each wrote six records: the outcome request (caused by the caller's request id), then positions, two conversions, the total, and the total again on the shadow's answers, each caused by the outcome request:

```console
$ curl -s --get localhost:8080/topology/calls --data-urlencode "address=$T" | jq -c '.[] | {envelope: .envelope[0:14], causedBy: [.causedBy[] | .[0:14]]}'
{"envelope":"e-899bd577-3f6","causedBy":["tour-step-1"]}
{"envelope":"e-47683cc7-238","causedBy":["e-899bd577-3f6"]}
{"envelope":"e-43b1aad1-025","causedBy":["e-899bd577-3f6"]}
{"envelope":"e-5e0e113c-5f8","causedBy":["e-899bd577-3f6"]}
{"envelope":"e-70f6e816-436","causedBy":["e-899bd577-3f6"]}
{"envelope":"e-735019d1-a29","causedBy":["e-899bd577-3f6"]}
{"envelope":"e-9e9de2a4-d8b","causedBy":["8110dbaf-a2f9-"]}
{"envelope":"e-112e1a76-13a","causedBy":["e-9e9de2a4-d8b"]}
{"envelope":"e-feee37d4-1f6","causedBy":["e-9e9de2a4-d8b"]}
{"envelope":"e-4a7ec027-0c2","causedBy":["e-9e9de2a4-d8b"]}
{"envelope":"e-3eb9453d-ba1","causedBy":["e-9e9de2a4-d8b"]}
{"envelope":"e-ff4d00eb-f50","causedBy":["e-9e9de2a4-d8b"]}
```

At step 4 the same report says 2216.22, with every conversion made inside the app.

## Topology and the handshake

Every call records **exactly what it ran on**: its topology (spec 03). A topology lists each step's roles with the instance that actually answered, plus the caller (the app). Its identity is a hash of that content, and it has an address like everything else, named after the outcome it served: `pkg:topology/quote?hash=…` or `pkg:topology/account-value?hash=…` (see [Outcomes and the account report](#outcomes-and-the-account-report)). Calls that ran on the same shape share one topology, whatever the table generation. The records are appended to `.run/records/topology.jsonl`, so they survive an app restart; `./demo down` removes them.

**Instances are declared first**, in `instances.yaml`: each one's address (`pkg:instance/<name>`, like a car's VIN), what it realises, and its handle. `./demo` passes each service its address, and each service reports itself on `GET /meta`, taking what it realises from its own code. When a table is applied, the app asks every remote role who it is, and refuses the table if the answer isn't what the table routes to. Java's replies also say who answered, on every call, so a container swapped between calls shows up as a new topology.

- `GET /topology?address=<topology address>`: one topology. With `pkg:topology/quote`, every topology recorded for quotes.
- `GET /topology/calls?address=<topology address>`: the calls that ran on it (envelope id, what caused it, generation, time).

### Captured run (2026-11-24)

This run was captured in slice 3, before the composer, when topologies were named after the capability (`pkg:topology/pricing-calc`) and roles had no step. It was also before instances had addresses (20 December 2026): an instance was written `{identity, realises, host}`, so `.instance.identity` read its plain name. Today it is `{address, realises}`: ask for `.instance.address`.

Step 1. The mismatch's topology names who was compared, by identity, not by URL:

```console
$ T=$(curl -s localhost:8080/evidence | jq -r '.comparisons[0].topology')
$ curl -s --get localhost:8080/topology --data-urlencode "address=$T" | jq -c '.caller.identity, (.roles[] | {role, instance: .instance.identity})'
"demo-app-remote"
{"role":"serve","instance":"py-pricing-v1.0"}
{"role":"shadow","instance":"java-pricing-v1.0"}
```

Step 1b, with a Java 1.0 container started by hand behind the URL the table gives to 1.1 (`JAVA_VERSION=v1.0 docker compose up -d java-pricing`). The next calls run on a new topology that names Java 1.0 as the shadow, and applying the table again is refused:

```console
$ curl -s localhost:8080/evidence | jq -c '.comparisons[] | {topology: .topology[-12:], total, mismatches}'
{"topology":"e19deaa10817","total":3,"mismatches":0}
{"topology":"bbddec39d1b0","total":3,"mismatches":3}
$ ./demo apply addresses/stage-1b.yaml
The app rejected the table (HTTP 400):
  routed to pkg:amorphic/pricing-calc@1.1?lang=java, but http://java-pricing:8080 is java-pricing-v1.0, which realises pkg:amorphic/pricing-calc@1.0?lang=java
Still live (generation 1): serve=pkg:amorphic/pricing-calc@1.0?lang=python (remote), shadow=pkg:amorphic/pricing-calc@1.1?lang=java (remote)
```

After Java 1.1 was back and the app restarted, both topologies still resolved. The 1.1 one had 1203 calls: 1200 from the tour's step 1b and 3 from this run (generation 1), because the generation is in each call record, not in the topology.

## `/evidence` shape

`./demo gate` relies on this shape. `generation` is the address table generation the counts belong to.

```json
{
  "generation": 2,
  "served": [
    { "address": "pkg:amorphic/pricing-calc@1.0?lang=python", "binding": "remote", "total": 1200 }
  ],
  "comparisons": [
    {
      "served": "pkg:amorphic/pricing-calc@1.0?lang=python",
      "shadow": "pkg:amorphic/pricing-calc@1.0?lang=java",
      "total": 1200, "matches": 860, "mismatches": 340, "consecutiveMatches": 1,
      "lastMismatch": {
        "requestId": "traffic-1793973261-1199",
        "timestamp": "2026-11-06T13:54:43.135433423Z",
        "input": { "amount": "732.98", "from": "GBP", "to": "USD" },
        "servedValue": "916.22",
        "shadowValue": "916.23",
        "shadowError": null,
        "topology": "pkg:topology/quote?hash=918f785a…"
      },
      "instances": { "served": "pkg:instance/py-pricing-v1.0", "shadow": "pkg:instance/java-pricing-v1.0" },
      "topology": "pkg:topology/quote?hash=918f785a…"
    }
  ],
  "outcomes": [
    {
      "outcome": "pkg:outcome/account-value@1.0",
      "total": 1, "matches": 0, "mismatches": 1,
      "lastMismatch": {
        "requestId": "8110dbaf-a2f9-42ce-9bab-027f93a92884",
        "timestamp": "2026-11-24T17:21:27.073373295Z",
        "served": { "amount": "2216.22", "currency": "USD" },
        "shadow": { "amount": "2216.23", "currency": "USD" },
        "shadowError": null,
        "topology": "pkg:topology/account-value?hash=02e4fb77…"
      }
    }
  ],
  "departures": []
}
```

Each comparison is counted per pair of instances (`instances`): the exact instances compared, not just their addresses, so a service swapped behind the same URL is counted apart. A quote and an account report compared on the same two instances count together, because the evidence is about the instances, whichever plan they served. `topology` is the latest topology the pair was compared on, which `/topology?address=` resolves.

`outcomes` counts each outcome whose plan had a comparison: the result the caller got (`served`) against what it would have been on the compared answers (`shadow`). The gate reads only `comparisons`. Where a newer recipe ran beside the served one (`against`), `cost` gives the average `calls` and `ms` of a run of each (`served`, `against`), over the `runs` where both answered. Calls are exact; time is a guide only, since the recipe beside runs in the background after the served one has answered.

`departures` counts runs of a recipe made by the planner (see `docs/history/planner-plan.md`) whose step was served by another version than the plan chose: each entry has `plan`, `outcome`, `step`, `planned`, `resolved`, `role`, `total` and the latest `topology`. The demo's recipes are written by hand, so it stays empty in the tour.

A comparison matches only when the two values are identical strings, so `12.5` and `12.50` count as a mismatch. A shadow that errors counts as a mismatch.

## Layout

| Path | Contents |
|---|---|
| `demo` | The step switcher and demo commands. |
| `compose.yaml` | One compose file for all steps, including the catalogue, inventory and governor services. `./demo` chooses which services run. |
| `addresses/stage-*.yaml` | One address table per step, with no comments, so `./demo diff` shows only the real change. |
| `catalogue.yaml` | Every capability and tooling version, where it may run, and whether it is withdrawn or planned; the outcomes callers can ask for, each with its recipe; the schemas. The catalogue's store: a log of changes, edited by hand by adding a change at the end (never editing an earlier one), checked every second, and each change announced to readers (see [The catalogue](#the-catalogue)). |
| `accounts.yaml` | The accounts the positions capability reads: the sample account `A-1001`. |
| `instances.yaml` | Every instance the system declares before it runs: its identity, what it realises, and its handle. Edited by hand; read whenever a table is applied. |
| `governor-rules.yaml` | The governor's rule table, tried in order. Edited by hand; read on every proposal. |
| `golden/vectors.json` | Shared contract test cases (rates, inputs, expected HALF_EVEN results). |
| `traffic/edge-inputs.txt` | Half-penny inputs where HALF_UP and HALF_EVEN disagree. |
| `schemas/` | The schemas the envelopes' primary aspects follow, listed in the catalogue. |
| `scripts/traffic.sh`, `scripts/gate.sh`, `scripts/tour.sh` | The load generator, the evidence gate and the narrated tour. |
| `.run/` | The active step, its rendered address table, the tooling entries `./demo` adds to every table (`tooling.yaml`), and the topology log (`records/topology.jsonl`). Gitignored; `./demo down` removes it. |

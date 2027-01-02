# The pricing demo in detail

**You don't need this page to follow the demo.** It is the reference: every command, endpoint and setting, with output from real runs. New here? Read the [short page](../README.md) and run the tour, then follow the [step-by-step guide](guide.md) if you want to do it by hand.

Most outputs were captured on 22 December 2026. A run with an earlier date in its heading is kept as it was, in the wording of its day. These are the words that changed:

| Before | Now |
|---|---|
| `pkg:amorphic/pricing-calc@1.1?lang=java`, in anything but tables and JSON | `Java 1.1`, with "as a service" or "inside the app" |
| `generation 2` | `address table 2` (still `generation` in JSON) |
| `Applied without restart` | `Switched without restarting the app` |
| `GATE PASS`, `GATE FAIL` | `GATE PASSED`, `GATE FAILED` |
| `1200 consecutive matches, 0 mismatches (rule needs 1000)` | `1200 answers in a row matched, and none differed (1000 are needed)` |
| `UP`, `DOWN`, `IN PROCESS` | `answers`, `NO ANSWER`, `nothing to ask, it runs with the app` |
| `Catalogue cache`, `STALE` | `Catalogue`, `OUT OF TOUCH` |
| `routed as serve`, `not routed` | `in use as serve`, `not in the address table` |

Everything runs from `demos/pricing/run/` with one command, `./demo`. From the top of the repository, `./pricing-demo` does the same. A step is a different address table plus a different set of running containers. The app's code is the same in every step. For why each step works, see [the deep dive](deep-dive.md).

Request IDs, timestamps and the exact counts change on every run, because the traffic is random.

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

What each version of the pricing has to do is its **spec**, an entry in the catalogue apart from anything that does it:

| Spec | Gives an amount that is | Built by |
|---|---|---|
| `pkg:amorphic/pricing-calc@1.0` | `converted`, to 2 decimal places | Python 1.0, Java 1.0 |
| `pkg:amorphic/pricing-calc@1.1` | `converted, rounded-half-even` | Java 1.1 |

A build has the contract of its version's spec, and a spec is never run. `batch-convert` ensures `rounded-half-even` as well, and `sum` requires it. So the planner won't put a converter that doesn't say so before the sum, and a catalogue where a later 1.x drops the condition is refused.

**Spec 1.1 isn't there at the start.** The run begins with 1.0 alone, and Java is asked for with `./demo want java`. Then:

| What happens | What it adds to the catalogue |
|---|---|
| You say which of two different answers is right (`./demo answer 732.98 916.22`) | Spec 1.1, with the rule and that request as a test case. Spec 1.0 is marked **deprecated** |
| The team fixes Java (`./demo release`) | Java 1.1. Java 1.0 is withdrawn |
| Python is off, and you approve the governor's proposal | Spec 1.0 is withdrawn |

*Deprecated* means that it has a known problem. What was built for it carries on, so Python still answers customers. But nothing new is brought in for it, and whoever asks for 1.0 is told to use 1.1 instead. A step brought up without these commands, such as `./demo step 1b` after `./demo down`, puts the first two in place itself and says so.

### What each version has shown that it meets

What a version was built for and what it does can differ. So each spec has **test cases**: 11 for 1.0, and 12 for 1.1, which has the request that caught Java 1.0 as well. Within a few seconds of a version starting, or of a spec being added, the app sends it the cases it hasn't had yet. It **meets** a spec if it gets every one right.

| | 1.0's 11 cases | 1.1's 12 cases | Meets |
|---|---|---|---|
| Python 1.0 | all right | all right | 1.0 and 1.1 |
| Java 1.0 | all right | 732.98 wrong | 1.0 only |
| Java 1.1 | all right | all right | 1.0 and 1.1 |

- **Nobody had to change Python.** It is only asked for prices.
- **Java 1.0 gets everything right at first.** Nobody has written the case that it misses, so it takes the comparison with Python to find the difference.
- **Nothing may answer a customer until it meets the newest spec.** It is held until then, however often its answers match.
- **What it met counts.** Both problems in `problems.yaml` ask for that rounding, and the planner finds a plan for a quote with only Python running. Python was built for 1.0, which doesn't say how it rounds, but it has shown that it does what 1.1 says. For the same reason it isn't treated as deprecated.
- **These answers go to nobody.** They aren't counted in `/evidence`, so they never help a version through the gate.
- **A version that stops and comes back is sent them again,** since something else may be there now.
- **Each run is on record** in `.run/records/eval-runs.jsonl`, and `GET /eval-runs` gives the latest. `./demo inventory` says what each version meets.

## Commands

| Command | What it does |
|---|---|
| `./demo tour [--no-pause]` | The first story in about eight minutes, in two acts: from Python to Java, and into the app. Checked quotes run throughout. You approve each proposal with Enter (`--no-pause` approves them all). In act 2, one approval covers a whole move. It always starts afresh, clearing away any earlier run. The full output goes to `.run/tour.log`, and [the deep dive](deep-dive.md) explains each step. |
| `./demo tour shortcut [--no-pause]` | The second story in about two minutes, from step 4: the system finds a cheaper way to value an account. Checked quotes and account reports run throughout. It starts afresh too. |
| `./demo step <id> [--weight N]` | Bring up a step of the story: start the services it routes to and wait for their `/health` and for `/meta` to report the identity they were deployed with, print the address-table change, switch the app's routing **without a restart**, then stop services the new routing no longer uses. Only folding core in (steps 4a to 4) or out rebuilds the app. Every applied table starts a new evidence generation. |
| `./demo apply <file>` | Push any address table to the running app. Routing only: it doesn't start or stop containers. A table the app can't honour is rejected and the current routing stays live. |
| `./demo diff <from> <to>` | Show what the governor changes between two steps. |
| `./demo quote <amount> [from] [to]` | One `/quote` call. |
| `./demo want java` | Say what you are after. It is recorded as "The pricing should be in Java", and each proposal that works towards it quotes it. It approves nothing. If nobody has asked by step 1, the demo records it in its own name. |
| `./demo answer <amount> <right answer> [from] [to]` | In step 1, say which of two different answers is right. It publishes version 1.1 of the spec, with that request as a test case. It has only the rule for Python's answer. |
| `./demo release` | The team's fix: Java 1.1 is added to the catalogue, and Java 1.0 is withdrawn. |
| `./demo ask <python\|java\|any> [version] <amount>` | Say which kind of pricing you need, and see where you are sent, why, and the price from there (see [Asking for a version](#asking-for-a-version)). |
| `./demo report [account] [currency]` | Value an account (default `A-1001` in USD) by whichever recipe is published: the hand-written one converts each holding, the planner's batch-converts them (see [Outcomes and the account report](#outcomes-and-the-account-report)). |
| `./demo traffic [--requests N] [--edge-share PCT]` | Steady load (default 1200 requests). |
| `./demo evidence` | The `/evidence` summary. |
| `./demo inventory [--json]` | Observe the system now: routing, `/health` of each address, readiness and the catalogue (see [Inventory](#inventory)). |
| `./demo plan <problem>` | Ask the planner for a plan for a problem in `problems.yaml`, and add the recipe it makes to the workshop (see [The catalogue](#the-catalogue)). |
| `./demo widen <outcome@v> <step>` | Widen a workshop recipe by hand (the governor proposes this itself once nothing else needs moving). |
| `./demo propose` | Ask the governor for the next address table, with the rule and evidence behind it (see [Governor](#governor)). |
| `./demo approve [id] [--whole-move]` | A human approves a proposal: start what it needs, then apply it live (or redeploy the app, when the proposal brings the module in-process). With `--whole-move`, the governor makes the rest of the move's steps too, as each earns its evidence. Who approved is recorded (`DEMO_APPROVER`, default your login name). |
| `./demo take-back` | Take back the approval of a whole move. Where calls go stays as it is, and each step is asked for again. |
| `./demo picture [--list]` | Draw the shapes the system really had, from the run's records (`.run/records/topology.jsonl` and `decisions.jsonl`): one picture for each change to the routing, with who answered and what share, what changed and who decided; then the account report, each recipe drawn as its steps with the calls a report took. Writes `.run/picture.html` and opens it. Before any run it draws the tour kept in `pictures/` (`scripts/picture.py`, plain Python; `docs/history/topology-picture-plan.md`). |
| `./demo decisions` | Every decision recorded so far: each approval (who, the rule, why, the evidence, the result), each step the governor made under the approval of a whole move, and each table applied by hand. |
| `./demo tooling <local\|remote> [catalogue\|inventory\|governor]` | Move the tooling in-process or to its own services; with no name, all three (see [Where the tooling runs](#where-the-tooling-runs)). Only a human does this. Step changes keep the tooling where it is. |
| `./demo gate [N]` | Is there enough evidence? It passes only if the last N answers compared matched (default 1000) and none has differed. |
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
To pass, the last 1000 answers compared must all match, and none may have differed since this step began.

  Python 1.0 answered, and Java 1.0 as a service was asked too:
    1200 compared, 823 matched, 377 differed; the last 0 in a row matched
GATE FAILED
  the last to differ: 0.02 GBP in USD. Python 1.0 said 0.02, Java 1.0 said 0.03  (request traffic-1797971033-1200)
```

Customers only ever got Python's answers. In the first run, on 2026-11-06, the caught input wasn't one of the hand-picked edge cases: 732.98 was an ordinary random amount (× 1.25 = 916.225). The evidence log line for that call (`./demo logs app`):

```json
{"timestamp":"2026-11-06T13:54:43.135433423Z","requestId":"traffic-1793973261-1199","input":{"amount":"732.98","from":"GBP","to":"USD"},"address_served":"pkg:amorphic/pricing-calc@1.0?lang=python","binding_served":"remote","role_served":"serve","address_shadow":"pkg:amorphic/pricing-calc@1.0?lang=java","served_value":"916.22","shadow_value":"916.23","match":false}
```

This input became `RoundingRegressionTest` in Java 1.1, and the twelfth case of spec 1.1 (`cases/pricing-calc-1.1.json`), which `./demo answer 732.98 916.22` makes.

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
  Python 1.0 answered, and Java 1.1 as a service was asked too:
    1200 compared, 1200 matched, 0 differed; the last 1200 in a row matched
GATE PASSED
```

### Step 2: Canary

At 10% only about one call in ten is served by Java and compared, so the gate runs with a lower bar there:

```bash
./demo step 2
./demo traffic --requests 1500
./demo gate 100
```

```text
  Java 1.1 as a service answered, and Python 1.0 was asked too:
    123 compared, 123 matched, 0 differed; the last 123 in a row matched
GATE PASSED
```

Then raise the weight and use the full bar:

```bash
./demo step 2 --weight 50
./demo traffic --requests 2500
./demo gate
```

```text
  Java 1.1 as a service answered, and Python 1.0 was asked too:
    1255 compared, 1255 matched, 0 differed; the last 1255 in a row matched
GATE PASSED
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
  Java 1.1 as a service answered, and Python 1.0 was asked too:
    1200 compared, 1200 matched, 0 differed; the last 1200 in a row matched
GATE PASSED
```

### Step 3b: Retire Python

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
Rebuilding and restarting the app with the pricing module inside (a running app can't take in new code)
Step 4a is up. Running: app java-pricing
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
***************************

Description:

pkg:amorphic/pricing-calc@1.1?lang=java can't run inside the app: this build of the app doesn't have the pricing module in it. ./demo step 4 rebuilds the app with it (-PfoldIn=true).
```

Going back works too: `./demo step 3b` after step 4 puts the remote binding back, rebuilding the app without core. Moves between 4a, 4b, 4c and 4 are live.

```bash
./demo down
```

## Switching without a restart

The app holds its routing behind one reference. A new address table is resolved and checked first, then swapped in, so requests never see a half-applied table. Each applied table is a new **generation**, and evidence restarts with it. A comparison that was still running under the old table when the switch happened carries the old generation, and is dropped instead of being counted against the new one.

In one run, the app container starts once in step 0 and keeps running through steps 1, 1b, 2 (10% and 50%), 3 and 3b: address tables 2 to 7. Going from 10% to 50% is a new table too.

The one step change that can't be made live is bringing the module in (step 4a; going to 4 straight from 3b is the same), because a running app can't load code it was built without. Asking the remote-only build for a local binding is rejected, and the current routing keeps serving:

```text
$ ./demo apply addresses/stage-4.yaml
The app refused the table, and nothing has changed:
  Java 1.1 can't run inside the app: this build of the app doesn't have the pricing module in it. ./demo step 4 rebuilds the app with it (-PfoldIn=true).
Address table 10 is still in use:
  serves: Java 1.1 as a service
```

`./demo step 4` then says why it rebuilds:

```text
Rebuilding and restarting the app with the pricing module inside (a running app can't take in new code)
```

### Admin endpoints

| Endpoint | What it does |
|---|---|
| `GET /admin/address-table` | The live table, its generation, when it was applied and where it came from. |
| `POST /admin/address-table` | Apply a YAML table (`Content-Type: application/yaml`, optional `X-Table-Source` header to name it). Returns the new generation, or 400 with the reason and the routing that stayed live. |
| `POST /evidence/reset` | Clear evidence without changing the table. |

There is no authentication on these; security is out of scope for the MLP.

## Inventory

`./demo inventory` asks the app what is actually running right now. It looks at three things every time you ask:

1. **The live address table**: what each role (serve, shadow, canary) is supposed to be routed to.
2. **Who is there**: it asks each remote address in that table, and each one the catalogue gives for a version, whether it is well (`/health`) and which version it is (`/meta`).
3. **`/evidence`**: how many calls have been served and compared under the current table.

It also says which versions of the spec each running version [has shown that it meets](#what-each-version-has-shown-that-it-meets).

It also looks by itself every five seconds, and notes what changed in `.run/records/bindings.jsonl`: which version answered where, and when one stopped answering. So a version that has gone is still on record.

From that record it says where each version that runs as a service stands:

| | What it means |
|---|---|
| **expected** | It is being started, and hasn't answered as itself yet |
| **confirmed** | It answers, and says it is this version. Only then does it count as running |
| **lost** | It was confirmed, and has stopped answering |
| **failed** | It didn't start, or come back, in the time allowed |
| **ended** | Another version answers there now, or it was stopped on purpose |

`./demo` tells the inventory before it starts a service or stops one (`POST /inventory/notices`). Otherwise, switching Python off at step 3b would look like a fault. If you stop a service yourself, nobody has told it, so the version is *lost*, and *failed* if it isn't back within a minute. What runs inside the app isn't listed, as there is nobody separate to ask.

### When a service doesn't start

`./demo` waits until the inventory says that the new version is *confirmed*, and only then changes the table. If it fails instead, `./demo` starts it again. How long to wait and how many times to try are in the catalogue, in the template for a service in a container (`pkg:template/container-service`): three minutes, and two more tries. So a service that never starts takes about nine minutes to give up on. When the tries run out, `./demo` stops, and the table stays as it was.

In this run the template had been changed to 20 seconds, and Java 1.0 was killed each time it started, on the way to step 1:

```text
java-pricing hasn't answered as itself yet. Still waiting, for as long as its template allows.
java-pricing: it didn't answer as itself within 20 seconds of being deployed. Starting it again, as its template allows.
java-pricing hasn't answered as itself yet. Still waiting, for as long as its template allows.
java-pricing: it didn't answer as itself within 20 seconds of being deployed, tried again once. Starting it again, as its template allows.
java-pricing hasn't answered as itself yet. Still waiting, for as long as its template allows.
demo: java-pricing: it didn't answer as itself within 20 seconds of being deployed, tried again 2 times. Its template allows no more tries, so this is for you to look at: ./demo logs java-pricing. Nothing has changed for callers.
```

Java 1.1 was then killed only the first time, on the way to step 1b. The second try worked, and `./demo inventory` says so:

```text
Where each version stands (a service counts as running only while it answers and says which version it is):
  Java 1.0 at http://java-pricing:8080: ended since 2026-12-23 11:11:45, Java 1.1 was deployed there before it answered
  Java 1.1 at http://java-pricing:8080: confirmed since 2026-12-23 11:12:08, it answers as itself, tried again once
  Python 1.0 at http://py-pricing:8000: confirmed since 2026-12-23 11:10:43
```

- **Before the app is up there is no inventory to ask,** so the first services get 60 seconds, a limit of `./demo`'s own, and no second try.
- **Only a deployment is tried again.** If a running service is lost later, starting it again is up to you.

It compares what it finds with **`catalogue.yaml`**, the hand-edited log of every version and where it may run, and reports **ready** or **not ready**, with the reasons.

The catalogue lists two kinds of entry. **Capabilities** do the business work and are routed by the address table: pricing-calc 1.0 in Python, and 1.0 (withdrawn) and 1.1 in Java. **Tooling** runs the system itself: the catalogue (this file), the inventory, and the governor. The address table can route the inventory and governor too (see [Where the tooling runs](#where-the-tooling-runs)), and then the inventory reports them like any routed address. With no entry they run in-process in the app, and the inventory says so. The catalogue is a file.

**Ready** means all three of these are true:

- every remote address in the table answers `/health`, and is the version the table says;
- the evidence belongs to the table that's live now (it didn't change mid-look);
- there are at least 100 evidence records (`amorphic.inventory.min-evidence`), enough to judge.

**Problems** are mismatches between the table and the catalogue, such as a withdrawn version still being routed. They are reported, not acted on. Only one kind affects readiness: a different version answering at an address, because the evidence may then be about something else. The [governor](#governor) reads both: it proposes nothing until the inventory is ready, and it replaces a withdrawn version first.

### What `/health` is for

Every service in the demo answers `GET /health` with `{"status":"ok"}`. It does no work; it only proves the service is running and can take requests. The address table says what *should* be running. `/health` tells the inventory what *is*, the way knocking on a door tells you more than reading the floor plan.

- **Answers with 200**: the service is **UP**, and the inventory records how long it took.
- **No answer, an error, or no answer within 2 seconds**: it is **DOWN**, with the reason.
- **A `local` binding**: nothing to knock on, because it runs inside the app. It is **IN PROCESS**, and up whenever the app is.

Two reasons for checking this way rather than asking Docker. First, it works the same whether the inventory runs inside the app or as its own service later. Second, it is safe: a `/health` call can only ask, while access to Docker would let a container control the whole machine. It also tests what matters. A container can be "running" while the service in it has crashed or is still starting, but `/health` only answers once requests can be served. `./demo step` uses the same check to wait for new services before routing to them.

### Captured output

Step 1, after 1,200 quotes and an account report, and after `./demo answer` has published version 1.1 of the spec:

```text
Inventory: READY  (address table 2, from stage-1.yaml)

Where calls go, and whether each part answers its health check:
  serve    Python 1.0 as a service: answers (4 ms), as py-pricing-v1.0
  shadow   Java 1.0 as a service: answers (6 ms), as java-pricing-v1.0

Where each version stands (a service counts as running only while it answers and says which version it is):
  Python 1.0 at http://py-pricing:8000: confirmed since 2027-01-02 16:38:00
  Java 1.0 at http://java-pricing:8080: confirmed since 2027-01-02 16:38:03

Which versions of the specification each one meets, shown by sending it their test cases:
  Java 1.0: meets 1.0 (11 of 11 right), but not 1.1 (11 of 12 right, wrong: 732.98 GBP to USD)
  Python 1.0: meets 1.0 (11 of 11 right) and 1.1 (12 of 12 right)

Evidence since address table 2 went live (100 calls are needed): 1202 answered
  Python 1.0 compared with Java 1.0 as a service: 1202 answers, 330 differed
    what they ran on: pkg:topology/account-value?hash=00fbfae91dd41e08785acde35ec1c0c771724f6dd64f8d2ff64dbf2a0b7627b2
  quote@1.0 as a whole: 1200 results, 329 differed
  account-value@1.0 as a whole: 1 results, 1 differed
Catalogue: change 37, inside the app, from catalogue.yaml, up to date
  also read, as it points there: the workshop, at change 2

In the catalogue, the work:
  Python 1.0: in use as serve (version 1.0 is deprecated, but this meets 1.1 too)
  Java 1.0: in use as shadow (version 1.0 is deprecated: use 1.1)
  Java 1.2: planned, not built yet (after 1.1 has served for a while)  (from the workshop)
  positions 1.0: inside the app (always)
  sum 1.0: inside the app (always)
  batch-convert 1.0: not in the address table

In the catalogue, the parts that look after the system (the tooling):
  catalogue 1.0: withdrawn: not to be used
  catalogue 0.1: inside the app (the default: the address table has no entry for it)
  inventory 0.1: inside the app (the default: the address table has no entry for it)
  governor 0.1: inside the app (the default: the address table has no entry for it)
```

Step 3b with the Java service stopped by hand (`docker compose stop java-pricing`). The table still sends calls to it, but its health check gets no answer, so the inventory says why it isn't ready:

```text
Inventory: NOT READY  (address table 1, from /config/addresses.yaml)

Where calls go, and whether each part answers its health check:
  serve    Java 1.1 as a service: NO ANSWER: cannot connect (nothing answered the connection)

Where each version stands (a service counts as running only while it answers and says which version it is):
  Java 1.1 at http://java-pricing:8080: lost since 2026-12-23 10:47:41, cannot connect (nothing answered the connection)
...
Not ready because:
  - Java 1.1 (serve, http://java-pricing:8080) isn't answering its health check: cannot connect (nothing answered the connection)
```

A minute later it says *failed* in place of *lost*: `it didn't come back within 1 minute`. About 2 seconds after the service is started again, it answers again, and is confirmed.

The wrong version is noticed too. Here Java 1.0 has been put back by hand, while the table still says 1.1:

```text
Where each version stands (a service counts as running only while it answers and says which version it is):
  Java 1.1 at http://java-pricing:8080: ended since 2026-12-23 10:48:50, Java 1.0 answers there now
  Java 1.0 at http://java-pricing:8080: confirmed since 2026-12-23 10:48:50
...
Not ready because:
  - Java 1.1 (serve, http://java-pricing:8080) isn't there: Java 1.0 answers instead

Problems (for you to look at; nothing is done about them):
  - the serving version of pricing-calc is routed to Java 1.1, but http://java-pricing:8080 is java-pricing-v1.0, which runs Java 1.0
```

The app keeps DNS answers for 5 seconds, and failed lookups for 1 second, so a restarted container is seen quickly.

Step 4, with the module inside the app. There is no service to ask:

```text
Inventory: READY  (address table 1, from /config/addresses.yaml)

Where calls go, and whether each part answers its health check:
  serve    Java 1.1 inside the app: nothing to ask, it runs with the app

Which versions of the specification each one meets, shown by sending it their test cases:
  Java 1.1: meets 1.0 (11 of 11 right) and 1.1 (12 of 12 right)

Evidence since address table 1 went live (100 calls are needed): 1200 answered
```

`./demo inventory --json` (or `GET /inventory`) returns the full snapshot. If the inventory can't observe at all, it returns 503 with the reason.

## Asking for a version

`/quote` goes where the address table says. `./demo ask` is for a caller that needs something in particular. It turns the words into an address, such as `pkg:amorphic/pricing-calc?lang=python`, and the app asks the [Concierge](../../../framework/concierge/README.md) which running version meets it. The app plays the caller: it goes where it is sent, and makes the call itself.

What you get when all the steps are brought up in order:

| At step | `ask any` | `ask python` | `ask java` |
|---|---|---|---|
| 0 | Python 1.0 | Python 1.0 | No: none is running |
| 1b | Python 1.0 | Python 1.0 | No: 1.1 is on trial, and 1.0 is withdrawn |
| 2 | Python 1.0 | Python 1.0 | No: 1.1 is on trial |
| 3 | Java 1.1 | Python 1.0 | Java 1.1 |
| 3b, 4a | Java 1.1, as a service | No: it was stopped on purpose | Java 1.1, as a service |
| 4 | Java 1.1, inside the app | No: it was stopped on purpose | Java 1.1, inside the app |

At step 3, captured on 2 January 2027:

```text
$ ./demo ask python 100
Asked for: pkg:amorphic/pricing-calc?lang=python

Use Python 1.0 as a service, at http://py-pricing:8000
  why: it is the only one running that meets the request

Why not the others:
  Java 1.0 isn't Python
  Java 1.1 is the one serving now, but isn't Python
  Java 1.2 isn't Python

The app went there itself: 100 GBP is 125.00 USD, from Python 1.0.
This call isn't counted as evidence.
```

- **A warning comes with a version whose spec is deprecated,** in a line that starts with *careful*. Python was built for such a spec, but gets no warning, because it [has shown that it meets 1.1 too](#what-each-version-has-shown-that-it-meets).
- **On trial or not.** A version may be used once it has served everyone, at the place where it runs. The app reads that from the table in use and the record of decisions. If you go straight to step 3 after `./demo down`, Python has never served as far as the record knows, so it counts as on trial.
- **If the version has gone by the time of the call,** the app asks once more. If that fails too, it says so. It checks that who answers is who it was sent to.
- **If a service was stopped without telling anyone,** the answer says that it has stopped answering. If the inventory can't be reached, the answer is that the Concierge can't tell.
- **None of this is evidence.** The governor doesn't count these calls.
- **Each answer is on record** in `.run/records/concierge.jsonl`: who asked, for what, and where they were sent.
- **The endpoint** is `GET /ask?wanted=<address>&amount=…&from=…&to=…&caller=…`. A no is a normal answer (200). It is 503 when the Concierge can't tell, and 502 when the version couldn't be reached.

## Governor

The governor looks at what the inventory observes, applies the rule table in [`governor-rules.yaml`](../run/governor-rules.yaml), and proposes the next address table, with the rule and the evidence behind it. **It applies nothing that a human hasn't approved:** each proposal on its own, or [a whole move](#approving-a-whole-move) at once.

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
| `hold-until-it-meets-the-newest` | the version on its way in gets a test case of the newest spec wrong (it waits, if it hasn't been sent them yet) | | hold |
| `hold-on-deprecated` | the version on its way in was built for a spec that is deprecated, and hasn't shown that it meets a newer one | | hold |
| `hold-on-mismatch` | any comparison disagrees | | hold |
| `start-shadow` | a serving version alone, and the catalogue has one to bring in: what you asked for, or one for a newer spec than the serving one meets | | shadow the newest version |
| `shadow-to-canary` | the shadow is the version to bring in | 1000 | canary at 10% |
| `raise-canary` | a canary below 50% | 100 | canary at 50% |
| `promote` | a canary at 50% or more | 1000 | canary becomes serving version, old serving version becomes shadow |
| `retire-shadow` | the shadow is the version to be replaced | 1000 | stop shadowing |
| `shadow-in-process` | a remote serving version alone, nothing newer, catalogue allows local | | redeploy the app with the module inside, as a local shadow of the service |
| `in-process-to-canary` | the module inside the app shadows the service, same version | 1000 | the module as canary at 10% |
| `retire-service` | the module inside the app serves, the service shadows it | 1000 | stop the service |
| `withdraw-old-spec` | nothing else to do, and a deprecated spec that nothing running was built for | | withdraw the spec |

When two versions disagree, a hold also offers the requests that no test case covers, with both answers: up to three, and those asked most often first.

`raise-canary` and `promote` also carry the module in-process from 10% to serving (step 4c). The bar for raising the canary is 100, not 1000, because at 10% only about one call in ten is compared.

### Approving a whole move

A proposal that starts a version answering customers, or gives it more of them, is one step of a longer move: a canary at 10%, at 50%, then serving. `./demo propose` says what the whole move would be, and `./demo approve --whole-move` approves all of it. From then on the app asks the governor every second to carry on (`CarryingOn`, `POST /governor/carry-on`). The governor makes the next step when its rule matches and its gate is met, exactly as if it were proposing it.

It is an approval in advance, kept in the record of decisions, so a restart of the governor doesn't lose it. It rests on the version, where it runs, the rules (those that make the steps, and those that hold), and the table that the last step led to. The governor ends it:

| When | Why |
|---|---|
| the version serves everyone | the move is finished |
| one answer differs, whatever the rules say about it | the evidence no longer supports it |
| the version is withdrawn in the catalogue | it may not be used |
| `governor-rules.yaml` is edited in a way that matters | it isn't what was approved |
| a table is applied any other way: by hand, by a restart, or by approving a step on its own | it isn't the same move any more |

A person ends it with `./demo take-back`. However it ends, where calls go stays as it is. A canary that disagrees goes on answering its share until a person changes that, as it always has.

Only one whole move is approved at a time. These are never part of one: bringing the module in (it needs the app redeployed), switching a service off, starting a shadow, and anything about a recipe.

Two things only a human does:

- **Step 1, and saying what is right.** The story starts Java 1.0 by hand, with `./demo step 1`. When it disagrees with Python, the governor holds and offers the requests, but it never chooses between the answers.
- **The governor's and inventory's own entries.** The governor may never propose a change to either; every proposal is checked, and checked again before it is applied. Only a human can change them, with `./demo tooling` or `./demo apply`.

### Captured run

Step 1 is set up by hand, then `./demo answer` and `./demo release` say what is right and bring the fix. From then on there is only `./demo traffic`, `./demo propose` and `./demo approve`.

Before there is any traffic, and again straight after every approval, the governor waits for the inventory to rebuild its picture:

```text
Waiting: the governor won't propose yet
  - only 0 of the 100 calls needed have been answered since address table 2 went live
```

In step 1, the comparison finds the difference, and the governor holds ([the guide](guide.md#part-2-let-the-governor-propose) shows both holds). After the release, the withdrawn-shadow rule comes before the hold rules, so it proposes the replacement:

```text
Proposal g1-replace-withdrawn-shadow
  asked for: "The pricing should be in Java" (you)
  why:       A person withdrew the version being compared, so it may not be used. Compare the newest version instead.
  rule:      replace-withdrawn-shadow
  seen:
    - Python 1.0 vs Java 1.0 as a service: 340 of 1200 answers differed
    - outcome quote@1.0: the shadow's result differed in 340 of 1200; the last time, {"currency":"USD","amount":"272.62"} was served and the shadow gave {"amount":"272.63","currency":"USD"}
  leads to:  step 1b

Proposed change:
--- live (address table 1)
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
Switched without restarting the app. This is address table 2.

Now running: app py-pricing java-pricing  (step 1b)
```

The approval brought Java up as `amorphic/pricing-calc-java:v1.1` before switching the routing. Each later step went the same way:

| From | Proposal | Evidence behind it | Approved to |
|---|---|---|---|
| 1b | `g3-shadow-to-canary` | 2633 answers in a row matched (1000 needed) | step 2, canary 10% |
| 2 at 10% | `g4-raise-canary` | 333 answers in a row matched (100 needed) | step 2, canary 50% |
| 2 at 50% | `g5-promote` | 2645 answers in a row matched (1000 needed) | step 3 |
| 3 | `g6-retire-shadow` | 2638 answers in a row matched (1000 needed) | step 3b; Python stopped |
| 3b | `g7-shadow-in-process` | serving alone, nothing newer, may run local | step 4a, app redeployed |
| 4a | `g1-in-process-to-canary` | 2596 answers in a row matched (1000 needed) | step 4b, the module serves 10% |
| 4b at 10% | `g2-raise-canary` | 113 answers in a row matched (100 needed) | step 4b at 50% |
| 4b at 50% | `g3-promote` | 1005 answers in a row matched (1000 needed) | step 4c |
| 4c | `g4-retire-service` | 2708 answers in a row matched (1000 needed) | step 4; the Java service stopped |

(From the tour's run, where a steady stream of quotes runs alongside. There the three steps from 4a to 4c were made under one approval, of the whole move. The table's number starts again at 1 when the app is restarted.)

**A stale approval is refused.** A proposal was made, a table was then applied by hand, and the old proposal was approved:

```text
Not applied: the address table has changed since this proposal was made (it was number 7, and is now number 8). Ask for a new one.
```

Bringing the module in, approved:

```text
Approved g7-shadow-in-process. The app has to be rebuilt first:
  This runs pricing-calc inside the app, and the running app wasn't built with it. Rebuild and restart the app with it inside, then apply this table (./demo approve does both).
...
Rebuilding and restarting the app with the pricing module inside (a running app can't take in new code)
Step 4a is up. Running: app java-pricing
```

Every decision is on record (`./demo decisions`, or `GET /decisions` for the JSON lines in `.run/records/decisions.jsonl`), oldest first:

```text
  2027-01-02 16:53:34  the tour approved g7-shadow-in-process (rule shadow-in-process), which needs the app redeployed
      why:       One version answers everyone, there is nothing newer, and it may run inside the app. Restart the app with it inside, and compare it with the service before it answers anyone.
      result:    step 4a, once the app is redeployed
  2027-01-02 16:53:42  the app was redeployed for g7-shadow-in-process, as the tour approved
      result:    step 4a (address table 1)
  2027-01-02 16:53:57  the tour approved a whole move
      what:      Let Java 1.1 inside the app answer 10% of calls, then 50%, then every call. Each step needs its own evidence first, and one answer that differs ends the approval.
  2027-01-02 16:53:57  the system made g1-in-process-to-canary, as the tour approved in advance (rule in-process-to-canary)
      why:       The module inside the app has given the same answer as the service enough times in a row. Let it answer a few customers.
      evidence:  right on 12 of 12 test cases of version 1.1 of the specification; 2596 answers in a row matched, and none differed (1000 are needed)
      result:    step 4b (address table 2)
```

The name comes from `DEMO_APPROVER` (the tour sets it to `you`, or to `the tour` with `--no-pause`, when nobody is asked), or your login name. A table the app is deployed with, rather than sent, is recorded by the app once it is up: by hand (`./demo step 4a`, or the first step after `./demo down`), or as the outcome of an approval that needed the redeploy.

After step 4, once version 1.0 of the spec is withdrawn too:

```text
No proposal
  there is no move to make. pricing-calc: Java 1.1 answers everyone, inside the app, so it has nowhere further to go
```

### Governor endpoints

| Endpoint | What it does |
|---|---|
| `POST /governor/proposals` | Look at the system now and propose. Returns `status`: `proposed`, `waiting`, `holding` or `no-change` (503 `unavailable` if it can't look). |
| `GET /governor/proposals/{id}` | A pending proposal, or 404. |
| `POST /governor/proposals/{id}/approve` | Apply it live (`applied`, with the new generation), or 409 with `needs-rebuild` (and how) or `rejected` (and why). `?wholeMove=true` approves the rest of its move too, if the proposal has a `wholeMove`. |
| `POST /governor/carry-on` | Make the next step of the whole move that is approved, if its evidence is in. Returns `status`: `nothing-approved`, `waiting`, `moved` or `ended`. |
| `POST /governor/take-back` | Take back the approval of a whole move (`ended`, or `nothing-approved`). |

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
- **The inventory service** observes exactly what the in-process one does. It reads the app's `/admin/address-table`, `/evidence` and `/catalogue` over HTTP and probes `/health`, so it sees the catalogue at the same change as the app. It goes on from the same record as the app's, and only the one in use writes to it.
- **The governor service** asks the app's `/inventory` (which the app routes to wherever the inventory is) and `/catalogue`, and sends approved tables to the app's `/admin/address-table`. Its pending proposals live in the service, so moving the governor drops them; they would be stale anyway, because moving it is a new table.
- All three answer `/health`, so the inventory checks them like any remote address. A tooling service that is down holds readiness back, and the error says which hop failed.
- Every call hands on its deadline, so a chain of remote calls finishes within the caller's time.

### Captured run

Step 1b, all three moved out:

```text
$ ./demo tooling remote
Address table change (1b -> tooling: catalogue remote, inventory remote, governor remote):
--- active (1b)
+++ tooling: catalogue remote, inventory remote, governor remote
@@ -6,3 +6,15 @@
     shadow:
       address: pkg:amorphic/pricing-calc@1.1?lang=java
       binding: { type: remote, url: http://java-pricing:8080 }
+  catalogue:
+    serve:
+      address: pkg:amorphic/catalogue@0.1?lang=java
+      binding: { type: remote, url: http://catalogue:8080 }
+  inventory:
+    serve:
+      address: pkg:amorphic/inventory@0.1?lang=java
+      binding: { type: remote, url: http://inventory:8080 }
+  governor:
+    serve:
+      address: pkg:amorphic/governor@0.1?lang=java
+      binding: { type: remote, url: http://governor:8080 }

Starting tooling services: catalogue inventory governor

Switching to the new table (tooling: catalogue remote, inventory remote, governor remote)
Switched without restarting the app. This is address table 2:
  serves: Python 1.0 as a service
  shadow: Java 1.1 as a service, asked too and only compared
This is a new address table, so evidence starts again: the governor waits for fresh evidence before proposing.
```

After 150 calls the inventory service reports itself and the others like any other part:

```text
Inventory: READY  (address table 2, from tooling: catalogue remote, inventory remote, governor remote)

Where calls go, and whether each part answers its health check:
  serve    Python 1.0 as a service: answers (19 ms), as py-pricing-v1.0
  shadow   Java 1.1 as a service: answers (8 ms), as java-pricing-v1.1
  serve    catalogue 0.1 as a service: answers (21 ms), as catalogue-v0.1
  serve    inventory 0.1 as a service: answers (19 ms), as inventory-v0.1
  serve    governor 0.1 as a service: answers (12 ms), as governor-v0.1

Where each version stands (a service counts as running only while it answers and says which version it is):
  catalogue 0.1 at http://catalogue:8080: confirmed since 2026-12-23 10:46:08
  inventory 0.1 at http://inventory:8080: confirmed since 2026-12-23 10:46:08
  governor 0.1 at http://governor:8080: confirmed since 2026-12-23 10:46:08
  Python 1.0 at http://py-pricing:8000: confirmed since 2026-12-23 10:46:01
  Java 1.1 at http://java-pricing:8080: confirmed since 2026-12-23 10:46:01
```

`./demo propose` then goes to the governor service, and what it proposes leaves the tooling's entries unchanged.

With the inventory service stopped, nothing pretends. Each hop is named:

```text
$ ./demo inventory
Inventory unavailable: inventory at http://inventory:8080: cannot connect (nothing answered the connection)
$ ./demo propose
The governor couldn't look at the system: inventory unavailable: inventory at http://app:8080: inventory at http://inventory:8080: cannot connect (nothing answered the connection)
```

Then with only the inventory outside (`./demo tooling local`, `./demo tooling remote inventory`), the app was rebuilt with the pricing module inside (`./demo step 4`). The inventory stayed where it was:

```text
Inventory: READY  (address table 1, from /config/addresses.yaml)

Where calls go, and whether each part answers its health check:
  serve    Java 1.1 inside the app: nothing to ask, it runs with the app
  serve    catalogue 0.1 inside the app: nothing to ask, it runs with the app
  serve    inventory 0.1 as a service: answers (10 ms), as inventory-v0.1
  serve    governor 0.1 inside the app: nothing to ask, it runs with the app

Where each version stands (a service counts as running only while it answers and says which version it is):
  catalogue 0.1 at http://catalogue:8080: ended since 2026-12-23 10:46:09, stopped on purpose: nothing is sent there any more
  inventory 0.1 at http://inventory:8080: confirmed since 2026-12-23 10:46:24
  governor 0.1 at http://governor:8080: ended since 2026-12-23 10:46:10, stopped on purpose: nothing is sent there any more
  Python 1.0 at http://py-pricing:8000: ended since 2026-12-23 10:46:22, stopped on purpose: nothing is sent there any more
  Java 1.1 at http://java-pricing:8080: ended since 2026-12-23 10:46:22, stopped on purpose: nothing is sent there any more
```

## The catalogue

Everything asks the catalogue what exists: routing (which versions there are, where each may run, how it is reached), the composer (each outcome's recipe), the inventory and the governor. The catalogue is a part like the inventory and governor (spec 05): it has an address, `pkg:amorphic/catalogue@0.1?lang=java`, and an address-table entry, `local` (in-process in the app, the default) or `remote` (the catalogue service). `catalogue.yaml` is its store.

- **A log of changes.** `catalogue.yaml` is a list of changes, in order. A change names an entry by its address and sets some of its **aspects**: where a version may run (`placement`), how it is reached (`access`), its `contract`, who may have it (`visibility`), whether it is withdrawn (`lifecycle`); a capability's `about`, an outcome's `recipe`, a schema's `content`. Changes are numbered from 1, and the catalogue's **version is the number of the last change**, so "version 28" means "as of change 28", and the file reads as the catalogue's history: Java 1.0 is added near the top, and in the running copy it is withdrawn further down, with the reason.
- **The definition is in the catalogue too.** Which aspects each kind of entry may have is itself an entry, a definition (`pkg:definition/version@1.0`), and each aspect's schema is a schema entry; every change is checked against them. They come built in, and a change can add a schema and a later definition naming a new aspect, so the catalogue can say something new about its entries without new code.
- **Readers ask, and keep the answers.** A reader asks the catalogue a lookup: an address at any rung, who is asking and what for ("the recipe for `pkg:outcome/quote`, to serve"). The catalogue answers with the entries that match and that the caller may see, and its choice. The app keeps each answer in its cache (`CatalogueCache`), so a quote doesn't wait on the catalogue once its recipe has been asked for. Every answer carries the catalogue's change number. A lookup can ask for only some aspects: routing asks only for a version's `access`. The inventory, the governor and the planner need everything, so they read the listing (every capability and its versions); the handshake reads the policy (`accept-undeclared`). The inventory and governor services read the listing from the app's `GET /catalogue`, so all three agree on the version.
- **Changes are announced, naming what changed.** The catalogue checks its file every second. When changes are added, it sends a change event to its subscribers naming the addresses that changed, and the app marks only the answers those touch (a new version counts against the ranges that would now include it). They are asked again when next wanted. Every 5 seconds the app also renews its subscription, and the reply carries the current version, so a lost event or a restarted catalogue is put right within one renewal.
- **Append only.** Add a change at the end; never edit or remove an earlier one. To stop using a version, add a change that withdraws it. An edit that alters or removes an earlier change, that changes a published contract or a schema's file in place, or that can't be read is refused: the catalogue keeps serving what it had, sends no event, and reports the problem until the file is put right. When the catalogue became a part, its old address (`catalogue@1.0?lang=yaml`) was withdrawn, not removed.
- **If it can't be reached**, the app carries on with the answers it holds and marks its cache stale. Quotes and reports keep working; the inventory isn't ready until the catalogue answers again.

- **A second catalogue: the workshop.** `catalogue.yaml` is the published catalogue (`pkg:catalogue/published`): what is in it may be routed and offered. `workshop.yaml` is a private one (`pkg:catalogue/workshop`) where new versions and recipes are tried first, with the same rules (a log, append only, the same definitions). The published catalogue has an entry for the workshop with a `link`: it covers `pkg:amorphic/pricing-calc` and every outcome, for the caller `planner` (to serve or anything else), and for anyone asking only to compare (`uses: [shadow]`). When a lookup like that comes, the answer carries a referral, and the app asks the workshop too and puts the answers together, choosing again over both. Anyone asking to serve gets the published answer alone, so nothing in the workshop ever answers a caller. Tooling (the inventory, the governor) is always referred, so the inventory lists the workshop's planned `pricing-calc@1.2`, marked "(from pkg:catalogue/workshop)". The link names the workshop, not where it runs: the app knows that (in-process, for now). The app subscribes to every catalogue it reads from, so a change to the workshop reaches it like any other.
- **The planner writes to the workshop.** `./demo plan quote` asks the planner for a plan for a problem in `problems.yaml` (what is held, what is wanted, in the terms of the contracts `pricing-calc`'s versions now carry), over the catalogue and what is running. It turns the plan into a recipe and adds it to the workshop as the next version of the outcome (`pkg:outcome/quote@1.1`), visible only to the planner and naming its plan. Only the planner and the governor may add to the workshop, and only the governor to the published catalogue, on a human's approval. An addition is checked by the same rules as a hand edit, and the same plan again adds nothing. Because both catalogues are written to, the app and the catalogue service work on copies, `.run/records/workshop.yaml` and `.run/records/catalogue.yaml` (with its `schemas/`), made when a step first comes up and kept until `./demo down`. Edit those copies by hand to see a change reach the app.

- **A workshop recipe runs in shadow.** The planner's recipe starts private to it. Widening it to shadow is a change appended to the workshop setting `visibility: { stage: shadow }`: the governor proposes it (below), or `./demo widen quote@1.1 shadow` makes it by hand. From then on, for every quote the composer asks for the outcome twice, to serve and to compare (callers ask for `pkg:outcome/quote@1.*`, a major). To serve it gets the published `quote@1.0`; to compare, the link refers it to the workshop too, and it gets `quote@1.1`. Once 1.0 has answered, 1.1 runs in the background on the same input, as a plan of its own (its own request and topology, naming its plan), and its result is counted against the answer the caller got, never returned.

- **The governor proposes widening and publishing; a human approves each.** Once no version of a capability needs moving, the governor looks at the recipes the planner made in the workshop, each newer than the recipe serving its outcome, with four rules in `governor-rules.yaml`. A recipe still private to the planner: propose widening it to shadow (`shadow-new-recipe`). A recipe in shadow whose results have matched the served recipe's on 100 requests, none differing: propose publishing it (`publish-recipe`), naming the calls a run of each made. Any differing: hold (`hold-recipe-on-mismatch`). Making more calls on average than the served recipe: hold (`hold-costlier-recipe`), however well it matches. A proposal like this changes a catalogue, not the address table. Approving the widening appends it to the workshop; approving the publication appends the recipe to the published catalogue (where the table puts it: in the app, or on the catalogue service through `POST /changes`) for everyone, and from then on callers asking for `quote@1.*` are served it. Before appending, the governor checks the recipe is still where it was when proposed.

### Captured run: story 2, a cheaper account report

The account report's hand-written recipe makes one conversion call per holding not in the report's currency. `batch-convert@1.0` converts a list in one call (in-process, once pricing-calc-core is inside the app), and with contracts for it, positions and sum, the planner plans `account-value` in three steps. At step 4 (before step 4a the planner answers no plan, naming `batch-convert` as what would make one):

```text
$ ./demo plan account-value
Planning account-value, from the steps the catalogue lists (change 39) and what is running now:
  starts from:  account, currency (target)
  has to give:  amount (total)
  running now:  batch-convert 1.0, catalogue 0.1, governor 0.1, inventory 0.1, positions 1.0, pricing-calc 1.1 (java), sum 1.0

The plan has 3 steps (pkg:plan/account-value?hash=17a9f53f753d…):
  1. positions 1.0
  2. batch-convert 1.0
  3. sum 1.0

Added to the workshop as the recipe account-value@1.1 (the workshop is now at change 3). Who may see it: private to planner.
What each step is sent:
  positions (any positions 1.*): account = input.account
  batch-convert (any batch-convert 1.*): amounts = positions.positions, to = input.currency
  sum (any sum 1.*): amounts = batch-convert.amounts, currency = batch-convert.currency
```

After approving `shadow-new-recipe` and valuing `A-2002` (20 holdings, 17 not in dollars) and `A-1001` 60 times each:

```text
$ ./demo inventory | grep 'compared with account-value'
  account-value@1.0 compared with account-value@1.1: 120 results, 0 differed; calls for each, on average: 11.5 and 3.0

$ ./demo propose
Proposal g1-publish-recipe-account-value
  why:       The planner's recipe has given the same result enough times, and makes no more calls. Put it into use.
  evidence:  120 results from account-value@1.1 matched account-value@1.0's, and none differed (100 are needed); account-value@1.1 made 3.0 calls a run, account-value@1.0 11.5 calls a run
  rule:      publish-recipe
```

Once approved, `./demo report A-2002` says `"outcome": "pkg:outcome/account-value@1.1"`, the same total (978425.67), and each converted holding `"convertedBy": "pkg:amorphic/batch-convert@1.0?lang=java"`. The guide's Part 5 walks it step by step.

### Captured run: the planner adds a recipe

At step 4:

```text
$ ./demo plan quote
Planning quote, from the steps the catalogue lists (change 39) and what is running now:
  starts from:  amount, from (currency (source)), to (currency (target))
  has to give:  amount (converted, rounded-half-even)
  running now:  batch-convert 1.0, catalogue 0.1, governor 0.1, inventory 0.1, positions 1.0, pricing-calc 1.1 (java), sum 1.0

The plan has 1 step (pkg:plan/quote?hash=7cd387fd2361bcb1159f…):
  1. pricing-calc 1.1 (java)

Added to the workshop as the recipe quote@1.1 (the workshop is now at change 3). Who may see it: private to planner.
What each step is sent:
  pricing-calc (any pricing-calc 1.* (java)): amount = input.amount, from = input.from, to = input.to
```

Asked again, it found the same plan and said `Already in the workshop as the recipe quote@1.1, so nothing was added.` `./demo quote 100` still answered 125.00 USD from the published recipe. The inventory showed:

```text
Catalogue: change 39, inside the app, from catalogue.yaml, up to date
  also read, as it points there: the workshop, at change 3
...
  Java 1.2: planned, not built yet (after 1.1 has served for a while)  (from the workshop)
```

At step 1b, where Python 1.0 and Java 1.1 both run, the planner chooses Python 1.0 (every plan is one step, and the planner counts only steps for now), which is a different plan. At step 1, before spec 1.1 is there, it finds no plan: nothing in the catalogue says yet that it gives an amount that is `rounded-half-even`.

### Captured run: the governor publishes the planner's recipe

At step 4, after `./demo plan quote` and 120 quotes (the inventory needs 100 calls before the governor looks):

```text
$ ./demo propose
Proposal g1-shadow-new-recipe-quote
  why:       The planner has made a new recipe. Run it beside the one in use and compare the results. Nobody is given its answer yet.
  rule:      shadow-new-recipe

Proposed change to the workshop:
  run quote@1.1 beside quote@1.0 on every request, and only compare it (it moves to stage shadow in the workshop)
  It adds one change to the catalogue, setting quote@1.1's visibility.

Nothing changes until a human approves it:  ./demo approve g1-shadow-new-recipe-quote

$ ./demo approve
Approving g1-shadow-new-recipe-quote
Done. This is change 4 in the workshop:
  run quote@1.1 beside quote@1.0 on every request, and only compare it (it moves to stage shadow in the workshop)

$ ./demo propose
Waiting: the governor won't propose yet
  - 100 results from quote@1.1 have to match quote@1.0's, with none differing, before the next move. So far 0 have (rule publish-recipe)
```

After `./demo traffic --requests 120`:

```text
$ ./demo propose
Proposal g1-publish-recipe-quote
  why:       The planner's recipe has given the same result enough times, and makes no more calls. Put it into use.
  evidence:  120 results from quote@1.1 matched quote@1.0's, and none differed (100 are needed); quote@1.1 made 1.0 calls a run, quote@1.0 1.0 calls a run
  rule:      publish-recipe

Proposed change to the published catalogue:
  put quote@1.1 into use for everyone, in the published catalogue: callers asking for quote@1.* get it instead of quote@1.0
  It adds one change to the catalogue, setting quote@1.1's about, recipe, visibility, plan.

Nothing changes until a human approves it:  ./demo approve g1-publish-recipe-quote

$ ./demo approve
Approving g1-publish-recipe-quote
Done. This is change 40 in the published catalogue:
  put quote@1.1 into use for everyone, in the published catalogue: callers asking for quote@1.* get it instead of quote@1.0
```

`.run/records/catalogue.yaml` ended with change 40, `entry: pkg:outcome/quote@1.1` at `visibility: { stage: everyone }` with its plan. The quotes after it were served by the planner's recipe: every call record named `pkg:plan/quote?hash=7cd387fd…` (before, the served calls named no plan and the shadow's did). `./demo propose` then had one thing left, which was to withdraw version 1.0 of the spec.

### Captured run: the planner's recipe in shadow

At step 4, after `./demo plan quote`:

```text
$ ./demo widen quote@1.1 shadow
quote@1.1 is now at stage shadow in the workshop
```

Then 20 quotes (`./demo quote 100`), each still answered by the published recipe:

```text
$ ./demo inventory
...
Evidence since address table 1 went live (100 calls are needed): 20 answered
  quote@1.0 compared with quote@1.1: 20 results, 0 differed; calls for each, on average: 1.0 and 1.0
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

Its calls, with envelope ids cut short. The tour's report at step 1 and this one ran on the same topology. Each wrote six records: the outcome request (caused by the caller's request id), then positions, two conversions, the total, and the total again on the shadow's answers, each caused by the outcome request:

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

The demo's folder, `demos/pricing/`:

| Path | Contents |
|---|---|
| `README.md` | The short page. |
| `docs/` | The story, the article, the guide, this page, and the pictures. |
| `run/` | What a run uses: the commands, settings, data and scripts. |
| `app/` | The app that needs prices, in Java. |
| `services/python/`, `services/java/` | The two pricing services. |

What is in `run/`:

| Path | Contents |
|---|---|
| `demo` | The step switcher and demo commands. |
| `compose.yaml` | One compose file for all steps, including the catalogue, inventory and governor services. `./demo` chooses which services run. |
| `addresses/stage-*.yaml` | One address table per step, with no comments, so `./demo diff` shows only the real change. |
| `catalogue.yaml` | Every capability and tooling version, where it may run, and whether it is withdrawn or planned; the outcomes callers can ask for, each with its recipe; the schemas. The catalogue's store: a log of changes, edited by hand by adding a change at the end (never editing an earlier one), checked every second, and each change announced to readers (see [The catalogue](#the-catalogue)). |
| `accounts.yaml` | The accounts the positions capability reads: the sample account `A-1001`. |
| `instances.yaml` | Every instance the system declares before it runs: its identity, what it realises, and its handle. Edited by hand; read whenever a table is applied. |
| `governor-rules.yaml` | The governor's rule table, tried in order. Edited by hand; read on every proposal. |
| `changes/` | What the story adds to the catalogue as it goes: spec 1.1, and Java 1.1. |
| `cases/` | The test cases of each version of the spec: what to send, and the right answers. Named in the catalogue, sent to what is running, and used by the services' own tests. |
| `traffic/edge-inputs.txt` | Half-penny inputs where HALF_UP and HALF_EVEN disagree. |
| `schemas/` | The schemas the envelopes' primary aspects follow, listed in the catalogue. |
| `scripts/traffic.sh`, `scripts/gate.sh`, `scripts/tour.sh`, `scripts/tour-shortcut.sh` | The load generator, the evidence gate and the two narrated tours (`scripts/tour-lib.sh` is what the tours share). |
| `.run/` | The active step, its rendered address table, the tooling entries `./demo` adds to every table (`tooling.yaml`), the topology log (`records/topology.jsonl`), what the inventory saw (`records/bindings.jsonl`), how each version did on the test cases (`records/eval-runs.jsonl`) and what the Concierge answered (`records/concierge.jsonl`). Gitignored; `./demo down` removes it. |

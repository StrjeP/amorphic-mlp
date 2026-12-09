# Data Pipeline Demo — Plan

**Status: draft for discussion.** Nothing is built. The decisions so far are under "Decided"; the rest waits on "Questions". 9 December 2026.

A second demo in this repo, apart from the pricing tour. It builds on the same framework (`amorphic-systems/`) and has its own app, its own environment and its own storyboard. Read with `docs/planner-plan.md`, since most of the framework work here is the planner's next iterations.

## Intention

The pricing tour ends with the planner finding a cheaper way to value an account. This demo puts the planner at the centre from the start, on a problem where the waste is easy to see and was made by how the organisation is arranged, not by anyone's mistake.

A nightly data pipeline is run by four teams, one after another. Each team was set up to own its part, so each one checks the data it is handed before trusting it, and each keeps its own staging copy so it can rerun its part on its own. That is Conway's law at work: the pipeline has the shape of the org chart. The result is correct, but the same data is checked for the same things several times and copied four times.

The planner reads every team's contract and sees a shorter path. A check that confirms something already known adds nothing, and steps that each read the whole dataset can be done in one pass. It plans a bundled pipeline that crosses team lines, and the system proves it gives the same result by running it in shadow beside the current one, writing to a side output that no one reads, before it is allowed to serve. The quality evidence travels with the data as an envelope aspect, so every decision on the way records exactly what it relied on.

The reader is the person in charge, as in the pricing tour. They want the pipeline cheaper to run, with no team's report ever wrong, and they want evidence for each change, not a promise.

## What this demo shows that the pricing tour doesn't

| | Pricing tour | This demo |
|---|---|---|
| What changes | Where one capability runs | The shape of a whole pipeline |
| Who designed the new shape | People, until act 3 | The planner, from the first act |
| What is wasted | Calls and a network hop | Repeated checks, passes over the data, staging copies |
| What proves it | A shadow reply compared | A shadow output compared, and quality facts carried with the data |
| Who approves | One person in charge | Every team whose step the change replaces |

## The story, team by team

The data is a day's orders from the shops, and the end product is a daily sales report. Kept small on purpose: a few thousand rows, one machine.

- **Intake** lands the shops' files, checks every row has the expected fields, and stages the orders.
- **Cleaning** checks the fields again (it doesn't trust Intake's staging), removes duplicate orders, and stages the result.
- **Enrichment** checks for duplicates again (it doesn't trust Cleaning), joins each order to its customer and region, and stages the result.
- **Reporting** checks fields and duplicates once more (its report goes to the board), sums sales by region and day, and publishes.

Eight passes over the data, four of them checks that only confirm what an earlier team already established, and three staged copies. Every team behaves sensibly given what it can see. Nobody can see the whole.

## Storyboard sketch

Plain words, one paragraph per panel, in the manner of `docs/articles/what-this-demo-shows.md`. Pictures come later.

### Panel 1 · The pipeline as it is

Four teams in a row, each with its own checks and its own staging copy. The daily report is right, and a steady stream of nightly runs keeps it right. Each run records how many passes it made over the data and how many copies it staged: eight and three.

### Panel 2 · The planner reads the contracts

Every team's step has a contract: what it needs and what it guarantees. Cleaning's duplicate removal guarantees "the orders have no duplicates". Enrichment's join guarantees that it keeps that true. So Enrichment's own duplicate check, and Reporting's after it, guarantee nothing that isn't already held. The planner says so in one line per check, naming the team and the step that first made it true.

### Panel 3 · A shorter path

The planner plans the same report in fewer passes. Intake stays as it is: the files have to land somewhere, and its field check is the first. Duplicate removal, the join and the sum become one bundled step: one pass, no staging between. Two passes and one copy instead of eight and three. The plan was devised from the contracts. No one drew it.

### Panel 4 · Proved in shadow

The bundled pipeline runs every night beside the current one, on the same input, and writes to a side output that nothing reads. The governor compares the two reports run by run. It also checks that the quality facts the bundled run carries are the same ones the current run carries, measured on the same data.

### Panel 5 · Every team agrees

The governor proposes publishing the bundled pipeline. The proposal names the four steps it replaces and the team that owns each one, and it waits for all of them. Each approval is recorded with the evidence it was given: how many nights matched, and the quality facts on the last matching run.

### Panel 6 · Staging retired

Once the bundle serves, the team staging copies nothing reads any more are retired, one proposal each, like the Python service at the end of the pricing tour. The teams still own their logic: it runs inside the bundle, under their contracts, and a change to any of them is a new version that earns its way in the same way.

## Decided

9 December 2026, with the user:

1. **Its own demo.** Not a fourth act of the pricing tour. It has its own app, environment, `demo` script, storyboard and guide.
2. **Same repo, same framework.** It builds on `amorphic-systems/`, beside the pricing demo, and the pricing demo is not touched.
3. **The planner is the focus.** Each act shows something the planner works out, with the governor and a human as before.
4. **The framework knows nothing of the demo.** The dependency rule and the "where things belong" rule from `docs/walking-skeleton-plan.md` apply as they do to pricing. A file under `amorphic-systems/` that mentions orders, shops, teams of this story or the tour is in the wrong place. Framework tests keep using the kitchen (`planner/src/test/resources/problems/`): washing vegetables twice is the neutral example of a repeated check.

Proposed here, to confirm (see "Decisions for you"):

5. **Layout.** `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`) and `pipeline-demo-env/` (its catalogue, workshop, instances, problems, rules, sample data and `demo` script), mirroring `amorphic-demo-app/` and `amorphic-demo-env/`. Records go to `pipeline-demo-env/.run/`, never to the pricing demo's.
6. **Neutral names in the framework.** "Team" is the demo's word. The framework says owner, a plain name on a catalogue entry, as caller is today.

## What exists and what is missing

Read against the code on `main` at 6fdc4c9.

| Needed | What exists | What is missing |
|---|---|---|
| **Quality checks as contract clauses** | `Clause` is `<schema> [is <condition>]`, evaluated against `Facts`; facts held stay held (`Facts`, `Contract`). | Nothing for a plain check: `check-duplicates` requires `orders` and ensures `orders is deduplicated`. Two gaps below (several conditions on one field, and keeping a condition across a transform). |
| **A second check is visibly redundant** | The planner already never schedules an action whose ensures are all held (`Planner.search`: "would ensure nothing new"). So the planner's own plans never repeat a check. | Saying so about a recipe someone else wrote. There is no way to replay a hand-written recipe against the contracts and get "step X ensures nothing new: `orders is deduplicated` was ensured by step Y". This is the headline, and it is small. |
| **Several conditions on one field** | One clause per field (`Contract`), and the planner plan defers "proved and covered" to conditions as expressions. | A dataset that is deduplicated *and* has every field. Either a field carries a set of conditions, or conditions become expressions now. |
| **A condition kept across a transform** | Facts are per schema and never go away. A transform ensures a new schema with whatever conditions its contract names. | A way to say "the join keeps every condition its input had", rather than listing them. Without it, every transform's contract must repeat the conditions, and a contract that forgets one is exactly the trust gap that made the teams re-check. Meyer's frame rule: a `keeps` clause. |
| **Plans shaped as graphs** | A recipe's steps are a list, but each step's `with` can name any earlier step, so the data flow is already a graph. `PlanRecipe` works out each input's source. | Showing the plan as a graph; running steps that don't depend on each other at the same time; wants that come from more than one step (`PlanRecipe` needs every want from the last step). The pipeline's two inputs (orders and customers) are the first real need. |
| **Composed (bundled) actions** | Listed as planner iteration 3, with the rule: requires what the parts require that no earlier part ensures, ensures everything they ensure. | All of it: the derived contract, the bundle's own address and version, its cost, and something that runs it. |
| **Cost in passes and staging** | `Planner.stepCost` is 1 and `estimate` 0, with a note that iteration 2 changes only those. Story 2 counts calls per run (`Run.calls()`, `outcomes[].cost`). | A cost aspect on catalogued versions (passes over the data, copies written), the planner reading it, and runs recording what they actually did, so the governor compares passes rather than calls. |
| **Shadowing to a side output** | A recipe shadow runs beside the served recipe as its own plan (`Run.RecipeShadow`), and evidence compares the two results (`outcomes[].against`). | Steps that write. Today every step is a pure call. A shadow run must write to a side location the served run never reads, and the comparison must be of outputs, not replies. |
| **Quality facts carried with the data** | An envelope has named aspects, each with its own schema; replies already carry an `instance` aspect the composer reads. | The composer passes only each step's primary aspect on. A `quality` aspect would need to be carried from step to step, added to as checks pass, and recorded with the run. |
| **Decisions cite the evidence** | Every approval is recorded with who, rule, why, evidence and result (`DecisionLog`). | The evidence in a decision is a summary today. It should name the quality facts it relied on, by the dataset they were measured on. |
| **Approval across team lines** | One approver per proposal (`?by=`). | Owners on catalogue entries, proposals that list the owners of every step they replace, and approval that waits for all of them. |
| **Retiring staging** | The governor retires a service once its shadow has served its purpose (`retire-service`). | The same move for a staging copy that nothing reads. |

### The headline, worked through

The planner's invariant does most of the work. Given these contracts (names illustrative):

```yaml
intake/check-fields:     requires { orders: orders@1.0 }           ensures { orders: orders@1.0 is complete }
cleaning/check-fields:   requires { orders: orders@1.0 }           ensures { orders: orders@1.0 is complete }
cleaning/dedupe:         requires { orders: orders@1.0 is complete } ensures { orders: orders@1.0 is deduplicated }
enrichment/check-dupes:  requires { orders: orders@1.0 }           ensures { orders: orders@1.0 is deduplicated }
enrichment/join:         requires { orders: ..., customers: ... }  ensures { sales: enriched-orders@1.0 }  keeps [complete, deduplicated]
```

Replaying the current pipeline: after `intake/check-fields`, `orders is complete` is held, so `cleaning/check-fields` ensures nothing new. After `cleaning/dedupe`, `orders is deduplicated` is held, so `enrichment/check-dupes` ensures nothing new. Each line of the explanation names the step, its owner, the fact, and the step that first ensured it.

Two things keep this honest:

- **Plan time and run time are different claims.** The contract says a check *is* redundant if every step keeps its promises. The run-time evidence says whether they *did*: a check that has never rejected a row in a hundred nights, and a shadow run without it whose output matches, is the proof. The planner's "Later" list already has run-time checking of ensures; this demo needs it.
- **A check that changes the data is not a pure check.** A duplicate check that only fails the run can be dropped when duplicates are already gone. A step that quietly removes duplicates is a transform, and dropping it is safe only if the evidence shows it removed nothing. The contract should say which it is.

## Slices

Each slice ends with the pricing tour still passing unchanged and this demo's acceptance step passing. Framework work in each slice is general, tested with the kitchen, and lands in `amorphic-systems/`; the demo's part lands in `pipeline-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **Groundwork.** `pipeline-demo-app/` and `pipeline-demo-env/`, sample data, the four teams' steps as local capabilities with their own staging, and the current pipeline as a hand-written recipe. Each run records its passes and copies. The dependency check covers the new app | `pipeline-demo-env/demo run` produces the daily report and says "8 passes, 3 copies"; the pricing tour is unchanged |
| 1 | **Quality as contracts, and the explanation.** Several conditions per field and `keeps` in `Contract` (framework). Contracts for every team step. A replay of any recipe against the contracts that names the steps ensuring nothing new | `demo explain` names Cleaning's field check, Enrichment's duplicate check and Reporting's two checks as redundant, each with the step that first ensured the fact |
| 2 | **Cost in passes and staging.** A `cost` aspect on catalogued versions (a new aspect needs only a model and schema in the catalogue, spec 05 pass 4); `Planner.stepCost` reads it; runs record actual passes and copies; evidence compares them | The planner's plan for the report is cheaper than the hand-written recipe by its own measure, and `/evidence` shows both |
| 3 | **Graph-shaped plans.** Plans and recipes show which step feeds which; independent steps may run at the same time; a final step may gather wants from several steps | The orders and customers branches show as a graph, and the plan's recipe runs them side by side |
| 4 | **Bundled actions.** A composed action with a derived contract, its own address and version, and a cost below its parts'. The planner may plan a bundle of steps that each make one pass over the same data, and something runs it in one pass (see decision 3) | The planner plans Intake's check, then one bundle: 2 passes and 1 copy |
| 5 | **Quality travels with the data.** The composer carries a `quality` aspect from step to step: each fact, the step and instance that ensured it, what it measured (rows checked, rows rejected), and the dataset it was measured on. Run-time checking of ensures adds to it | Every run's report carries its quality facts, and a check that fails shows on the run that failed it |
| 6 | **Shadow to a side output.** A recipe shadow run writes to a side location; outputs are compared (by content hash, then row by row on a mismatch); the quality facts of the two runs are compared too | The bundle runs beside the current pipeline for a week of sample nights, and the evidence shows matching reports and matching facts |
| 7 | **Approval across teams, and retiring staging.** Owners on catalogue entries; proposals name every owner whose step they replace and wait for all; decisions cite the quality facts they relied on; staging nothing reads is retired, one proposal each | `demo decisions` shows four team approvals for the bundle, each citing the same evidence, then the staging retirements |
| 8 | **Tour, storyboard and guide.** `demo tour` tells the six panels in plain words from the reader's side; a guide captured from a fresh clone | A newcomer can follow the guide and the tour without reading the code |

Slices 1 and 2 can be built in either order. Slice 1 alone is a demo worth showing: it is the headline.

## Questions

1. **Where the data lives.** In the envelope (simple, fine for a few thousand rows, but not what a pipeline does) or by reference: each dataset content-addressed in a local store (`pkg:dataset/<name>?hash=<sha-256>`, like topologies and plans), with the envelope carrying the reference and the quality aspect. By reference also makes comparing two outputs cheap: the same hash is the same output, and the existing outcome comparison works on references unchanged.
2. **Several conditions per field.** A set of named conditions now (`orders@1.0 is complete, deduplicated`), or conditions as expressions now. Either is still evaluated through `Clause.evaluate`, so the planner doesn't change. Sets are smaller and cover this demo.
3. **Who builds the bundle.** (a) The framework fuses it: steps that work row by row declare it, run in-process, and the composer runs a run of them in one pass over the data. (b) Someone writes the bundle by hand, catalogues it, and the planner only chooses it. (a) keeps the story "devised, not designed"; (b) is much less work but weakens the point. A middle way is (b) for the first cut, built from the teams' own code, then (a).
4. **Teams as services or as code.** Each team's step as its own service with its own staging (Conway's law visible as containers, and the bundle is a fold-in, as in the pricing tour), or every step in-process in one app, with ownership and staging making the teams visible. In-process is far less to build; services make the bundle's cost saving real rather than counted.
5. **How cost is weighed.** Passes first, then copies, compared in that order; or one weighted number. The order is simpler to explain and needs no weights to tune.
6. **Who approves a bundle.** Every team whose step it replaces (the leaning), or the person in charge alone with the teams told. In the demo the approver is still "you": the tour would ask once per team ("approve as Cleaning?"), so the reader sees that four sign-offs are needed.
7. **Canary for a batch pipeline.** Shadow then publish, with no canary (the leaning: a night's run is all or nothing), or a canary by partition (one region, or one night in seven).
8. **Checks with side effects.** Should a contract say whether a step only checks (fails the run) or also changes the data (removes rows), and should the planner treat the two differently when deciding a check is redundant?
9. **Two datasets of one schema.** Facts are per schema, so two copies of `orders@1.0` are the same to the planner. Fine for this pipeline; a pipeline that unions two order feeds would need facts about a particular dataset. Note it, or design for it now?
10. **Visibility of a bundle.** A bundle crosses owners. Does each team's step stay visible on its own (so the team can still run its part), and who may see the bundle while it is in the workshop?

## Decisions for you

The short list, with a recommendation each. The rest of "Questions" can wait until its slice.

1. **Confirm the story and layout:** orders to a daily sales report, four teams, `pipeline-demo-app/` and `pipeline-demo-env/`. *Recommended as written.*
2. **Data by reference** (content-addressed datasets in a local store), not in the envelope. *Recommended.*
3. **Several conditions per field as a set now,** plus `keeps`; expressions later. *Recommended.*
4. **Who builds the bundle:** hand-built from the teams' code for the first cut, framework fusion after; or fusion from the start. *Recommended: hand-built first, but only if the tour says plainly that fusion is next.*
5. **Teams in-process in one app** for the first cut, services later. *Recommended.*
6. **Every owning team approves a bundle,** asked once per team in the tour. *Recommended.*
7. **No canary for batches** in this demo: shadow, then publish. *Recommended.*

## Out of scope

- Real data infrastructure (Spark, Airflow, a warehouse). The pipeline runs on a few thousand rows on one machine; what matters is the shape and the evidence.
- Streaming. A night's run is a batch.
- Attaching new demands to running work (DAG amortisation), and planning by value as well as cost.
- Authenticated identity for approvers (see Future story 6 in `docs/walking-skeleton-plan.md`).

## Progress

| Slice | State |
|---|---|
| 0 to 8 | Not started. Waiting on "Decisions for you" |

# Planner: actions with contracts

**Status: connected to the catalogue and inventory; plans become recipes; a planned recipe has been proved in shadow and published (story 2, 9 December 2026).** Started 4 December 2026. Separate from the walking skeleton; lives in `amorphic-systems/planner`.

## Intention

Find a path from the data you have to the outcome you want, over actions that are first-class in the system: each one addressed, versioned and governed like a capability, and each with a contract in Bertrand Meyer's sense, so that what an action may be relied on to do is written down and can be checked.

Iteration 1 (built) finds the fewest steps over actions that need and give schemas. This plan replaces "needs and gives" with a contract and makes actions catalogue items.

## Decided (4 December 2026)

1. **Action versions live in the catalogue**, and the **inventory** says which are available now.
2. **Conditions are a name only for now** (`dough is proved`). A clause is *evaluated* against what is held (`Clause.evaluate`), never tested with an `if` on its parts, so a condition can later become an expression without changing the planner.
3. **`have` and `want` are clauses too**: a want reads like a postcondition the whole plan must ensure.
4. **The planner uses only versions observed available.** Later iterations may plan over what doesn't exist yet: a step could depend on something being built, an agent could propose the new code, and a plan could become a hierarchy of plans to make the plan.
5. **A plan may be to build a topology, not only to run on one** (see "Plans and topologies").
6. **Plans become recipes.** Contracts name their data, so a plan can be turned into a recipe the composer runs.
7. **Plans are addressed** (4 December 2026), as `pkg:plan/<name>?hash=<sha-256>`, like topologies, and every call a plan's recipe makes names the plan (see "Plans have addresses").
8. **A system plan is proposed by the governor and approved by a human** (4 December 2026), as address tables are today. One day each step will be scored, and the score will decide whether a human is needed (see "Who carries out a system plan").
9. **Generated recipes are stored in the catalogue** (4 December 2026), and become approved through visibility controls and evidence, not by a one-off sign-off (see "Generated recipes live in the catalogue").
10. **Visibility is by caller and by stage, both** (4 December 2026): a version says which stage it has reached and which callers may see it (see "Visibility").
11. **The planner adds its recipes to the catalogue directly** (4 December 2026), at the narrowest visibility: stage planner only, visible to the planner alone. Nothing else can see or use them until the governor proposes widening and a human approves (see "How a generated recipe gets into the catalogue").

Made while connecting (4 December 2026), to align with the other items; open to change:

12. **An action is not a kind of its own.** Any catalogued version with a `contract` is an action: a capability is one as soon as its contract is written down. So an action has the capability's address, versions, locations, access, planned and withdrawn, and the inventory already observes it. There is no `pkg:action/...` and no separate `actions:` section.

## Story 2: the first plan worth publishing (9 December 2026)

The planner's first plan to replace a hand-written recipe. It was devised from contracts, not designed by a person. Story 2 is act 3 of `./demo tour` and Part 5 of the guide; `docs/history/walking-skeleton-plan.md` ("9 December 2026, story 2") has the decisions.

- **The problem.** The account report's hand-written recipe converts each holding not in the report's currency with a call of its own, so its cost grows with the account: 19 calls for the 20-holding pension fund (`A-2002`). The `account-value` problem (`problems.yaml`) has an account and a target currency, and wants `pkg:schema/amount@1.0 is total`.
- **A step to plan with.** `pkg:amorphic/batch-convert@1.0?lang=java` converts a list in one call, each amount rounded as a single conversion would be. It is catalogued with a contract: it requires `amounts` and `currency is target`, and ensures `amounts is converted`. The positions and sum steps got contracts too. It runs only with pricing-calc-core inside the app, so before stage 4a the planner answers "no plan; batch-convert would make one" (`wouldHelp`).
- **The plan.** positions, then batch-convert, then sum: 3 calls for any account. Single `convert` can't be used, because it works on one amount and sum needs a list, and the planner doesn't fan out. The recipe goes to the workshop as `account-value@1.1`, private to the planner.
- **Proved, then published.** The governor proposes running the recipe beside the published one (`widen-to-shadow`). Evidence counts matching totals and what each run cost in calls (`Run.calls()`, evidence `outcomes[].cost`). With a gate of matching totals and no more calls, it proposes publishing. A recipe that made more calls is held (`recipe-costlier`), however well it matched. A human approves each step.
- **Cost is evidence, not yet a search cost.** The planner still searches for the fewest steps (`stepCost` 1, `estimate` 0). Here fewest steps is also fewest calls, by luck of the shape. Calls are measured after the fact and the governor judges them. Time is recorded but not compared: every call is in-process, and the recipe beside the published one runs after it.

## Design

### An action is an addressed, versioned item

- An action is a catalogued version with a contract, for example `pkg:amorphic/prove@1.2?lang=java`. A request can float (`pkg:amorphic/prove@1.*`) and the `Resolver` picks the version, as for every capability.
- Each version can be **planned** (not built: never used) or **withdrawn** (by a human, with a reason: a floating request skips it, a pinned one gets it with a warning). The existing `Candidate` interface already carries both.
- A plan names **pinned** versions, chosen once when the plan is made, so the same plan runs the same way every time (as the composer's routing does). The planner chooses one version per action, major and implementation (`?lang=...`).

### The catalogue says what exists; the inventory says what is available now

- **Catalogue**: a version's `contract` is one of its aspects, beside its `placement` and `access`, set by a change in `catalogue.yaml` (a log of changes since spec 05 pass 3):

  ```yaml
  - entry: pkg:amorphic/prove@1.0?lang=java
    placement: { locations: [local] }
    contract:
      request: pkg:schema/prove-request@1.0
      requires: { dough: pkg:schema/dough@1.0 }
      ensures: { dough: pkg:schema/dough@1.0 is proved }
  ```

  `Catalogue.actions()` lists every version with one. The catalogue refuses, on load, versions that break an earlier version's contract (below). `FileCatalogue` refuses a change that sets a published contract differently (and an edit to the change that published it): a contract is part of its version, so the way to change one is a new version. The catalogue's change number (the number of its last change, spec 05 pass 3) is recorded with every plan.
- **Inventory**: `InventorySnapshot.available()` is what is running now: each routed address that answers `/health` (or runs in-process), and tooling seen running where the table doesn't route it.
- **Planning** (`:inventory-core`, `Planning.plan`): observes the system, builds the `Problem` from the catalogue's actions and the snapshot's available versions, and plans. If the inventory can't observe, there is no plan, and the answer says why.
- **When there is no plan**, the answer also says which catalogued versions that are not running would make one ("deploy `pkg:amorphic/bake@1.0?lang=java` and there is a plan"). That is a proposal a human or the governor can act on.
- `:planner` stays free of HTTP and files. The catalogue depends on it for the contract type, as it depends on the composer for recipes.

### The contract

Meyer's three parts, read for actions, with the data named so a plan can become a recipe:

| Meyer | Here | Who it binds |
|---|---|---|
| `require` (precondition) | `requires`: each field of the request and the clause its value must satisfy | the caller: the planner must not schedule it otherwise |
| `ensure` (postcondition) | `ensures`: each field of the reply and the clause its value then satisfies | the action: if it fails to, the action is at fault |
| `invariant` | what every action leaves true | the framework: data once held stays held (no action uses it up) |

`request` names the schema of the primary aspect the action is sent (a recipe step's `schema`). A clause names a schema and, optionally, a condition on it, written `<schema> [is <condition>]`:

```yaml
contract:
  request: pkg:schema/prove-request@1.0
  requires: { dough: pkg:schema/dough@1.0 }
  ensures:  { dough: pkg:schema/dough@1.0 is proved }
```

A field carries one clause. A key given twice is refused when the catalogue is read, so a clause can't be lost silently. A value that is "proved and covered" needs a condition richer than a name (later, when conditions become expressions).

The planner evaluates each clause against the facts held. A bare clause (`dough`) holds when any dough is held, proved or not; a clause with a condition holds only when that fact is held. It never looks inside the data; checking a condition against real data is run-time work (below).

### Versions keep their contract: Meyer's subcontracting rule

A later version may stand in for an earlier one only if it **is sent the same request, requires no more and ensures no less**, field by field. That gives version numbers a meaning that can be checked:

- Within a major version (`1.*`), every version must keep the rule against the ones before it. `Contract.substitutionFaults(earlier)` checks it. Withdrawn versions are left out of the check: withdrawing a version that broke the rule is how the mistake is put right, since the catalogue never removes one.
- The planner uses the highest usable version of each major, so two majors of an action, with different contracts, are both on offer.
- Breaking the rule (needing something new, or dropping something it gave) means a new major version.
- So a plan made against `pkg:amorphic/prove@1.*` stays valid whichever `1.x` is resolved.
- The catalogue refuses a version that breaks the rule, the way it refuses an edit that removes an address.

### Checking at run time (later)

When actions are really invoked: the caller checks `requires` before the call, and the reply is checked against `ensures`. An ensure that fails is evidence against that version, the same kind of evidence as a shadow that disagrees with its serve, and the governor can act on it.

### Composed actions (iteration 3)

A composed action's contract is derived from its parts: it requires what its parts require that no earlier part ensures, and ensures everything its parts ensure. It gets its own address and version, and its own cost.

## Plans and topologies

Three things describe a piece of work, at different times:

| | When | What it is | Made by |
|---|---|---|---|
| **Recipe** (spec 04) | before, written once | the steps to an outcome, by capability at any rung, with how each step's input is built (`with`) | a human |
| **Plan** | before, each time | the steps from what is held to what is wanted, as pinned versions, from contracts, against one catalogue version and one observation | the planner |
| **Topology** (spec 03) | after | the shape that actually ran: each role, what it resolved to, and the instance that answered, identified by a hash | observed |

So a plan is the intended shape and a topology is the shape that happened. Running a plan should produce a topology whose roles resolve to the plan's pinned versions. Where they differ (the routing chose another version, or the plan was stale by the time it ran) that is evidence, like a shadow that disagrees.

### A plan that runs on a topology

What is built now. The facts are data (`dough is proved`), the actions do the business work, and the plan uses only what the inventory sees running: the current topology is fixed and the plan runs on it.

### A plan that builds a topology

The same machinery one level up. The facts are about the **system**, and the actions **change** it:

- Facts: `pkg:amorphic/bake@1.0?lang=java is running`, `... is routed as serve`, `... is built`. A clause's schema is any pinned address, so these are ordinary clauses; the inventory's observation is the `have`.
- Actions: build (an agent proposes the code; ensures `is built`), deploy (requires `is built`, ensures `is running`), apply an address table (requires `is running`, ensures `is routed`). The governor's moves and the human's approval fit here: approval is a step whose contract says a human must agree.
- Want: the topology a data plan needs. The `wouldHelp` list on a `NoPlan` is the smallest case: a one-step plan (deploy these).

The plans nest: a data plan that can't be made asks for a system plan whose outcome is the topology the data plan needs, and a system step (build) can itself need a plan. A plan becomes a tree of plans to make the plan.

### Plans become recipes

`PlanRecipe.of(outcome, input, description, problem, plan)` turns a plan into a recipe (spec 04):

- Each step is a plan action, named after it and sent its contract's `request` schema. It **asks for the action's major** (`bake@1.*`) and keeps the plan's exact choice as `planned` (`bake@1.0`). Every version in a major keeps the contract (the subcontracting rule), so the routing may serve, shadow or canary any of them. Asking for the exact version would have blocked that: the composer refuses a route that doesn't match what a step asks for, so nothing could shadow a planned step.
- `have` names the outcome input's fields (`{ flour: pkg:schema/flour@1.0 }`). Each field a step requires is taken from wherever a fact satisfying its clause was **last** ensured: `input.flour`, or an earlier step's reply field, `prove.dough`. The latest wins, so `bake` gets proved dough from `prove`, not plain dough from `mix`.
- A recipe's result is its last step's output, so every want must be ensured by the last step; otherwise the recipe is refused, naming the want that came from earlier (breakfast: bread and tea from separate steps). A final step that gathers results is the way round it, for later.
- A plan that doesn't check out, or has no steps, is no recipe.

The composer runs the result like any hand-written recipe (tested end to end in the kitchen).

### Plans have addresses

- A planning `Problem` has a `name`: what the plan is for (for a plan that becomes a recipe, the outcome's name). Its plans are addressed `pkg:plan/<name>?hash=<sha-256>`, the hash taken over the plan's content in a canonical form: name, have, want, and the pinned steps in order. The same plan always has the same address.
- The catalogue version is recorded on the plan but is not part of its content. A pinned version's contract never changes (the catalogue refuses that), so the steps already fix every contract, and an unrelated catalogue edit doesn't make a new plan.
- A recipe made from a plan carries the plan's address (`Recipe.plan`; null for a recipe written by hand). The composer records every call of that run with it: a `CallRecord` names the topology it ran on (what happened) and the plan it ran from (what was intended). The topology log keeps it across restarts, and the app's `/topology/calls` shows it.
- `Plan.faults` also refuses a plan made for a different have or want.

### Following the plan, and departing from it

Each run of a planned recipe says whether it followed its plan (`Run.Completed.followedPlan()`, `departures()`). A **departure** is a step served by another version than the plan chose: within the step's major, so the contract still holds, but not what was intended. It is evidence, like a shadow that disagrees: the routing has moved on since the plan was made, or a canary took the call. What doesn't count:

- the compared (shadow) leg, which is meant to differ;
- a step whose items all passed through, which used nothing;
- recipes written by hand, which have no plan.

A version in another major is not a departure: the composer refuses the route, since it might not keep the contract.

Departures are evidence like the rest: the app's `EvidenceRecorder` counts them per plan, step and the two versions (and logs each), `/evidence` lists them under `departures`, the inventory's `EvidenceView` carries them, `./demo inventory` prints them, and the governor's holds and proposals name them (`seen`), as they name instances that disagree. They don't move a gate or start a hold by themselves; the rules can use them later. The demo's recipes are written by hand, so nothing departs there yet. One word to watch: the composer already uses "plan" for its routing snapshot per run (one `Routing` per plan); that is the run's routing, not the planner's plan.

### Who carries out a system plan

Decided: **the governor proposes, a human approves**, the same way as address tables today. A system plan (build, deploy, route) is shown to a human with the evidence behind it, and nothing in it runs until they approve. Approval is refused if the system has moved on since the proposal (as a table proposal is refused when the generation changed).

Later, **a score decides whether a human is required.** Each proposed step gets a score from the evidence: how long its versions have agreed in shadow, departures from earlier plans, contract checks at run time, how much it affects (one canary, or every caller), whether it can be undone. Above a threshold the step may go ahead on its own; below it a human approves. Until scoring exists, every step needs a human.

### Generated recipes live in the catalogue

Decided: a recipe the planner makes is **stored in the catalogue**, as a new version of its outcome (for example `pkg:outcome/bread@1.1`, naming its `plan`). It is **approved through visibility controls and evidence**, not by a one-off sign-off: it starts visible to few callers, runs, gathers evidence, and its visibility widens as the evidence earns it.

This follows the path capability versions already take (shadow, canary, serving), one level up:

- **Shadow:** the generated recipe runs beside the current version of the outcome and its result is compared, which the outcome evidence (served result against shadow result) already counts.
- **Canary, then serving:** it serves some callers, then all, as the evidence holds; departures from its plan count against it.
- Each widening is a governor proposal a human approves (and later, a score).

The catalogue stays append only: a generated version is never removed, only withdrawn, and its steps and plan don't change once stored. Its visibility does change; that is the one field that moves.

### Visibility

Decided: a version's visibility has two parts, and a caller sees the version only when both allow it.

- **Stage:** how far it has come. For example: planner only (stored, not yet run), shadow (runs beside the current version, its result compared, never returned), canary (serves a share of calls), everyone. The stage moves forward as the evidence earns it, each move a governor proposal a human approves.
- **Caller:** who may see it at that stage. For example, a version may serve as canary for one team's callers before any other's, or stay visible to a test caller only.

The `Resolver` honours both: a request carries its caller, and a version not visible to that caller at its stage is not a candidate. So an ordinary request for `pkg:outcome/bread` never picks a version still in shadow, and never picks one meant for other callers.

Built (4 December 2026):

- **`Visibility`** in `:addressing` is a stage (`private`, `shadow`, `canary`, `everyone`) and a set of callers (empty means any caller). Every `Candidate` has one; a version that doesn't say is for everyone, so everything written before keeps resolving as it did. A private version must name its callers: "planner only" is `private` to `planner`.
- **A request says who asks and for what use**: to serve, to serve as canary, or to be compared (shadow). Its callers must include the caller, when it names any. Then a private version may be had by its callers for any use, a shadow version only to be compared, a canary version as canary or to be compared, and everyone's for anything. `Resolver.resolve(request, candidates, preference, caller, use)`; the old form is a caller who doesn't say, asking to serve. A pinned request doesn't get past visibility (it does get past withdrawn), and a no-match names each version it couldn't see and why.
- **In the catalogue**, a version or an outcome may say `visibility: { stage: ..., callers: [...] }`; a bad one fails the load. `Catalogue.resolve(request, where, caller, use)`. Changing a version's visibility is an ordinary edit: it is the one field that moves.
- **The composer** chooses a recipe for the caller who asks (`Composer.recipe(outcome, caller)`, `run(outcome, request, caller)`), to serve. A recipe made from a plan (`PlanRecipe.of`) starts private to the planner.
- **Withdrawn and planned** stay as they were. Visibility is a third, finer control on top.

Still open:

- **How a caller is named.** Today it is a plain name. The obvious choice is the instance that asks (its declared identity, spec 03), or a group of instances declared together; the app doesn't pass one yet, so it sees only what everyone may have.
- **Stage and routing.** Shadow and canary are routing roles in the address table, and the table names its versions exactly; it doesn't check their stage yet. The stage could be what lets a version be routed in that role, with the table still choosing where it runs.
- ~~**Outcome shadowing.**~~ Built (5 December 2026, spec 04 section 10): the composer asks for the outcome to serve and to compare (`Recipes.recipe(outcome, caller, use)`); a different recipe for comparing runs beside the served one as a plan of its own (`Run.RecipeShadow`, its own request, topology and departures), and evidence counts the outcome's result against it (`outcomes[].against`). Callers ask for an outcome's major (`quote@1.*`). The governor proposes widening a workshop recipe to shadow and, once its results have matched, publishing it; a human approves each (spec 05, sections 41 to 44).
- **The planner's own view.** The planner plans over every catalogued action whatever its visibility; whether it should see only what it may have is open.

### How a generated recipe gets into the catalogue

Decided: **the planner adds it directly**, with no approval to add it, because a new version starts at the narrowest visibility: stage planner only, visible to the planner alone. No caller can resolve it and no route can use it until the governor proposes a wider stage and a human approves. Adding is safe; widening is what needs approval.

To settle when this is built:

- **A way to write.** The catalogue is a file edited by hand today, and the catalogue service only reads. It gains an append, open to the planner only: a new outcome version, at planner-only visibility, naming its plan. The existing rules still apply to it: append only, nothing removed, a published contract never changed, and versions that break an earlier contract refused.
- **Hand edits and planner appends together.** Both change the same catalogue, so each append is a new change like any edit, sent to subscribers as a change event, and an append refused for a rule says why.
- **Duplicates.** The same plan produces the same recipe, so an append for a plan already stored adds nothing new.

Built (5 December 2026, spec 05 pass 6), with the workshop: the planner adds its recipes to the **workshop** catalogue, not the published one. `FileCatalogue.writers` names who may append (the workshop: `planner`), `append` checks a change by the log's rules before writing it, and `PlannedRecipes.add` makes the next minor of the outcome over every version the planner can see (both catalogues), private to the planner, with a `plan` aspect (`pkg:definition/outcome@1.1`); a plan already held adds nothing. In the app, `POST /planner/plans/{problem}` (`./demo plan`) plans a problem from `amorphic-demo-env/problems.yaml`. The published catalogue's link refers anyone to the workshop to compare (`uses: [shadow]`), and only the planner to serve, so a workshop recipe can shadow the published one once its stage is widened: that, and publishing, are next.

### Questions

1. ~~Addressing plans~~: done (above).
2. ~~Plans and recipes~~: plans become recipes (above).
3. ~~Who carries out a system plan~~: the governor proposes, a human approves; a score later (above).
4. ~~Where generated recipes go~~: the catalogue, approved through visibility and evidence (above).
5. ~~What visibility is~~: by caller and by stage (above).
6. ~~Who writes the catalogue~~: the planner adds directly, at the narrowest visibility (above).

## Facts per dataset, checks and transforms (10 December 2026)

Built for the data pipeline demo's slice 1 (`docs/history/data-pipeline-demo-plan.md`, decisions 9, 17 and 18), in the framework and tested with the kitchen.

- **A clause names a set of conditions,** all of which must hold: `pkg:schema/orders@1.0 is complete, deduplicated`. Still evaluated only through `Clause.evaluate`, so conditions can become expressions later.
- **A contract is a `check` or a `transform`** (`Contract.Kind`; transform when it doesn't say). A check passes its data through: each field it ensures is the dataset it was sent in that field, now holding more. A transform makes new data, holding only what it ensures and what it **`keeps`**: `keeps: { salad: { from: [first, second], conditions: [washed] } }` says the output keeps each condition named when every input named held it (Meyer's frame rule). A later version in a major must be the same kind and keep no less.
- **Facts belong to a dataset** (`Datasets`). A dataset is known by where it comes from, `input.<field>` or `<step>.<field>`, the names a recipe uses; a check's output is another name for what it was sent. The planner chooses a held dataset for each field a step requires (never one dataset for two fields), so washing the lettuce doesn't wash the tomato, and an action may run twice on different data (`wash`, `wash-2`). It still never schedules a step that adds nothing.
- **A plan records the datasets each step takes** (`Plan.with`, `Plan.names`), and its recipe takes them. Where a step takes the usual choice (for each field, the latest dataset that satisfies it), that isn't part of the plan's content, so every plan made before keeps its address.
- **`Replay`** runs any recipe, whoever wrote it, against its steps' contracts, and names each check that ensures nothing new, with the step that first made each fact true and the transforms that kept it since (`Datasets.Origin`). That is the plan-time claim; whether the steps kept their word is for run-time evidence.
- When there is no plan, what can never be reached is worked out generously (every condition ever ensured on a schema counted as held together), so what it calls unreachable truly is.

The catalogue's contract aspect gains `kind` and `keeps` (optional, so every contract written before still reads).

## Costs, and facts claimed or found (10 December 2026)

Built for the data pipeline demo's slice 2 (decisions 13 and 17, amended).

- **A `Cost` is named measures** (`{ passes: 1, copies: 1 }`), with no meaning given to the names. An `Action` has one (`Cost.NONE` when the catalogue says nothing), from a version's `cost` aspect. The root's definitions don't name `cost`: a catalogue that wants costs adds a schema and a later version definition, as the pipeline demo does.
- **A problem says which measures matter, in order** (`Problem.weigh`): the first decides, the next breaks a tie, then fewest steps. No weights to tune. Empty means fewest steps, so every plan made before is unchanged. The search is cheapest-path (A* with no estimate yet). `Plan.cost()` and `Replay.cost()` add up the catalogue's costs.
- **Facts are claimed or found.** A check passes its data through or stops the run, so what it ensures is found: true on runs where it passes. A transform, or an `update` (the same dataset passed through, changed: washing a pan), claims what it ensures: true on every run. `Datasets.Origin.found` says which, and `Applied.found` lists what a check found that nothing earlier claimed.
- **A plan rests on a check finding something only with evidence** (`Passed`: the check passed on data holding a clause; `Problem.passed`). Otherwise a cheap check could stand in for the step that makes the fact true, and the plan would stop on any data not already that way. `Plan.faults` names such a step. Where a fact is claimed upstream, the check is redundant at plan time (`Replay` says so) and its run-time evidence is that the claim was kept.

## Plans as graphs (10 December 2026)

Built for the data pipeline demo's slice 3. A plan was always a graph in its datasets (`Plan.with`); its recipe now shows it and runs it so.

- **A recipe knows which step takes from which** (`Recipe.feeds()`, from each step's expressions) and groups its steps in **waves** (`Recipe.waves()`): a wave's steps take only from the input and earlier waves. The composer runs each wave's steps side by side; a run records its waves.
- **A result may be gathered from several steps** (`Recipe.Result`: a schema and a field expression per field). `PlanRecipe` gathers the wants when the last step doesn't hold them all, each from the latest dataset holding it, under `pkg:schema/<outcome>-result@1.0`, so a plan whose wants end on separate branches (breakfast: bread and tea) is a recipe.
- The plan stays a sequence: the search doesn't change, and the plan's address doesn't either.

### A step waits for what was done to its data (13 December 2026)

Found by the capacity demo's first planned move (copy, check, point the name, remove the original). The plan's order was right, but its recipe ran the last three side by side. A check or an update passes its dataset through, and the recipe told every later step to take that dataset from where it first appeared, so nothing made them wait. The last step looked for itself and refused, so nothing was lost.

Now a step takes the dataset from the last check or update that passed it through (`wash.pan`, not `input.pan`). A test of the planner's had the fault written into it: a salad tossed from the unwashed lettuce. Plans and their addresses don't change, only the recipes made from them.

Still open: a step that only reads a dataset doesn't hold up a later update of it, since the recipe has no way to say "after" without taking something. No plan here does that yet.

## Bundles (10 December 2026)

Built for the data pipeline demo's slice 4: composed actions, for steps that share one pass over their data.

- **A version says how it shares a pass** (`Fusion`, from a `fusion` aspect a catalogue adds with its own schema): the request field holding the rows (`over`), whether it works `row-by-row` or is an `aggregate` (which can only end a pass), and what it costs inside a pass.
- **The planner fuses the plan it finds** (`Plan.fused`). A bundle is the longest run of fusible steps that run in-process (`Problem.inProcess`, the inventory's word), each sent the rows the one before gives back, those rows going nowhere else (no other step, not the result). Checks aren't fused: they pass their data through.
- **Its contract is derived from its parts**: it requires what they take from outside the bundle, and ensures what comes out of the pass with every condition the parts made true on the way (the frame rule's conditions included). Only what comes out is ensured: the rows between parts never leave the pass.
- **It has its own address**, `pkg:bundle/<first>-to-<last>@1.0?hash=<parts' versions>`, and **its own cost**: for now, measure by measure, its costliest part's cost inside a pass, since the parts share one.
- **A fused plan is a plan of its own**: its bundles are part of its content, so its address differs from the same steps unfused. `Plan.faults` refuses a bundle its steps can't make.
- **The recipe marks the parts** (`Recipe.Step.bundle`), and the composer runs them as one pass where the router gives each a `Fusible`, one by one otherwise. Each part is still a call on its own leg, so topologies, departures and evidence read as before; a fused part isn't compared step by step.
- **Not yet**: the search doesn't weigh fusion (a plan that would fuse better isn't preferred), and a bundle isn't catalogued. Both come with composed actions proper.

## Demands (18 December 2026)

Built for slice 4 of the agent demo (its decisions 41 to 43), tested in a kitchen.

- **A whole reply is a dataset.** A step that gives one thing back, with no field to name it by, ensures `"*"`, and its dataset is named as a recipe names it: `bake`, not `bake.bread`. Only a transform can, since an action is sent its data field by field.
- **A `Permission` adds its terms to a contract when a plan is made** (18 December 2026; spec 05, section 46). Where something run by others may only be sent one kind of data in place of another, the action requires that instead, so the planner adds whatever makes it. The published contract stays as it is.
- **A `Demand` is worked out from a `NoPlan`.** Where a missing clause is a condition on data that can be made, the planner is asked again for the data alone, and the demand is a check right after the step that makes it: sent that data and all the step was sent, ensuring the condition. Something built to it gives the problem a plan, once there is evidence that it passes (`Passed`), or where a run it stops has somewhere to go (`Problem.stopsHandled`, slice 5: the agent demo hands the ticket to a person).
- **The result is what was checked.** A check gives its data back in a field of its own reply. Where that data was an earlier step's whole reply, the recipe's result is that whole (`Recipe.Result.WHOLE`), so callers get the same shape with the check as without it.
- **Not yet**: demands for data nothing makes, which have no step to sit after.

## Later

- Costs (iteration 2): built (above), from catalogued costs. Still to come: an estimate of what's left, observed costs, and `Passed` evidence drawn from runs. Then composed actions (iteration 3).
- Conditions as expressions, still evaluated through `Clause.evaluate`.
- Plans that build a topology (above), and plans of plans.
- Run-time checking of requires and ensures, as evidence.

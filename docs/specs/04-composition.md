# Spec 04: Composition

**Status:** pass 1, settled 24 November 2026. Drafted by Claude from the notes below and the slice 4 decisions, then settled with the user; the decisions are listed at the end.

**Pass 1** is the general spec: no language, no framework. Pass 2 is the JVM build, which is slice 4 of the walking skeleton in `amorphic-mlp` (`docs/history/walking-skeleton-plan.md`).

**Sources:** *Tasks, resources and outcomes* (unpublished note), *3am thought shower, trying to catch the falling ideas* (unpublished note) and the Directory, Composer and Concierge notes. Builds on [spec 01](01-consistent-addressing.md) (addresses, resolution), [spec 02](02-envelope-and-uniform-access.md) (`invoke`, causation) and [spec 03](03-topology.md) (a topology covers a whole plan).

---

## 1. Purpose

"Tasks make use of resources to achieve outcomes, and are performed within a context." A caller should say what it wants, not how to get it. Asking for a coffee doesn't say whether to use a kettle or a machine: the kitchen it's made in decides that.

Today a caller names the capability it calls. Composition puts an **outcome** in its place. The caller asks for the outcome; a **composer** turns it into a **run** of addressed steps, using what the context offers, and runs it. Any step can then be moved, replaced or checked without the caller changing.

Pass 1 is the thinnest real form: each outcome has one fixed recipe, and the composer applies it. Choosing between recipes, by cost, time or other constraints, comes later.

## 2. Terms

| Term | Meaning |
|---|---|
| **Outcome** | What a caller asks for, named by an address of its own kind. It says what goes in and what comes out, not how. |
| **Recipe** | How to reach an outcome: an ordered list of steps. Pass 1 has one recipe per outcome version. |
| **Step** | One part of a recipe: a capability address, and where its input comes from. It may ask for another outcome instead (section 11). |
| **Run** | A recipe applied to one input in one context: every step's address resolved and its **route** chosen, once. (Called a plan until 11 December 2026; plan now means only what the planner devises, `docs/terminology.md` §3.) |
| **Composer** | Turns an outcome request into a run and carries it out, one `invoke` per step call. |
| **Context** | What the caller's surroundings contribute: in pass 1, the catalogue and the routing table. |

## 3. Outcomes

An outcome is addressed like anything else, under its own kind:

```
pkg:outcome/account-value@1.0
```

- It is a kind apart from capabilities. A capability is something that runs; an outcome is something asked for. Keeping them apart lets one outcome be reached by different recipes, and one capability serve many outcomes.
- An outcome's version names its contract: the schemas of its input and its result (spec 02). A new recipe for the same contract needn't change the outcome's version.
- A caller asks for an outcome with an envelope, as for a capability (spec 02). The composer answers it with a reply.

## 4. Recipes

A recipe is an ordered list of steps. Each step has:

- a **name**, unique within the recipe;
- a **capability address**, at any rung (spec 01), resolved when the run starts;
- its **input**: the outcome's input, or the output of an earlier step.

The outcome's result is the last step's output, or is gathered from several steps, or is one thing an earlier step gave, as it is (where the last step only checks it).

**Fan-out.** A step may run once **for each** item of an earlier step's output list. Its output is the list of results, in the same order.

**Pass-through.** A fan-out may say that items meeting a stated condition are already done: they go to the next step unchanged, and no call is made for them. Pass 1 allows one condition, a field equal to a value from the outcome's input. A position already in the report's currency needs no conversion.

Recipes are kept in the catalogue, beside the outcome they reach.

## 5. Runs

A run starts when an outcome request arrives:

1. The composer finds the outcome's recipe.
2. For each step, it resolves the capability address (spec 01) and chooses the route: the binding, and the serve, shadow or canary role (spec 03).
3. **The route is chosen once per run.** Every call a step makes goes the same way, including every call of a fan-out. One request is answered by one consistent set of resources, so it runs on one topology, like a prepared query. A plan of one step behaves exactly as a single call does today.

## 6. Carrying out a run

- **Every step is an `invoke`** (spec 02), including steps that only compute, such as a sum. The composer computes nothing itself, so every step appears in the topology and can be swapped like any other.
- **Causation.** The outcome request has its own envelope id. Every step call names it as `causedBy`. From the request you can reach every call it caused; from any call, the request behind it.
- **Failure.** If any step call fails, the run fails, and the reply is an error (spec 02) naming the step and the call that failed. Pass 1 returns no partial results and retries nothing.

## 7. Topology

A run's topology is named after its outcome (spec 03, section 3):

```
pkg:topology/account-value?hash=…
```

- It lists each step, with that step's roles: requested, resolved, binding, instance. The calls of one fan-out share their step's roles, because the route was chosen once.
- The outcome request writes a call record too, so all of a request's calls can be found from it, by `causedBy`.
- A run of one step has a topology of one step, named after its outcome.

## 8. Evidence

Evidence stays per call (spec 03): each step call with a shadow is compared as today.

Where a step has a shadow, the composer also finishes the run on the shadow's answers, so the outcome can state its **shadow result**: what the answer would have been. That result is recorded, never returned as the answer. For example: "this account would have been valued at 2216.23".

## 9. Out of scope for pass 1

- Choosing between recipes, and planning by cost, time or constraints (route planning, bidding).
- The Concierge, and redirecting a request to someone who knows better.
- Conditional steps beyond the fan-out's pass-through; loops; parallel branches.
- Attaching new demands to running work, and reusing results (DAG amortisation, memoising).
- Evidence or a governor gate on whole outcomes.
- Partial results and retries.
- Writes and side effects. Every step reads.

## 10. Pass 2: a shadow recipe

Section 8 compares one step's versions. Pass 2 compares two **recipes** for the same outcome: the one that serves, and a newer one still being proved, such as a recipe the planner made in the workshop (spec 05, pass 6).

- **Two choices, one request.** For each request the composer asks for the outcome's recipe twice: to serve, and to compare (use `shadow`, spec 01). Where the second choice is a different recipe, it is the **shadow recipe**.
- **It runs beside, never instead.** Once the served run has its answer, the shadow recipe runs in the background on the same input and the same routing snapshot (section 5), each of its steps on its served leg, with no comparisons of its own. Its result is recorded, never returned.
- **It is its own run.** Its request has its own id, caused by the outcome request; it records its own topology and calls, naming its plan if it has one, so its departures from its plan count as for any run.
- **A run that a step stops is evidence too** (18 December 2026). A shadow run that stops is kept with the step that stopped it and the facts it found. When the served run stops, the shadow recipe still runs: where one stops, the other may not.
- **Evidence.** The outcome's served result is counted against the shadow recipe's result, keyed by both recipes (`quote@1.0` against `quote@1.1`), apart from the step shadows of section 8.
- **What makes a recipe a shadow** is its visibility (spec 01): a recipe at stage shadow, or one widened to shadow for the callers asking. A recipe private to the planner is not had to compare, so it never runs for anyone else.
- **Callers ask for a major,** `pkg:outcome/quote@1.*`, not one version, so a recipe widened to everyone serves without the caller changing.

## 11. A step that needs another recipe

Lasagne needs béchamel, and béchamel has a recipe. So a step may ask for an **outcome** instead of a capability ([spec 10](10-recipes-instances-and-resources.md), section 5):

```yaml
- entry: pkg:outcome/lasagne@1.0
  recipe:
    input: pkg:schema/food@1.0
    steps:
      - { name: sauce, capability: "pkg:outcome/bechamel@1.*", schema: pkg:schema/food@1.0, with: { food: input.food } }
      - { name: bake, capability: "pkg:kitchen/bake@1.*", schema: pkg:schema/food@1.0, with: { food: sauce.food } }
```

- **It is a run of its own.** The composer finds the recipe and runs it. Its request is caused by the dish's request, and it has its own topology. The dish's topology says which version of the recipe was used, with the binding `recipe`. So the records lead from the dish to its sauce, and on to each step of the sauce.
- **Everything is chosen before anything starts.** Every recipe that is needed, however far down, is found and routed on the same snapshot (section 5). If one is missing, no step runs.
- **The caller must be allowed to have each recipe,** and not only the one asked for.
- **A recipe can't need itself,** however far down. The catalogue refuses such a change. The composer checks too, since the recipes may be in different catalogues.
- **A new ingredient is tried in the whole dish.** If a newer recipe for the sauce is at stage shadow, it is made beside the one that serves, and the dish's shadow result (section 8) is what the dish would have been with it. The same is true of a new version of one step inside the sauce. If both are on trial, the newer recipe is the one tried in the dish, since one result can't show two changes.
- **What was measured travels in both directions.** The sauce's steps are told what is known about what they are given, and the dish carries what they found. A fact from inside keeps the instance that measured it, and its step is named from outside: `sauce/boil`.
- **If the sauce fails, so does the dish,** and the error says where: `step 'sauce': step 'stir': it was spilt`. A sauce that was finished before the dish failed keeps its record, though the dish has none.

## Decisions

5 December 2026, with the user:

- **Workshop recipes run in shadow before they are published** (spec 05, section 36). The composer runs a shadow recipe beside the served one and evidence compares their results (section 10).

24 November 2026, for walking-skeleton slice 4 (from the plan):

- **Depth.** One step doesn't show composition is real. The demo gains an account report beside the quote: load the positions, convert each, sum.
- **Outcomes have their own kind:** `pkg:outcome/<name>@<version>`. Spec 01's list of kinds gains `outcome`.
- **Every step is an `invoke`.** The sum is a capability of its own.
- **The route is chosen once per plan,** so a request runs on one topology.

24 November 2026, with the user:

- **A shadow result for the whole outcome is kept in pass 1.** Where a step has a shadow, the plan is also finished on the shadow's answers, and that result is recorded, never returned. It costs one more call of each later step, and lets evidence say what the outcome would have been.

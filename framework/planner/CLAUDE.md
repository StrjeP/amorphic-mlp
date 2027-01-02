# planner: works out a recipe

From what each step needs and gives back. Its decisions are in `docs/history/planner-plan.md`.

## Actions, contracts and facts

- `:planner` (`framework/planner`), plain Java on `:addressing` and `:composer`, separate from the walking skeleton; `docs/history/planner-plan.md` holds its decisions.
- An `Action` is any catalogued version with a `contract` (no kind of its own; a `Candidate`: planned, withdrawn with a reason), with the `Contract` after Meyer: `request` (the schema it is sent), `requires` (request field to `Clause`), `ensures` (reply field to `Clause`), `kind` (`check`: passes its data through or stops the run, each ensured field is the dataset it was sent, and what it ensures is *found*; `update`: the same dataset passed through, changed; `transform`, the default: new data holding only what it ensures and `keeps`, `{ <out>: { from: [<in>...], conditions: [...] } }`; updates and transforms *claim* what they ensure)
  - a clause is `<schema> [is <condition>, ...]` with a pinned schema and a set of conditions (quote it in YAML flow maps), one per field.
- A clause is only ever *evaluated* (`Clause.evaluate`) against `Facts`, so a named condition can become an expression later; a bare clause holds for any condition.
- Facts are held per dataset (`Datasets`: `input.<field>` or `<step>.<field>`, a check's output naming what it was sent, each condition with its `Origin`); the planner chooses a dataset per field (never one for two fields), an action may run twice (`wash`, `wash-2`), and `Plan.with`/`Plan.names` record the choices, unusual ones only in the plan's hash.
- Each condition's `Origin` says whether a check found it; the planner rests a plan on a check finding what nothing claims only with `Passed` evidence (`Problem.passed`; `Plan.faults` names it otherwise).
- Facts held stay held (the invariant).
- Within a major, each version must be sent the same request and require no more and ensure no less, field by field, than earlier ones (`Contract.substitutionFaults`, `Problem.contractFaults`; withdrawn versions are left out, since withdrawing is how a break is put right).
- A contract may ensure `"*"` (`Contract.WHOLE`), the whole reply, a dataset named by the step alone.

## Problems and plans

- A `Problem` is a name (what the plan is for), have (input field to clause) and want (clauses), the catalogued versions, the versions available (the inventory's word) and the catalogue's change number.
- `Planner.plan` is a cheapest-path search over the highest usable version of each major and implementation (`Problem.usable`, via the `Resolver`), weighed by `Problem.weigh` then fewest steps, with no estimate yet
  - it returns `Found(Plan)` (name, have, want, pinned versions, the catalogue's change number; addressed `pkg:plan/<name>?hash=<sha-256>` over name, have, want and steps, not the change number, since published contracts never change) or `NoPlan` (unreachable wants, `missing` clauses nothing ensures, `wouldHelp`: catalogued versions not running that would make a plan, and `deprecated`: versions left out for that reason, when nothing else would help).
- `Action.contract` is what a plan may rely on, and `listed` is what the catalogue says. They differ only for a version shown to meet a newer spec than it was built for (`shownToKeep`; spec 05, section 54). `contractFaults` compares what is listed.
- A plan is something new, so `Problem.usable` and `deployable` leave out deprecated actions, even those running. `contractFaults` still holds later versions to them.
- `Plan.faults(problem)` checks any plan, whoever made it.
- `Replay.of(recipe, have, actions)` runs any recipe against the contracts and names the steps passing data through that ensure nothing new (`redundant()`).
- `Demand.of(specification, request, missing, problem)` turns a missing condition into what would have to be built: a check right after the step that makes the data, sent the data and all that step was sent (`without(field)` leaves one out).
- Test cases are YAML in `src/test/resources/problems/` (a kitchen).

## Costs, and sharing a pass

- An `Action` has a `Cost` (named measures, from a version's `cost` aspect, which a catalogue adds with its own schema and version definition) and `Problem.weigh` orders the measures (first decides, then fewest steps); `Plan.cost()`, `Replay.cost()`.
- A version may say how it shares a pass (`Fusion`: `over` the rows field, `as` row-by-row or aggregate, `cost` inside a pass; a `fusion` aspect added the same way), and the planner fuses the plan it finds (`Plan.fused`, `Plan.bundles`): a `Bundle` is the longest run of fusible, in-process (`Problem.inProcess`) steps each sent the rows the one before gives back, which go nowhere else, only the last an aggregate
  - its contract is derived (requires what the parts take from outside, ensures what comes out with every condition on the way), its address is `pkg:bundle/<first>-to-<last>@1.0?hash=`, and it costs, measure by measure, its costliest part's fusion cost (`Bundle.cost`).
- The search doesn't weigh fusion yet; it fuses what it found.

## From a plan to a run

- Connected: `Catalogue.Version.contract` (`Catalogue.actions()`; a load whose versions break an earlier contract fails, and `FileCatalogue` refuses an edit that changes or removes a published contract), `InventorySnapshot.available()` (routed and answering `/health`, or in-process, plus running tooling), and `Planning.plan` in `:inventory-core` (observe, build the problem, plan; `Unobserved` if the inventory can't observe).
- `:catalogue` depends on `:planner` for the contract type.
- `PlanRecipe.of` turns a plan into a composer `Recipe` (so `:planner` depends on `:composer`): each step asks for the action's major (`bake@1.*`, so routing may serve, shadow or canary any version keeping the contract) with the plan's exact choice as `Recipe.Step.planned`, sent its `request`, each required field taken from where its clause was last ensured (`input.<field>` or `<step>.<field>`; a dataset a check or an update passed through is taken from that step, so later steps wait for it)
  - wants from several steps are gathered into a `Recipe.Result` (`pkg:schema/<outcome>-result@1.0`).
- The recipe carries the plan's address (`Recipe.plan`, null for hand-written recipes) and the composer records it on every `CallRecord` (`plan`, beside `topology`), so a run ties back to its plan.
- `Run.Completed.departures()` lists steps served by another version than planned (shadow legs and pass-throughs aside); `followedPlan()` is true when there are none.
- Departures are evidence: `EvidenceRecorder.departure` counts them, `/evidence` lists `departures`, `EvidenceView.Departure` carries them to the inventory, and the governor's holds and proposals name them (they don't gate or hold by themselves).
- A plan is the intended shape, a topology the shape that ran; a plan can also be to build a topology (system facts such as `<address> is running`): see the plan's "Plans and topologies".

## Next

- Next: those questions, then costs and composed actions.

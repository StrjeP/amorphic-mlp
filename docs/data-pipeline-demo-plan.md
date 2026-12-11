# Data Pipeline Demo — Plan

**Status: building.** Every question is decided (see "Decided"); slices 0 to 7 are built, slice 8 is next. 9 December 2026; outcomes, locations, virtual environments and expectations added 10 December 2026.

A second demo in this repo, apart from the pricing tour. It builds on the same framework (`amorphic-systems/`) and has its own app, its own environment and its own storyboard. Read with `docs/planner-plan.md`, since most of the framework work here is the planner's next iterations.

## Intention

The pricing tour ends with the planner finding a cheaper way to value an account. This demo puts the planner at the centre from the start, on a problem where the waste is easy to see and was made by how the organisation is arranged, not by anyone's mistake.

A nightly data pipeline is run by four teams, one after another. Each team was set up to own its part, so each one checks the data it is handed before trusting it, and each keeps its own staging copy so it can rerun its part on its own. That is Conway's law at work: the pipeline has the shape of the org chart. The result is correct, but the same data is checked for the same things several times and staged three times over.

The planner reads every team's contract and sees a shorter path. A check that confirms something already known adds nothing, and steps that each read the whole dataset can be done in one pass. It plans a bundled pipeline that crosses team lines, and the system proves it gives the same result by running it in shadow beside the current one, delivering its report to a shadow location under the same name, before it is allowed to serve. Going live then moves the report's live name to the data that was compared, as SQLMesh's virtual data environments do: nothing is rebuilt, and the old pipeline stays on in shadow for a while as a fallback. The quality evidence travels with the data as an envelope aspect, so every decision on the way records exactly what it relied on.

The reader is the person in charge, as in the pricing tour. They want the pipeline cheaper to run, with no team's report ever wrong, and they want evidence for each change, not a promise.

## What this demo shows that the pricing tour doesn't

| | Pricing tour | This demo |
|---|---|---|
| What changes | Where one capability runs | The shape of a whole pipeline |
| Who designed the new shape | People, until act 3 | The planner, from the first act |
| What is wasted | Calls and a network hop | Repeated checks, passes over the data, staging copies |
| What proves it | A shadow reply compared | A shadow output compared, and quality facts carried with the data |
| How it goes live | The table routes calls to the new version | The report's live name moves to the data already built and compared |
| What a fallback is | Route back to the old version | Move the name back; the old pipeline kept running in shadow |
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

The bundled pipeline runs every night beside the current one, on the same input. Both deliver the same outcome, the daily sales report, but the bundle delivers to the shadow location: the same report name in a shadow environment that nothing reads. The bundle's run carries an expectation of its own: the same quality pass and deadline as the published report, and a report equal to the published one, seven nights running. The governor watches it night by night, and checks that the quality facts the bundled run carries are the ones the current run carries, measured on the same data.

One night the bundle runs late: 06:00 passes with no shadow report. That is a breach, found by the absence of a report, not by an error, and it takes the unhappy path: the night counts against the bundle, the owners are told, and the live report, delivered on time by the current pipeline, is untouched.

### Panel 5 · Every team agrees, and the name moves

The governor proposes publishing the bundled pipeline. The proposal names the four steps it replaces and the team that owns each one, and it waits for all of them. Each approval is recorded with the evidence it was given: how many nights matched, and the quality facts on the last matching run. Once all four are in, the name waits one more night: "approved by all four teams; publishes after tonight's run if it passes." Any team may withdraw its approval before then, giving its reason. After that night's run, publishing moves the report's live name to the data the bundle already built and the governor already compared. Nothing is recomputed, so what goes live is exactly what was proved.

Had the expectation been breached for good, the bundle's workshop version would have been withdrawn with the evidence as its reason, and what came next would depend on the cause (decision 22). If the bundle's own report was wrong or late, the planner plans again without it, or says no plan is left and the problem goes to a person. If a step the bundle dropped turned out to matter, the contracts are wrong, and the owner of the broken promise is told.

### Panel 6 · The old pipeline as a fallback

The old pipeline doesn't stop. It swaps places with the bundle: it now delivers to the shadow location, still compared night by night. If the bundle goes wrong, falling back is the same move in reverse, the live name pointed at the old pipeline's report, and it is instant. Keeping the fallback is itself an expectation, specified per cycle: seven clean nights let go of the ordinary nights, but the old pipeline still runs on month ends until two of those are clean, and on quarter ends until one is (decision 21). The governor keeps it; its happy path, once every cycle is proved, is to propose the retirement.

### Panel 7 · Staging and the fallback retired

When every cycle has been proved without a fallback, the governor proposes retiring the old pipeline, like the Python service at the end of the pricing tour. The team staging copies nothing reads any more are retired, one proposal each. The teams still own their logic: it runs inside the bundle, under their contracts, and a change to any of them is a new version that earns its way in the same way.

### Panel 8 · A fix that is meant to differ

Months later, Reporting finds a bug: refunds were counted as sales. The fix is a new version of the outcome, the daily sales report 1.1, which says what changed: refunds are subtracted. Here "the reports are the same" is the wrong test, because the fix is meant to differ. The governor checks that the two reports agree everywhere 1.1 doesn't say they differ. Each row that does differ is an expected difference when the rule 1.1 gives (`refund = true`) accounts for it, or else is shown, with the corrected figures, for a person to sign off, and the fix is marked as validated by hand, as Java 1.0's rounding mismatch was decided by hand in the pricing tour. A difference that is neither is unexplained, and takes the unhappy path. The corrected reports for past nights are rebuilt in shadow, compared, and made live by moving the name, with no second rebuild. The rows that differed join the regression cases.

## Outcomes and expectations

From the notes ("Expectations" and "Weaving Expectations", in `Foundational Concepts/Expectations Driving Things/` of the vault): a data factory exists to deliver data products, and **an outcome is the product present in a store**. Outcomes chain, the product connecting one stage to the next, and the customer sees only the last. **An expectation is a qualified outcome with policies**: what "done properly" means, and what to do when it is, or isn't. The happy path delivers; a breach takes the unhappy path, where a policy acts (tell the customer, chase, fall back) and the expectation may be updated or replaced. Every real expectation has a time boundary, and the absence of an event is a state to act on. Expectations are choreographed: the outcome stays fixed while expectations are created and replaced to suit the situation, and that knowledge lives in the data system, not in a workflow tool.

In the simple world this demo needs, an expectation is a quality pass and a deadline:

```yaml
outcome: pkg:outcome/daily-sales-report@1.0
expectation:
  quality: [complete, deduplicated]   # the DQ pass: the conditions that must hold on the report
  deadline: { chase: "06:00", give-up: "07:00" }   # amber, then red (decision 24)
  happy: deliver                      # a shadow's happy path: count the night towards promotion
  unhappy: [tell-owners, hold]        # either breach
```

**The quality pass is the planner's want.** The expectation's quality list is a set of named conditions (question 1, decided), and the planner plans for exactly that set: the outcome's expectation becomes the problem's want.

**The gate is part of the expectation.** A shadow recipe carries an expectation with the same quality pass and deadline, plus a match with the published report over a number of runs. Its happy path proposes promotion; a lasting breach withdraws it. There is no separate gate (question 12, decided).

**The comparison grows in steps.** First, the reports are equal: same hash, same report. Then known differences: a version that is meant to differ says where, and a differing row is an **expected difference** (a rule the comparison can apply accounts for it), **manually validated** (a person signed off the listed rows, and the version is marked as validated by hand), or **unexplained** (the unhappy path). The rule is added when one can be written; words for a person always (question 15, decided).

## Outcomes, locations and virtual environments

The pricing demo's outcomes (`pkg:outcome/quote`, `pkg:outcome/account-value`) are replies: a request comes in, a result goes back, and shadowing compares two results in memory. A pipeline's outcome is a delivery: a report that lands somewhere, every night, that other people read. This section says how the same moves work when the result is a place.

**An outcome delivers to a location.** `pkg:outcome/daily-sales-report@1.0` gains a `delivers` aspect naming a location, `pkg:location/sales-report`. The location belongs to the outcome, not to a recipe: a recipe says how the report is made, the stage says where it lands. The published recipe delivers to the live location; a recipe widened to shadow delivers to the same location in the shadow environment.

**A dataset is an inventory item, and a location is a name.** Each dataset a run writes is an inventory item: an id given when it is written and recorded in the delivery log (`pkg:dataset/orders?id=2026-12-10.shops.1`), what it realises (`orders@1.0`), where it is stored, and its content hash. This is an `Instance` from spec 01 for data: identity, what it realises, where it lives. The id is the reference: quality facts, delivery log lines and what a location shows all name it. The hash is the check: the content must still match it when read, equal hashes mean equal content when comparing, and it is recorded once on delivery and never changes. Two nights with the same content are still two deliveries with two ids. A location in an environment is a name that shows one inventory item. This is SQLMesh's virtual data environments in the framework's own terms: environments are sets of names, data is shared between them, and promoting changes what a name shows without copying anything.

**Comparing is cheap, and promoting is exact.** Two reports with the same hash are the same report; only a mismatch needs a row-by-row comparison. Promoting the shadow makes the live name show the dataset the shadow already built, so the evidence is about exactly the data that goes live, and nothing is rebuilt. Falling back makes it show the old pipeline's again.

**The catalogue holds what is meant; the inventory shows what is there.** Each keeps the job it already has:

- *The catalogue* (changes rarely, only by decision, every change kept): the location entry (`pkg:location/sales-report`, owner, environments live and shadow), the outcome's `delivers` and `expectation`, and which recipe delivers where. That last needs nothing new: a recipe's visibility stage already says it. A published recipe delivers to live; a recipe widened to shadow delivers to shadow.
- *The inventory* (observed, changes every night, stores nothing): for each location and environment, the dataset it holds now (inventory id and hash, the run and recipe that made it, when it landed, the quality facts it carries); whether tonight's expectation is met, breached, or still waiting before its deadline; the staging copies present and whether anything reads them. This is the data inventory of the notes, "the accumulation of data products": today's inventory answers *what is running*, and this adds *what has been delivered*.
- *The delivery log*, underneath: append-only beside the dataset store, like the topology log, one line per delivery (location, environment, inventory id, hash, recipe, run, quality facts, time). The inventory reads it, as it reads `/health` today.

So **nobody moves a name directly.** What a location's live name shows follows the stage of the recipe that delivers to it, and stages change only by catalogue changes: the governor's on an approved proposal, or a person's by hand in an emergency, recorded with who made it. Promotion is publishing the shadow recipe, as it already is for the pricing demo's planned recipe; a fallback is the same change in reverse. Routine nightly deliveries never touch the catalogue: they only add to the delivery log. **A missed deadline is something the inventory sees**: no delivery for tonight by 06:00 is a problem it reports, and the governor takes the unhappy path.

**The expectation travels with the outcome.** It lives on the outcome's catalogue entry (an `expectation` aspect: quality, deadline, the happy and unhappy policies, and for a shadow how many runs must match), so each outcome carries its own; the governor's rules say what each policy proposes.

**Rejecting is withdrawing.** A shadow recipe whose expectation is breached for good is withdrawn in the workshop with the evidence as its reason, and its shadow names are dropped. The planner already skips withdrawn versions (`Candidate`), so the same plan is not offered again; it plans afresh with what is left.

**The fallback is an expectation with a time boundary.** "The old pipeline still delivers to shadow, and passes, until <date>" rests on a fact about the system, `<recipe> is running` into the shadow location, which the planner can plan for (the planner plan's "Plans and topologies": a plan can be to build a topology) and the governor keeps. When it lapses, its policy proposes the retirement.

**A fix is a new outcome version that says where it differs.** The outcome's version names its behaviour, as pricing-calc's does. A fix (1.1) declares the difference, in words and, where one can be written, as a rule (`differs: refunds are subtracted from sales; rule: refund = true`). The comparison checks agreement outside it and sorts the rows inside it into expected, manually validated or unexplained (see "Outcomes and expectations"). Replaying past nights in shadow and moving their names is how history is corrected.

## Towards data functions

The teams' steps are where this demo starts, not where it ends. A step such as Cleaning's dedupe is a specification (what it requires and ensures, and the behaviour its version names), and inside it are smaller steps, each with a specification of its own: normalise the order keys, find duplicates, keep the latest of each. Those are data functions: small, specified, versioned, proved by evidence, owned, and reusable by any pipeline that needs them.

That is McIlroy's proposal of 1968, "Mass Produced Software Components": a catalogue of components from which a builder picks, varied by their parameters (precision, robustness, time against space), rather than every builder writing their own. The framework already has most of the catalogue: entries with contracts and versions, visibility, evidence earned in shadow. What a pick list of data functions adds:

- **Specifications that compose.** A step's specification is made of its parts' specifications, by the rule the planner plan gives for composed actions: it requires what the parts require that no earlier part ensures, and ensures everything they ensure. A team's step becomes a composed action, catalogued with its parts.
- **The planner seeing inside.** With a team's step opened up into its functions, the planner can share one "normalise keys" between Cleaning and Enrichment, or drop one function from a step rather than the whole step. Redundancy at a finer grain.
- **Fusion at a finer grain.** Small row-by-row functions are what fusion (decision 11) works best on: a pass becomes a chain of functions, whichever teams they came from.
- **Parameters, as McIlroy had them.** Several versions of one function that keep its contract but differ in cost (exact or approximate distinct counts, say), and the planner choosing by cost and the expectation's quality.

In this demo, the teams' steps are the smallest units the planner sees; their insides are left closed. Opening them is the next demo's material, or a later act of this one.

## Decided

9 December 2026, with the user:

1. **Its own demo.** Not a fourth act of the pricing tour. It has its own app, environment, `demo` script, storyboard and guide.
2. **Same repo, same framework.** It builds on `amorphic-systems/`, beside the pricing demo, and the pricing demo is not touched.
3. **The planner is the focus.** Each act shows something the planner works out, with the governor and a human as before.
4. **The framework knows nothing of the demo.** The dependency rule and the "where things belong" rule from `docs/walking-skeleton-plan.md` apply as they do to pricing. A file under `amorphic-systems/` that mentions orders, shops, teams of this story or the tour is in the wrong place. Framework tests keep using the kitchen (`planner/src/test/resources/problems/`): washing vegetables twice is the neutral example of a repeated check.

Proposed then, confirmed 10 December 2026 with the story (orders to a daily sales report, four teams):

5. **Layout.** `pipeline-demo-app/` (Gradle project `:pipeline-demo-app`) and `pipeline-demo-env/` (its catalogue, workshop, instances, problems, rules, sample data and `demo` script), mirroring `amorphic-demo-app/` and `amorphic-demo-env/`. Records go to `pipeline-demo-env/.run/`, never to the pricing demo's.
6. **Neutral names in the framework.** "Team" is the demo's word. The framework says owner, a plain name on a catalogue entry, as caller is today.

10 December 2026, with the user:

7. **Outcomes deliver to locations.** The daily sales report is an outcome with a location; the current pipeline and the planned one are two recipes for it, published and shadow. The governor watches the planned one against its expectation and promotes it, or withdraws it; the old one stays on in shadow as a fallback for a period (see "Outcomes, locations and virtual environments").
8. **Data by reference, in virtual environments.** Each dataset is an inventory item: an id as its reference, what it realises, where it is stored, and its content hash as a check. A location in an environment is a name showing one inventory item. Promoting and falling back change what a name shows (how: decision 14), after SQLMesh's virtual data environments. This settles what was question 1.
9. **Expectations qualify outcomes.** An outcome carries an expectation: in the simple case a quality pass and a deadline, with happy and unhappy policies; a breach of either takes the unhappy path. A shadow's expectation adds a match with the published report, and is the promotion gate. The quality pass is a set of named conditions, the planner's want (questions 1 and 12).
10. **The comparison grows in steps.** Equality of the data first; then known differences, each differing row expected (a rule accounts for it), manually validated (a person signed off) or unexplained (the unhappy path) (question 15).
11. **The framework fuses the bundle.** Steps that work row by row say so on their entry; where the planner places such steps one after another, in-process, the composer runs them as one pass over the data, optionally ending in one aggregate (a sum feeds on the rows as they pass). The bundle's contract is derived from its parts: it requires what they require that no earlier part ensures, and ensures everything they ensure. Nobody writes the bundle, so the shorter path stays devised (question 2).
12. **Every team's step runs in one app.** The teams show as owners on catalogue entries, each with its own contract and its own staging location; the staging copies are real writes and the passes real reads, so the saving is measured, not counted. Fusion needs steps in one process, so this is also what lets the bundle run. In a real estate the teams' steps would start as separate services and be folded into the app first, as the pricing tour's act 2 shows, earning their way in by evidence; the demo starts after that fold-in to keep its story short (question 3).
13. **Cost is weighed in order: passes, then copies.** Each step's entry says what it costs (passes over the data, copies written); the planner prefers fewer passes, and between equal passes, fewer copies. No weights to tune. Runs still record the real time and bytes read and written, and the governor shows them beside the planned cost, so a catalogued cost that disagrees with what ran is itself evidence (question 4).
14. **The catalogue holds what is meant, the inventory shows what is there.** Locations are catalogue entries; which recipe delivers to which environment follows its visibility stage; the inventory reads an append-only delivery log beside the dataset store and shows what each location holds, tonight's expectation state and the staging present. Names follow stages, and stages change only by catalogue changes, so promotion and fallback are recorded decisions and routine deliveries never touch the catalogue (questions 10 and 11).
15. **Every team whose step a bundle replaces approves it, for now.** The proposal waits for each owner; the tour asks once per team ("approve as Cleaning?"), and each approval is recorded with the evidence that team saw. Publishing is a single catalogue change made only once every owner has said yes. A refusal leaves the bundle in shadow, still delivering and watched, with the refusal and its reason recorded; it is not a breach of the bundle's expectation, and the team can be asked again. Later, auto-approval: an owner may let the system decide for them when the evidence meets a stated bar (an expectation of its own, say thirty matching nights), and the decision is recorded as the system's, naming that bar (question 5).
16. **No canary: shadow, then publish, with the fallback.** The shadow runs on the real input every night and the comparison covers the whole report, so a canary would learn nothing more; a canary by region would make one night's live report the work of two pipelines. The risk a canary covers, going wrong once live, is covered by the fallback. For data flows too big to shadow whole, sampling is possible: shadow a share of partitions or records and compare those, as the agent pipeline plan shadows a sample of tickets; the expectation then says how much is sampled (question 6).
17. **Each step is a `check` or a `transform`.** A check passes the data through untouched or stops the run; a transform changes rows. The planner treats both alike: a step whose ensures are already held adds nothing. The evidence treats them differently: each step the bundle drops records, in the current pipeline's runs, whether it failed (a check) or how many rows it changed (a transform), and the bundle's expectation gains a line per dropped step, "never failed" or "never changed a row" over the shadow nights. A dropped transform that did change rows takes the unhappy path and names the step, and shows that the contract upstream is not kept (question 7). *Amended 10 December 2026, in slice 2:* both create facts, but a check **finds** what it ensures (true on the runs where it passes) where a transform **claims** it (true on every run). The planner marks each fact claimed or found, and rests a plan on a check finding what nothing earlier claims only where evidence of runs (`Passed`) shows the check passes on such data; without it, a plan that skipped duplicate removal and relied on Enrichment's check would stop on any night with duplicates. A third kind, `update`, passes the same dataset through but changes it (washing a pan), and claims what it ensures.
18. **Facts are held about a particular dataset.** At plan time a dataset is known by where it comes from in the plan (`input.shops`, `dedupe.orders`), the source `PlanRecipe` already works out; facts are held per dataset, not per schema, so washing one pan doesn't wash the other. Contracts don't change: using a step, the planner chooses which held dataset of the right schema goes into each field, and the plan records the choices. A check's output is its input dataset, now holding more facts; a transform's output is a new dataset holding only what it ensures and `keeps`. At run time each source is an inventory item, its id the reference and its hash the check (decision 8), and the quality facts are recorded against the id. Where only one dataset of a schema is held, it is chosen without asking, so existing problems plan as before (question 8).
19. **The teams' steps stay published; the bundle is seen by those it concerns.** Each team's step stays published and usable on its own: the bundle is fused from them, the old pipeline still runs them as the fallback, and another outcome may need one of them. The bundle's recipe starts private, as planner recipes do, but is visible to the planner, the governor and the owners of every step it replaces, since they must approve it (decision 15). The planner works that list out from the owners of the replaced steps (`PlannedRecipes`); nobody types it (question 9).
20. **Steps are specified, and specifications compose.** Each team's step has a specification (its contract and its behaviour version), and is itself made of smaller steps with specifications of their own: Cleaning's dedupe might be normalise keys, then find duplicates, then keep the latest. The direction is a catalogue of small data functions, each specified, versioned and proved by evidence, from which pipelines are planned and fused: McIlroy's catalogue of mass-produced components, picked by their parameters ("Mass Produced Software Components", NATO Software Engineering Conference, 1968). This demo starts with the teams' steps as the smallest units the planner sees; the planner's composed actions (iteration 3) and fusion (decision 11) are the way down to smaller ones. See "Towards data functions".
21. **The fallback is held per cycle, by clean runs, as specified.** The old pipeline's expectation says, for each cycle the report has, how many clean runs in a row the new pipeline needs before the fallback for that cycle is let go, and a ceiling for each:

    ```yaml
    fallback:
      daily:       { clean: 7, ceiling: 30 }   # nights
      weekly:      { clean: 4, ceiling: 8 }    # week ends
      month-end:   { clean: 2, ceiling: 4 }
      quarter-end: { clean: 1, ceiling: 2 }
    ```

    The fallback dials back as each cycle is proved: after seven clean nights the old pipeline stops running on ordinary nights but still runs, in shadow, on week ends, month ends and quarter ends until those too are clean. A breach resets that cycle's count; reaching a ceiling takes the unhappy path (tell the owners, a person decides). Ending a cycle's fallback early is a proposal the owners approve (decision 15); falling back is always allowed without approval to start, recorded with who did it, and marks the new pipeline's expectation breached. Promotion need not wait for a quarter end: the fallback covers the cycles not yet proved (question 13).
22. **A rejection acts by its cause.** A shadow recipe whose expectation is breached for good is withdrawn, recorded with its evidence, and not offered again. Then: if the recipe's own result was wrong or late, the planner plans again without it; a new plan is a new workshop recipe that earns its way in from the start, and no plan sends the problem to a person with the planner's `wouldHelp` list. If a dropped step turned out to matter (a transform that changed rows, decision 17), planning again won't help, because the contracts are wrong: the problem goes to the owner of that step's upstream contract, naming the step, the rows and the nights (question 14).
23. **Datasets are kept while referenced, then by retention per cycle; the record is never deleted.** Nothing is deleted while a location shows it, a fallback still held for its cycle needs it, a decision in the log relied on it, or an open fix may replay it. After that, retention is specified per cycle, like the fallback (say daily outputs 30 days, month ends a year, quarter ends seven years, as the outcome's owner sets). Inputs are kept longer than outputs, since replaying a fix needs the nights' inputs and rebuilds the outputs. When a dataset's bytes go, its delivery log line stays, with its inventory id, hash and quality facts, so a rebuild can be proved to match the original (question 16).
24. **A fixed set of unhappy-path actions, and two time boundaries.** An expectation names actions from a set the governor knows: `tell-owners` (record the breach, tell the owning teams), `hold` (a shadow stops counting towards promotion, or the live report stays as it is), `withdraw` (a workshop recipe, by cause, decision 22), `fall-back` (propose the publishing change in reverse, decision 14) and `hand-to-person` (the problem and its evidence in front of a person). A deadline has two boundaries, as in the notes:

    ```yaml
    deadline:
      chase: "06:00"     # amber: not there yet, tell-owners
      give-up: "07:00"   # red: stop waiting, fall-back if a fallback is held, else hand-to-person
    ```

    During the fallback period a late new pipeline is covered by the old one's on-time, passing shadow report, and the new pipeline's clean count resets. Actions as catalogued steps the planner can plan with (an unhappy path as an outcome of its own) come later, once the fixed set shows which are needed (question 17).
25. **Expectations are part of the framework from the start.** They aren't about data: a quote could carry one (a price within 200 ms), and so could an agent's reply (passes its eval slice). The framework holds the `expectation` aspect, the two time boundaries, the five actions and the watcher that notices absence; its tests use neutral examples (dinner on the table by 19:00, everything cooked; chase at 18:45, order a takeaway at 19:30). The data quality pass is this demo's list of conditions, nothing more. The pricing demo's gates stay as governor rules until it is reworked, a follow-up once expectations have proved themselves here. Slice 6 does framework work under the usual rule: no demo words in `amorphic-systems/` (question 18).
26. **A wait of one cycle before publishing, and approvals that can be withdrawn.** After the XRP Ledger's amendments. Once the last owner approves, the proposal waits: the name moves only after the next cycle's shadow run (for the daily report, the next night) has met its expectation, so evidence is still counted in cycles (decision 21). During the wait any owner may withdraw, naming the cause and the evidence, as rejecting does (decision 22); each approval records the evidence it relied on, and a withdrawal records what changed. A breach during the wait stops it as a withdrawal would: the approvals are kept but marked as given on earlier evidence, so owners approve again without starting over. No quorum for now: every owner approves (decision 15); a share of owners belongs with auto-approval, for outcomes with many owners. The ledger cannot undo an activation, hence its high bar and two-week wait; here the fallback covers the risk after the name moves, so one cycle is enough (question 19).

## What exists and what is missing

Read against the code on `main` at 6fdc4c9; the framework is unchanged at 1577015 apart from the version renumbering.

| Needed | What exists | What is missing |
|---|---|---|
| **Quality checks as contract clauses** | `Clause` is `<schema> [is <condition>]`, evaluated against `Facts`; facts held stay held (`Facts`, `Contract`). | Nothing for a plain check: `check-duplicates` requires `orders` and ensures `orders is deduplicated`. Two gaps below (several conditions on one field, and keeping a condition across a transform). |
| **A second check is visibly redundant** | The planner already never schedules an action whose ensures are all held (`Planner.search`: "would ensure nothing new"). So the planner's own plans never repeat a check. | Saying so about a recipe someone else wrote. There is no way to replay a hand-written recipe against the contracts and get "step X ensures nothing new: `orders is deduplicated` was ensured by step Y". This is the headline, and it is small. |
| **Several conditions on one field** | One clause per field (`Contract`), and the planner plan defers "proved and covered" to conditions as expressions. | A dataset that is deduplicated *and* has every field. Either a field carries a set of conditions, or conditions become expressions now. |
| **Facts about a particular dataset** | Facts are per schema (`Facts`); `PlanRecipe` works out each required field's source from where its clause was last ensured. | Facts keyed by dataset (its source in the plan); the planner choosing a held dataset of the right schema for each field and recording the choice; `PlanRecipe` taking the choices from the plan; the plan's address covering them. |
| **A condition kept across a transform** | Facts are per schema and never go away. A transform ensures a new schema with whatever conditions its contract names. | A way to say "the join keeps every condition its input had", rather than listing them. Without it, every transform's contract must repeat the conditions, and a contract that forgets one is exactly the trust gap that made the teams re-check. Meyer's frame rule: a `keeps` clause. |
| **Plans shaped as graphs** | A recipe's steps are a list, but each step's `with` can name any earlier step, so the data flow is already a graph. `PlanRecipe` works out each input's source. | Showing the plan as a graph; running steps that don't depend on each other at the same time; wants that come from more than one step (`PlanRecipe` needs every want from the last step). The pipeline's two inputs (orders and customers) are the first real need. |
| **Composed (bundled) actions** | Listed as planner iteration 3, with the rule: requires what the parts require that no earlier part ensures, ensures everything they ensure. | All of it: a `row-by-row` (or aggregate) mark on a step's entry, the derived contract, the bundle's own address and version, its cost, and the composer running a chain of marked steps as one pass. |
| **Cost in passes and staging** | `Planner.stepCost` is 1 and `estimate` 0, with a note that iteration 2 changes only those. Story 2 counts calls per run (`Run.calls()`, `outcomes[].cost`). | A cost aspect on catalogued versions (passes over the data, copies written), the planner reading it, and runs recording what they actually did, so the governor compares passes rather than calls. |
| **Outcomes that deliver to a location** | Outcomes with recipes in the catalogue (spec 04); a recipe shadow runs beside the served recipe as its own plan (`Run.RecipeShadow`), and evidence compares the two results (`outcomes[].against`). | Steps that write. Today every step is a pure call and every outcome a reply. A `delivers` aspect on the outcome, a location per environment, and a shadow run that delivers to the shadow environment. |
| **Datasets as inventory items, locations as names** | `Instance` names a manifestation (identity, realises, host); topologies and plans carry content hashes; `TopologyLog` is an append-only log read back on start. | A local dataset store whose items have ids, record what they realise and carry their hash as a check; location entries in the catalogue (a `location` model); an append-only delivery log beside the store. |
| **Promotion and fallback follow the stage** | Publishing a recipe is a catalogue change (`CatalogueChange`, `publish`); the governor proposes, a human approves; a recipe's visibility stage is already in the catalogue. | A delivering recipe writing to the environment its stage names; a location's live name showing the latest passing delivery of the published recipe; a fallback proposal that is the publishing change in reverse. |
| **An inventory of deliveries** | `ObservedInventory` reads the table, `/health`, evidence and the catalogue on every call, storing nothing, and reports problems. | Reading the delivery log: what each location and environment holds, tonight's expectation state, staging present and unread, and a missing delivery after its deadline reported as a problem. |
| **Expectations on outcomes** | Gates are rules in `governor-rules.yaml` (`recipe-shadow` with a gate of matching results); facts held are known to the planner (`Facts`). | An `expectation` aspect on the outcome entry (quality, deadline, happy and unhappy policies, runs to match for a shadow); the governor reading it; the planner taking its quality pass as the want. |
| **A deadline noticed by absence** | Everything the governor sees today arrives: a call, a reply, a health check. | Something that notices a report that hasn't come by its deadline and records the breach, so a missing event is a state the governor can act on. |
| **Rejecting withdraws** | Withdrawn versions carry a reason and the planner skips them (`Candidate`). | The governor proposing a withdrawal when a shadow recipe's expectation is breached for good, with the evidence as the reason, and dropping its shadow names. |
| **The fallback held as an outcome** | Plans can in principle build a topology (planner plan, "Plans and topologies"). | System facts (`<recipe> is running` into a location, until a date) the planner can plan for and the governor can keep, and a retirement proposal when the period ends. |
| **A fix that differs on purpose** | Versions name behaviour; a mismatch at stage 1 was decided by a person (pricing tour). | A `differs` declaration on an outcome version, a comparison that checks agreement outside it and lists the rows inside it, and replaying past runs in shadow. |
| **Quality facts carried with the data** | An envelope has named aspects, each with its own schema; replies already carry an `instance` aspect the composer reads. | The composer passes only each step's primary aspect on. A `quality` aspect would need to be carried from step to step, added to as checks pass, and recorded with the run. |
| **Decisions cite the evidence** | Every approval is recorded with who, rule, why, evidence and result (`DecisionLog`). | The evidence in a decision is a summary today. It should name the quality facts it relied on, by the dataset they were measured on. |
| **Approval across team lines** | One approver per proposal (`?by=`). | Owners on catalogue entries, proposals that list the owners of every step they replace, approval that waits for all of them, then a wait of one cycle that meets the expectation, during which an approval can be withdrawn with a cause and a breach stops the wait (decision 26). |
| **Retiring staging and the fallback** | The governor retires a service once its shadow has served its purpose (`retire-service`). | The same move for a staging copy that nothing reads, and for the old pipeline when its fallback period ends. |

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
- **Facts belong to a dataset, not a schema.** A `union` taking `a: orders@1.0 is deduplicated` and `b: orders@1.0 is deduplicated` yields a new dataset that is not deduplicated: the same order can arrive from both feeds. Because a transform's output holds only what it ensures and `keeps`, the planner sees this and plans a dedupe after the union; held per schema, it would think the work was done (decision 18).
- **A check that changes the data is not a pure check.** A duplicate check that only fails the run can be dropped when duplicates are already gone. A step that quietly removes duplicates is a transform, and dropping it is safe only if the evidence shows it removed nothing. The contract says which it is (decision 17).

## Slices

Each slice ends with the pricing tour still passing unchanged and this demo's acceptance step passing. Framework work in each slice is general, tested with the kitchen, and lands in `amorphic-systems/`; the demo's part lands in `pipeline-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **Groundwork.** `pipeline-demo-app/` and `pipeline-demo-env/`, sample data, the four teams' steps as local capabilities in one app (decision 12), each with its own owner and staging location, and the current pipeline as a hand-written recipe. Each run records its passes and copies. The dependency check covers the new app | `pipeline-demo-env/demo run` produces the daily report and says "8 passes, 3 copies"; the pricing tour is unchanged |
| 1 | **Quality as contracts, and the explanation.** Several conditions per field, `keeps`, and the `check` or `transform` mark in `Contract`; facts held per dataset, with the planner choosing a dataset for each field (framework, tested with the kitchen: two pans, and a merge that loses "washed" unless its contract keeps it). Contracts for every team step. A replay of any recipe against the contracts that names the steps ensuring nothing new | `demo explain` names Cleaning's field check, Enrichment's duplicate check and Reporting's two checks as redundant, each with the step that first ensured the fact; the pricing and kitchen problems plan as before |
| 2 | **Cost in passes and staging.** A `cost` aspect on catalogued versions (a new aspect needs only a model and schema in the catalogue, spec 05 pass 4); `Planner.stepCost` reads it; runs record actual passes and copies; evidence compares them | The planner's plan for the report is cheaper than the hand-written recipe by its own measure, and `/evidence` shows both |
| 3 | **Graph-shaped plans.** Plans and recipes show which step feeds which; independent steps may run at the same time; a final step may gather wants from several steps | The orders and customers branches show as a graph, and the plan's recipe runs them side by side |
| 4 | **Bundled actions.** A composed action with a derived contract, its own address and version, and a cost below its parts'. The planner may plan a bundle of steps that each make one pass over the same data, and the composer fuses it: row-by-row steps run in one pass, ending in the sum (decision 11) | The planner plans Intake's check, then one bundle: 2 passes and 1 copy |
| 5 | **Quality travels with the data.** The composer carries a `quality` aspect from step to step: each fact, the step and instance that ensured it, what it measured (rows checked, rows rejected), and the dataset it was measured on. Run-time checking of ensures adds to it | Every run's report carries its quality facts, and a check that fails shows on the run that failed it |
| 6 | **Outcomes that deliver, in virtual environments.** Datasets as inventory items (id as reference, hash as check); environments as names; a `delivers` aspect on the outcome; a shadow recipe delivers to the shadow environment; reports compared by hash, then row by row on a mismatch, with the quality facts of the two runs; an `expectation` aspect on the outcome (quality pass and deadline, happy and unhappy policies), and a deadline noticed by absence | The bundle delivers beside the current pipeline for a week of sample nights; the evidence shows matching reports and matching facts against its expectation, and a forced late night shows a breach on the unhappy path with the live report untouched |
| 7 | **Promote, withdraw, fall back.** The inventory reads the delivery log; publishing the shadow recipe makes the live name show its latest delivery; a lasting breach withdraws the shadow recipe with its evidence; the old recipe keeps delivering to shadow as a fallback held for a period, and a fallback is the publishing change in reverse | `demo inventory` shows what live and shadow hold; `demo decisions` shows the promotion with no rebuild; a forced failure shows a withdrawal; `demo fallback` brings the old report back instantly |
| 8 | **Approval across teams, and retiring.** Owners on catalogue entries; proposals name every owner whose step they replace and wait for all, then for one more cycle that meets the expectation, any approval withdrawable meanwhile; decisions cite the quality facts they relied on; staging nothing reads, and the old pipeline once its fallback period ends, are retired, one proposal each | `demo decisions` shows four team approvals for the bundle, each citing the same evidence, the wait and the night that ended it, then the retirements; a withdrawn approval in a test stops the wait |
| 9 | **A fix that differs on purpose.** A `differs` declaration on an outcome version, in words and optionally a rule; agreement checked outside it; differing rows sorted into expected, manually validated (signed off, the version marked so) or unexplained; past nights replayed in shadow and promoted by moving names | Panel 8: the refund fix approved on its listed rows, history corrected with no second rebuild |
| 10 | **Tour, storyboard and guide.** `demo tour` tells the eight panels in plain words from the reader's side; a guide captured from a fresh clone | A newcomer can follow the guide and the tour without reading the code |

Slices 1 and 2 can be built in either order. Slice 1 alone is a demo worth showing: it is the headline.

## Questions

Question 1 of the first draft (where the data lives) is settled: by reference, in virtual environments (decision 8). The rest, renumbered:

1. **Several conditions per field.** *Decided 10 December 2026 (decision 9): a set of named conditions now* (`orders@1.0 is complete, deduplicated`), *which is also the expectation's quality pass; expressions later.* Either is evaluated through `Clause.evaluate`, so the planner doesn't change.
2. **Who builds the bundle.** *Decided 10 December 2026 (decision 11): the framework fuses it,* for row-by-row steps placed one after another in-process, optionally ending in one aggregate. Writing it by hand would make the shorter path designed rather than devised. A hand-built first cut stays open as a fallback if fusion proves too much.
3. **Teams as services or as code.** *Decided 10 December 2026 (decision 12): one app, in-process,* with the teams visible as owners and staging locations. Starting from separate services and folding them in first is the same approach as the pricing tour's act 2, left out here to keep the demo short.
4. **How cost is weighed.** *Decided 10 December 2026 (decision 13): in order, passes first, then copies;* measured time and bytes shown beside it as evidence.
5. **Who approves a bundle.** *Decided 10 December 2026 (decision 15): every owning team, for now;* a refusal leaves the bundle in shadow. Auto-approval, where the system decides for an owner against a stated bar, comes later.
6. **Canary for a batch pipeline.** *Decided 10 December 2026 (decision 16): no canary;* shadow, then publish, with the fallback. Sampling the shadow is noted for flows too big to shadow whole.
7. **Checks with side effects.** *Decided 10 December 2026 (decision 17): each step is marked `check` or `transform`;* the planner treats them alike, and the evidence proves each dropped step did nothing.
8. **Two datasets of one schema.** *Decided 10 December 2026 (decision 18): designed now.* Facts are held per dataset, known by its source in the plan and by its inventory id at run time.
9. **Visibility of a bundle.** *Decided 10 December 2026 (decision 19): the teams' steps stay published; the bundle's recipe is visible to the planner, the governor and the owners whose steps it replaces,* worked out by the planner.
10. **What a location is.** *Decided 10 December 2026 (decision 14): a catalogue entry of its own* (`pkg:location/sales-report`, with owner and environments), so two outcomes can be refused the same location and readers told when it changes.
11. **Who may move a name.** *Decided 10 December 2026 (decision 14): nobody directly.* A name follows the stage of the recipe that delivers to it; stages change by catalogue changes, the governor's on an approved proposal or a person's by hand, recorded with who made it.
12. **Where the gate lives.** *Decided 10 December 2026 (decision 9): in the expectation, on the outcome's entry.* The governor's rules say what each policy proposes.
13. **The fallback period.** *Decided 10 December 2026 (decision 21): clean runs, specified per cycle* (daily, weekly, month end, quarter end), each with a ceiling; the fallback dials back as each cycle is proved.
14. **What a rejection triggers.** *Decided 10 December 2026 (decision 22): by cause.* Plan again when the recipe itself failed (a person if no plan is left); tell the owner of the upstream contract when a dropped step mattered.
15. **How a fix declares where it differs.** *Decided 10 December 2026 (decision 10): in words for a person always, plus a rule over rows (`refund = true`) when one can be written.* Rows the rule accounts for are expected differences; the rest are signed off (manually validated) or unexplained. Whether the changed contract clause should also be readable by the planner is left for later.
16. **Keeping old datasets.** *Decided 10 December 2026 (decision 23): kept while referenced, then by retention per cycle,* inputs longer than outputs, and the delivery log line never deleted.
17. **What the unhappy path may do.** *Decided 10 December 2026 (decision 24): a fixed set of five actions for now* (`tell-owners`, `hold`, `withdraw`, `fall-back`, `hand-to-person`), *and two time boundaries, chase and give up;* actions the planner can plan with later.
18. **Expectations in the framework or the demo.** *Decided 10 December 2026 (decision 25): in the framework from the start,* with neutral tests; the pricing demo's gates stay as they are until it is reworked.
19. **A countdown before publishing, and approvals that can be withdrawn.** *Decided 10 December 2026 (decision 26): a wait of one cycle after the last approval, approvals that can be withdrawn with a cause, a breach stops the wait; no quorum for now.* After the XRP Ledger's amendment process, where a change activates only after more than 80% of trusted validators support it for two weeks straight, any withdrawal stops the countdown, and support was pulled in December 2026 when formal verification found problems. Today the last owner's approval publishes at once. Instead: once every approval is in, a short countdown runs (say until the next night's run completes), during which any owner may withdraw on new evidence, and a quorum rule (a share of owners) is available for outcomes with many owners. Differences worth keeping: activation on the ledger cannot be undone, which is why its bar is high and its wait long, while here the fallback covers the risk after promotion; and the ledger records votes, while here each approval records the evidence it relied on.

## Out of scope

- Real data infrastructure (Spark, Airflow, a warehouse). The pipeline runs on a few thousand rows on one machine; what matters is the shape and the evidence.
- Streaming. A night's run is a batch.
- Attaching new demands to running work (DAG amortisation), and planning by value as well as cost.
- Authenticated identity for approvers (see Future story 6 in `docs/walking-skeleton-plan.md`).
- Auto-approval (decision 15): an owner letting the system decide against a stated bar. The decision log already records who decided; the system would be one more "who". With it, a quorum (a share of owners, decision 26) for outcomes with many owners.
- Opening the teams' steps into data functions (decision 20, "Towards data functions"): the planner sees each team's step whole in this demo.

## Progress

| Slice | State |
|---|---|
| 0 | Built 10 December 2026: `pipeline-demo-env/demo run` delivers the report and says "8 passes, 3 copies". The app runs without Docker (`java -jar`), since it is one app. Passes and copies are the demo's own `work` in each step's reply until slice 2 |
| 1 | Built 10 December 2026: clauses with several conditions, `check` or `transform`, `keeps`, facts per dataset and `Replay` in the planner (kitchen: `salad`, `salad-kept`, `several-conditions`); contracts for every team step; `demo explain` names the four checks that add nothing. Existing plans keep their addresses |
| 2 | Built 10 December 2026: `Cost` (named measures) on actions, a problem's `weigh` order, and a cheapest-path search (kitchen: `cheapest`, `quickest`); a `cost` aspect added by the demo's catalogue (schema and `pkg:model/version@1.1`); facts claimed or found, with `Passed` evidence before a plan rests on a check (decision 17 amended; kitchen: `taste`, `taste-passed`). `demo plan` gives intake, dedupe, join, sum: 4 passes and 3 copies against the recipe's 8 and 3; runs record each step's catalogued cost beside what it did, and `demo evidence` shows both |
| 3 | Built 10 December 2026: a recipe is a graph (`Recipe.feeds`, `Recipe.waves`), the composer runs each wave's steps side by side, and a result may be gathered from several steps (`Recipe.Result`; plan recipes gather wants from several steps). In the demo Enrichment picks the customer list and join 2.0 takes it as an input (1.0 withdrawn for reading it behind its contract), so `demo plan` shows the orders and customers as two branches and `demo run-plan` runs the plan's recipe with them side by side: 4 passes and 3 copies |
| 4 | Built 10 December 2026: a version may say how it shares a pass (a `fusion` aspect: the rows field, row-by-row or aggregate, its cost inside a pass), and the planner fuses the plan it finds into bundles: composed actions with a derived contract, an address of their own and a cost (the costliest part's, measure by measure). The composer runs a bundle as one pass where every part runs in-process, each row going through every part, and one by one otherwise. In the demo dedupe, the join and the sum fuse: Intake's step, then one bundle, 2 passes and 1 copy, with the same report. The search doesn't weigh fusion yet: it fuses the plan it found |
| 5 | Built 10 December 2026: a `quality` aspect on the envelope (`Quality`: each fact's dataset, condition, whether it held and what was measured), stamped by the composer with the step and instance that measured it, sent to each step about the data it is sent, and carried on the outcome's reply, or its error. Each team step checks at run time what it ensures and reports it; facts measured inside a pass name the pass. `demo run` shows the facts the report carries, and a till-fault night (2026-12-11) stops at Intake's check with the fact that failed. Facts are about dataset references for now; slice 6 makes them inventory ids |
| 6 | Built 11 December 2026: `:expectation` (the expectation aspect, its two boundaries, the seven actions, and a watcher that judges a cycle whether or not anything arrived) and `:delivery` (datasets as inventory items with an id and a hash, deliveries, an append-only delivery log) in the framework, with neutral tests; the root's outcome model at 1.2 and a location sort. The report's location and expectation are catalogue changes; reports are written under their content's hash. The planner's recipe goes into a workshop and is widened to shadow by hand, with an expectation adding a match over 7 nights; the composer runs it beside the published recipe and it delivers to shadow. Nights are simulated (each run starts at 02:00 the morning after). A week of nights matches 7 of 7, same hash and matching facts; a forced late night is chasing at 06:30 and breached at 07:15, on the unhappy path (tell-owners, hold), with live untouched. Left for later: staging copies as inventory items (only delivered reports are), quality facts naming inventory ids, and the row-by-row comparison is exercised only when hashes differ |
| 7 | Built 11 December 2026: the inventory reads the delivery log (`demo inventory`: what live and shadow hold, each recipe's part); the published catalogue is served from a copy the governor appends to. The governor proposes publishing a trial that met its expectation and withdrawing one whose own report was wrong (a late night only holds); approving publishes and moves the names to reports already made, nothing rebuilt, and the old recipe stays in shadow as the fallback, compared every night (the composer runs an older recipe at stage shadow beside the one serving). `demo fallback` is the reverse, at once, recorded with who and why; the recipe goes back on trial. A forced fault in the pass (`--fault-in-pass`) shows a withdrawal; outcome versions can now be withdrawn (root outcome model 1.3). One approver for now; every owner's approval, the wait of one cycle, the fallback held per cycle and retiring are slice 8. The governor's rules live in the demo for now |
| 8 to 10 | Not started. Slice 8 next |

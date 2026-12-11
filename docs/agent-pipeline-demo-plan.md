# Agent Pipeline Demo — Plan

**Status: draft for discussion.** Nothing is built. The decisions so far are under "Decided"; the rest waits on "Questions". 9 December 2026; recorded responses, and permission, anonymising and blocking, decided 11 December 2026, and "What exists" read again after the data pipeline demo; the story refined the same day so the system proposes two new safety gates.

A third demo in this repo, apart from the pricing tour and the data pipeline demo (`docs/data-pipeline-demo-plan.md`, built). Its name is **Judging the answer**, the third of the series in the root README: *Moving the work* shows shapes changing safely, *Reshaping the pipeline* shows the system proposing the shape, and this one shows the system adding what the shape lacks. It builds on the same framework (`amorphic-systems/`) and has its own app, its own environment and its own storyboard. Read with `docs/planner-plan.md` and future story 7 in `docs/walking-skeleton-plan.md` (a build earns the specification versions it realises).

## Intention

The pricing tour proves every change by an exact comparison: the shadow's price is the served price, to the penny, or it isn't. That is the easy case. This demo takes the same moves to a pipeline whose steps are prompts on language models, where the output is prose and two good answers are rarely the same text.

The reader has just taken charge of a support-reply pipeline. A customer writes in; four steps run, each a prompt on a large model: classify the ticket, pull out the facts (order, dates, amounts), look up the policy that applies, draft the reply. It mostly works. Last month it told some customers they could have refunds they weren't entitled to, and nobody can say whether that is fixed, or what last week's prompt edit broke.

They want three things, the pricing tour's three goals in a new setting:

1. **No customer gets a wrong answer, shown by evidence.** A prompt change goes live only once it has earned it, never as a big-bang edit. When the evals fail, the prompt is refined, and the refinement earns its way in like any other new version.
2. **Pay less per ticket,** once the evidence shows a smaller model, or plain code, does a step as well.
3. **A shorter path, devised rather than designed.** The planner finds that fewer calls reach the same outcome.

The point of the demo is that "the same answer" stops meaning equal text, and the framework still holds: the comparison becomes a judgement, the judge is itself a versioned capability with evidence of its own, and the gates read pass rates by slice instead of a count of mismatches.

**The system adds functionality as well as rearranging it.** In the other demos the planner works with the steps that exist. Here, when the evidence shows the pipeline is unsafe, the governor proposes a new requirement on the outcome, a person approves it, and the planner meets it by putting a step into the pipeline that was never there: a safety gate, proved and published like any other change. This is the capability the demo adds to the series.

There is a further point, which the other demos never had to face: shadowing sends a customer's words somewhere new. Comparing a candidate prompt, or a cheaper model, against the one serving means the ticket goes to that model too. In real use that needs permission on record, signed with whoever runs the model, and the calls go through layers that anonymise the ticket and block what must not leave. The demo shows those layers as the framework's own moves: permission as a catalogue fact the governor checks, anonymising as a gate the planner adds and can't then plan around, and blocking as a decision on record.

**Nobody burns tokens.** The demo never calls a model. Every model response it shows is recorded, kept in the repository and the same on every machine, so the tour and the guide run offline and give the same result every time. The tour says so, as the data pipeline demo says its nights are simulated.

## What this demo shows that the pricing tour doesn't

| | Pricing tour | This demo |
|---|---|---|
| What a version names | A behaviour (round HALF_EVEN) | A prompt's behaviour; the model is the implementation |
| What proves a version | Golden vectors, then shadow comparisons | An eval run, then shadow comparisons |
| How two answers compare | Exactly | Exactly for fields; judged for prose |
| What the evidence looks like | Mismatches: zero or not | Pass rates by slice, with a margin for noise |
| Where a new version comes from | A person writes Java 1.1 | A refiner reads the failed evals and proposes the next prompt |
| What the shadow costs | Nothing much | Real money per call, so the governor shadows a sample |
| Who may see the data | Anyone the table routes to | Only a model with permission on record for that use, and only once the ticket is anonymised |

## The story, step by step

The pipeline answers support tickets for a small shop. Each ticket goes through four steps, all published at version 1.x on Claude Opus 5.5:

- **classify:** what kind of ticket this is (refund, delivery, account, other);
- **extract:** the order, its date, the amount, what the customer asks for;
- **policy:** the policy text that applies (today a model call that reads the whole policy document);
- **draft:** the reply, which must give the right decision, cite the policy and keep the shop's tone.

Two more capabilities are in the catalogue, written as code and used by no recipe at the start. The system brings each in as a gate when the evidence calls for it:

- **refund-rule** (code): checks a drafted refund decision against the shop's policy rules (the window, partial refunds, exclusions), ensuring `decision is policy-checked`;
- **anonymise** (code): replaces names, emails, phone numbers, addresses and card numbers with placeholders, keeps the order reference, and reports what it removed as quality facts that travel with the ticket, ensuring `ticket is anonymised`. The placeholders are filled back in after the last model step, inside the app, so the customer's name reaches the reply and no model.

The tickets are invented, every one; no real customer's words are in the repository. The eval set is a few hundred tickets with known right answers: the category, the extracted fields, the correct decision (refund, partial refund, refuse, hand to a person) and the policy clause it rests on. It is sliced by kind, so a regression in one kind can't hide behind a good average.

## Storyboard sketch

Plain words, one paragraph per panel, as in `docs/articles/what-this-demo-shows.md`. Pictures come later.

### Act 1 · Evals refine the prompt

**Panel 1 · The pipeline as it is.** Four steps, one stream of live tickets answered throughout. The eval set runs against the published pipeline: 94% overall, but 71% on "refund outside the window". The failures are listed, each with the ticket, the reply and what was wrong.

**Panel 2 · A refinement, caught.** The refiner reads the failures and proposes `draft-reply@2.1` into the workshop, private to it. The evals pass the refund slice and fail "partial refund": the new prompt now refuses those too. The governor holds, naming the slice and the margin. This is Java 1.0's rounding bug again, caught the same way, before any customer saw it.

**Panel 3 · The regression becomes a case.** The partial-refund tickets that 2.1 got wrong join the eval set, as the rounding mismatch became `RoundingRegressionTest`. The refiner proposes 2.2. Every slice holds or improves.

**Panel 4 · Proved in shadow, then published.** The governor proposes widening 2.2 to shadow. Live tickets get both replies (the customer sees only the published one), and the judge compares them: same decision, same policy clause, tone within bounds. After enough agreement, the governor proposes publishing, and you press Enter. The decision is recorded with the eval run and the shadow evidence it relied on.

### Act 2 · The system adds a safety gate

**Panel 5 · A gate from failures.** A better prompt fixed the refund slice, but the evidence still shows the risk: every wrong refund in panel 1 was a decision the shop's own rules could have caught. The governor proposes a new requirement on the outcome: a reply that grants a refund must carry `decision is policy-checked`. A person approves it, and it is recorded with the failures it rests on. The published recipe no longer meets the outcome, so the planner plans again and finds a recipe that does, by putting the `refund-rule` check between draft and send. Nobody drew it in. The new recipe is proved like any other: the evals (every refund case now checked, and the cases the check stops handed to a person), then shadow, then publish.

**Panel 6 · A gate from permission.** The evals say Claude Haiku 5.5 does classify and extract as well, on prompts that keep the same contract, and the governor would shadow it on a sample of live tickets. The catalogue says customer text may go to that model only once anonymised, and only under a permission on record for that use. So the governor holds, naming the missing permission; once the agreement is recorded (who signed, when, for what uses), the planner meets the model's requirement by putting the `anonymise` step ahead of it. The safeguard arrives with the change that needed it, and every call to the model carries the anonymiser's facts: what was removed, from which ticket.

On the way, one ticket arrives with a card number the anonymiser can't place (written with spaces, inside a sentence). The blocking rule catches what is left that looks like a card number, the ticket goes to no model, and it is handed to a person, recorded like any decision with its evidence. The anonymiser's next version handles it, and earns its way in like any other.

### Act 3 · Smaller, and shorter

**Panel 7 · Something smaller does it as well.** Haiku, now shadowed with the anonymiser ahead of it, passes the same eval gate, then canary and promote, and Opus is retired for classify and extract. At list prices the input tokens are 40 times cheaper ($0.10 against $4 per million). The refund-window part of the policy step turns out to be what `refund-rule` already knows, so a code step shadows that part of the model step, matches on every eval case and every shadowed ticket, and replaces it: the pricing tour's fold-in in a new form.

**Panel 8 · Fewer calls, the gates kept.** The steps carry contracts: extract ensures `order is identified`, draft requires `policy is retrieved`, every model step requires `ticket is anonymised`, and the outcome requires `decision is policy-checked`. The planner sees that one structured-output call ensures everything classify and extract did, and that policy lookup is now code. Four model calls per ticket become two. Nobody drew the plan, and the planner can't plan the gates away: no plan reaches a model step without the anonymiser, or the customer without the refund check. As in the pricing tour's story 2, the governor shadows the planned recipe beside the published one, with cost evidence (calls, tokens, time), publishes only if the evals and the judge hold, and holds if the new recipe costs more.

## Decided

9 December 2026, with the user:

1. **Its own demo.** Not an act of the pricing tour or the data pipeline demo. Own app, environment, `demo` script, storyboard and guide.
2. **Same repo, same framework.** It builds on `amorphic-systems/`; the pricing demo is not touched.
3. **The planner stays central,** with the governor and a human as before. The planner adds the gates in act 2 and finds the shorter path in act 3; act 1 uses contracts the planner reads.
4. **The framework knows nothing of the demo.** The dependency rule from `docs/walking-skeleton-plan.md` applies. A file under `amorphic-systems/` that mentions tickets, refunds, prompts of this story or the tour is in the wrong place. Framework tests use neutral examples (`greeter`, the kitchen); a judged comparison is tested on greetings ("hello" and "hi" are close; "goodbye" is not).

11 December 2026, with the user:

5. **Recorded responses only.** The demo never calls a model, so nobody spends tokens to run it. Every response is recorded, keyed by prompt version, model and ticket: the published steps, every candidate prompt, the smaller model, the judge's verdicts and the refiner's proposals. The recordings are committed, so the tour and the guide run offline and the same everywhere, and the tour says they are recorded. A version shown needs a recording for every ticket it meets, which keeps the ticket set to a few hundred. A live mode with credentials is out of scope (see "Out of scope"); recording new responses is a script the maintainer runs, not part of the demo.
6. **Permission, anonymising and blocking are shown, not mentioned.** In real use, shadowing to another model or prompt sends customer text somewhere new and needs signed permission. The demo shows three layers, each built from what the framework already has:
   - **Permission is a catalogue fact.** A model's entry carries a `permission` aspect: who signed it, when, and the uses it covers (`eval`, `shadow`, `serve`). The governor proposes no shadow, canary or publish to a model whose permission doesn't cover that use, and holds naming the missing permission. The tickets are invented, and the tour says that the permission would have to be signed in real use.
   - **Anonymising is a step with a contract.** Code, ensuring `ticket is anonymised`, which a model step requires once customer text is to reach a new model; what it removed travels with the ticket as quality facts (slice 5 of the data pipeline demo). The planner puts it in when a model needs it (panel 6), can't plan a path around it after that, and a plan that skips it is faulty.
   - **Blocking is a decision on record.** A rule refuses a call outright: a ticket still holding something that looks like a card number after anonymising, or a model without permission for that use. The ticket goes to a person, and the block is recorded with its evidence, like any other decision.

7. **The system proposes new gates.** The anonymiser and the refund check are not in the published pipeline at the start. Each arrives because the evidence or a requirement calls for it: the governor proposes a new requirement on the outcome (or the catalogue's permission rules put one on a model), a person approves it, and the planner meets it by adding a catalogued capability the recipe never used. The new recipe is proved and published like any other change. This is what the demo adds to the series: functionality added by the system, as well as existing steps rearranged.

Proposed here, to confirm (see "Decisions for you"):

8. **Layout.** `agent-demo-app/` (Gradle project `:agent-demo-app`) and `agent-demo-env/` (catalogue, workshop, instances, eval set, rules, recorded responses and `demo` script). Records go to `agent-demo-env/.run/`.
9. **Addresses.** A step's version is its prompt's behaviour; the model is an implementation qualifier, as `lang` is today: `pkg:agent/draft-reply@2.2?model=claude-haiku-5-5`. A code step is the same address with `lang=java`. Neutral names in the framework: the catalogue says nothing about prompts or models beyond what a qualifier and an aspect carry.

## What exists and what is missing

Read against the code on `main` at f2a7442, and again on 11 December 2026 after the data pipeline demo (slices 0 to 10), which built several of the pieces below in general form.

| Needed | What exists | What is missing |
|---|---|---|
| **Prompts as versions** | Addresses with qualifiers (`Address`, `Resolver`); catalogue entries made of aspects, with a new aspect needing only a model and schema (spec 05 pass 4); the data pipeline demo added `owner`, `cost` and `fusion` aspects that way. | A `prompt` aspect (text, model, settings) and a binding that answers an envelope from the recordings, keyed by prompt version, model and ticket. It lives in the demo app (decision 5: there is no live call to put anywhere else). |
| **Permission** | Visibility per caller and use (`Visibility`: serve, canary, shadow); approvals by owner, recorded with evidence (`Governance` in the data pipeline demo). | A `permission` aspect on a model's entry (who signed, when, uses), and a gate that holds a proposal whose model lacks it, naming what is missing. |
| **New requirements and gates** | The governor's proposals can carry a catalogue change (`CatalogueChange`, spec 05 pass 7), approved by a person; outcomes carry an `expectation` with quality conditions (`:expectation`); the planner plans from wants and returns `NoPlan` naming what would help. | A rule that proposes adding a want to an outcome from evidence (the failed cases it rests on); a published recipe found no longer to meet its outcome, and the planner's new recipe, with the added step, proposed in its place. |
| **Anonymising and blocking** | Quality facts travel with the data (`Quality`, the envelope's `quality` aspect) and each step measures what it ensures (data pipeline slice 5); contracts with `requires`, and `Plan.faults` for a plan that breaks one. | The anonymise step and its facts; a blocking rule that refuses a call and hands the ticket to a person, recorded as a decision. |
| **The eval set** | Golden vectors (`amorphic-demo-env/golden/vectors.json`) read by tests; contracts on versions. | Evals as data the system runs, not tests the build runs: a versioned eval set in the catalogue, sliced, and an eval run recorded as evidence for a version (story 7's conformance run). |
| **Comparators** | Outcome comparison is exact JSON equality in the pricing demo (`EvidenceRecorder.OutcomeCall.match`). The data pipeline demo compares by hash, then row by row, and `Differs` (in `:expectation`) sorts each differing row into expected, signed off, to sign off or unexplained against what a version declares. | A comparator for each schema, named in the catalogue: exact, within a tolerance, or judged. `Differs` is the nearest thing: a judged comparison is one more way to explain a difference. |
| **A judge** | Any catalogued capability can be invoked through `Invoker`. | The judge as a capability (`pkg:agent/judge-reply@1.0`), whose verdict is an aspect of the comparison, and whose own evidence is agreement with human-labelled cases. A judge change is gated like any other change. |
| **Statistical gates** | Governor rules gate on counts of matches and mismatches (`governor-rules.yaml`); the data pipeline demo's expectations gate on nights in a row met, with happy and unhappy paths (`Expectation`, `match: { runs }`). | Gates on pass rates by slice with a margin: "no slice worse than the published version by more than the noise at this many cases". Holds name the slice and the margin. |
| **A growing eval set** | The catalogue is an append-only log; a change is announced to readers. | Adding cases re-scores what is published and may raise a hold on something already serving. Old eval runs stay valid for the set they ran against. |
| **A refiner** | The planner writes to the workshop (`PlannedRecipes`, `FileCatalogue.writers`). | A second writer: an agent that reads failed eval cases and appends the next prompt version, private to itself, with a note naming the failures it addresses. |
| **Shadowing a sample** | Shadow and canary per call, the canary chosen once per plan (`PricingRoutes`, `ReloadableRouting`); a recipe held beside the serving one only on the occasions it is still needed (`FallbackGate`, data pipeline slice 8). | A shadow rate, so a costly shadow runs on a sample; proposals name the expected spend. |
| **Cost in tokens and money** | Story 2's cost: calls and ms per run (`Run.calls()`, `outcomes[].cost`, `recipe-costlier`). | Tokens and price per call recorded on the run; cost compared in money as well as calls. |
| **Contracts with judged conditions** | Clauses are `<schema> is <condition>`, only ever evaluated through `Clause.evaluate`, so a named condition can become something richer. | Conditions such as `reply is grounded` checked at run time by evals or the judge, so the planner's "facts held stay held" has evidence behind it. |
| **Decisions cite the evidence** | `DecisionLog` records who, rule, why, evidence and result; the data pipeline demo records each owner's approval with the evidence it saw, and regression cases from rows that differed. | The evidence names the eval run (set version, pass rates by slice) and the shadow sample it relied on. |

### The headline, worked through

Panel 2 is the demo in one move, so it should be cheap to build first. Given:

```yaml
eval-set@3:      312 cases, slices: refund-in-window, refund-outside-window, partial-refund, delivery, account
draft-reply@2.0: published.  outside-window 71%, partial-refund 93%, others ≥ 95%
draft-reply@2.1: workshop.   outside-window 96%, partial-refund 64%, others ≥ 95%
```

The rule is "a candidate may widen only if no slice is worse than the published version beyond the noise". Partial refunds fell 29 points on 28 cases, well outside the noise, so the governor holds and names it. Nothing judged is needed yet: decisions and policy clauses compare exactly. The judge arrives with panel 4, where the shadow compares whole replies.

Two things keep this honest:

- **The judge can be wrong.** It is a model too. Its verdicts are trusted only as far as its agreement with human labels goes, recorded as its own evidence, and a disagreement between judge and labels holds the judge, not the candidate.
- **Evals measure the set, shadows measure the traffic.** A prompt can pass every case and still meet tickets nobody wrote down. That is why act 1 shadows after the eval gate, as the pricing tour shadows after the golden vectors.

## Slices

Each slice ends with the pricing tour still passing unchanged and this demo's acceptance step passing. Framework work is general, tested with neutral examples, and lands in `amorphic-systems/`; the demo's part lands in `agent-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **Groundwork.** `agent-demo-app/` and `agent-demo-env/`, the four steps as prompts behind a recorded-response binding (no model is ever called), `refund-rule` and `anonymise` catalogued as code and unused, the invented tickets and the eval set, and the current pipeline as a recipe | `agent-demo-env/demo run` answers a ticket; `demo evals` prints pass rates by slice; the pricing tour is unchanged |
| 1 | **Eval runs as evidence, and the gate.** An eval run recorded against a version; a governor rule that holds a workshop version worse on any slice beyond the noise | Panel 2: `draft-reply@2.1` held, naming partial refunds and the margin |
| 2 | **Comparators and the judge.** A comparator for each schema in the catalogue; the judge as a capability with its own evidence; shadow comparisons by comparator | Panel 4: 2.2 shadowed, the judge's verdicts in `/evidence`, publish proposed and approved |
| 3 | **The refiner.** A workshop writer that proposes the next prompt from failed cases; failed cases joining the eval set | Panels 2 and 3 happen without a person writing a prompt |
| 4 | **A gate from failures.** A governor rule that proposes a new requirement on the outcome from the failed cases; the published recipe found short of it; the planner's recipe with `refund-rule` added, proved and published | Panel 5: `decision is policy-checked` approved, the refund check in the recipe, nobody having drawn it |
| 5 | **Permission, the anonymiser gate, cost and sampling.** A model's `permission` aspect and a gate that holds without it; a model's requirement of `ticket is anonymised`, met by the planner adding `anonymise`; a blocking rule that hands a ticket to a person; tokens and price recorded per call (from the recordings), a shadow rate, and proposals that name spend | Panel 6: Haiku held until its permission is recorded, then shadowed on a sample with the anonymiser ahead of it; the proposal names the saving and the shadow's cost; one ticket blocked and recorded |
| 6 | **Smaller, and code.** Haiku promoted on the same gate; a code step replacing part of a model step, shadowed and promoted | Panel 7 |
| 7 | **The planner's shorter path, the gates kept.** Contracts on every step; a structured-output step that ensures what classify and extract ensured; the planned recipe shadowed and published | Panel 8: two model calls instead of four, with matching evals, the anonymiser and the refund check still in |
| 8 | **Tour, storyboard and guide.** `demo tour` tells the eight panels in plain words from the reader's side; a guide captured from a fresh clone | A newcomer can follow the guide and the tour without reading the code |

Slice 1 alone is worth showing: it is the headline, and it needs no judge.

## Questions

1. **Where the model binding lives.** In the demo app (simplest, and the framework stays ignorant of models), or as a neutral binding in `:access` that sends an envelope's primary aspect to a model with a prompt from the catalogue. The second is what other demos would reuse.
2. **Live or recorded.** Decided: recorded only (decision 5).
3. **Who refines.** An agent proposing prompts is the stronger demo. With recorded responses (decision 5) the refiner's proposals are recorded too: the demo shows what it proposed and the failed cases it read, without calling a model.
4. **What counts as noise.** A fixed margin in points, or a proper interval on each slice's pass rate. The interval is right; a margin is easier to explain in the tour.
5. **Judge evidence.** How many human-labelled cases, where they live, and whether the judge's agreement gates every comparison or only publishing.
6. **Shadowing real customer text.** Decided: shown, as three layers (decision 6). Still open: whose permission it is (the shop's agreement with the model's provider, the customer's consent, or both), and whether a permission expires.
7. **Domain.** Support replies (the leaning: clear right decisions inside fuzzy prose), claims intake, or contract clause extraction.
8. **Language.** With no live calls, the steps are Java in the demo app answering from recordings. The script that records new responses is the maintainer's, outside the demo; it can be in any language.
9. **What anonymising removes, and how well.** A fixed list (names, emails, phone numbers, addresses, card numbers) with the shop's order references kept, measured on the invented tickets; and whether a missed item found later withdraws the anonymiser's version, as a wrong report withdraws a recipe.

## Decisions for you

The short list, with a recommendation each. The rest of "Questions" can wait until its slice.

1. **Confirm the story and layout:** support replies, four steps, `agent-demo-app/` and `agent-demo-env/`. *Recommended as written.*
2. **Addresses:** the version is the prompt's behaviour, the model a qualifier. *Recommended.*
3. **Refiner:** an agent, its proposals recorded. *Recommended.*
4. **Model binding:** the recorded-response binding in the demo app. *Recommended.*
5. **Noise:** a fixed margin for the first cut, intervals later. *Recommended, if the tour names the margin.*

Recorded responses and the permission layers are decided (decisions 5 and 6).

## Out of scope

- Training or fine-tuning models. Refinement here means prompt versions.
- Calling a model while the demo runs. Every response is recorded (decision 5); recording new ones is the maintainer's job, outside the demo.
- Real customer data, and real agreements with model providers. The tickets and the permissions are invented; the tour and the guide say what would be needed in real use.
- A general eval platform. The eval set is a few hundred invented tickets; what matters is that evals are evidence the governor reads.
- Agents that choose their own tools. Each step is one call with a fixed prompt; the pipeline's shape is the recipe's or the planner's.
- Authenticated identity for approvers (future story 6 in `docs/walking-skeleton-plan.md`).

## Progress

| Slice | State |
|---|---|
| 0 to 8 | Not started. Waiting on "Decisions for you" |

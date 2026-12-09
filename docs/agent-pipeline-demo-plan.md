# Agent Pipeline Demo — Plan

**Status: draft for discussion.** Nothing is built. The decisions so far are under "Decided"; the rest waits on "Questions". 9 December 2026.

A third demo in this repo, apart from the pricing tour and the data pipeline demo (`docs/data-pipeline-demo-plan.md`, on its own branch for now). It builds on the same framework (`amorphic-systems/`) and has its own app, its own environment and its own storyboard. Read with `docs/planner-plan.md` and future story 7 in `docs/walking-skeleton-plan.md` (a build earns the specification versions it realises).

## Intention

The pricing tour proves every change by an exact comparison: the shadow's price is the served price, to the penny, or it isn't. That is the easy case. This demo takes the same moves to a pipeline whose steps are prompts on language models, where the output is prose and two good answers are rarely the same text.

The reader has just taken charge of a support-reply pipeline. A customer writes in; four steps run, each a prompt on a large model: classify the ticket, pull out the facts (order, dates, amounts), look up the policy that applies, draft the reply. It mostly works. Last month it told some customers they could have refunds they weren't entitled to, and nobody can say whether that is fixed, or what last week's prompt edit broke.

They want three things, the pricing tour's three goals in a new setting:

1. **No customer gets a wrong answer, shown by evidence.** A prompt change goes live only once it has earned it, never as a big-bang edit. When the evals fail, the prompt is refined, and the refinement earns its way in like any other new version.
2. **Pay less per ticket,** once the evidence shows a smaller model, or plain code, does a step as well.
3. **A shorter path, devised rather than designed.** The planner finds that fewer calls reach the same outcome.

The point of the demo is that "the same answer" stops meaning equal text, and the framework still holds: the comparison becomes a judgement, the judge is itself a versioned capability with evidence of its own, and the gates read pass rates by slice instead of a count of mismatches.

## What this demo shows that the pricing tour doesn't

| | Pricing tour | This demo |
|---|---|---|
| What a version names | A behaviour (round HALF_EVEN) | A prompt's behaviour; the model is the implementation |
| What proves a version | Golden vectors, then shadow comparisons | An eval run, then shadow comparisons |
| How two answers compare | Exactly | Exactly for fields; judged for prose |
| What the evidence looks like | Mismatches: zero or not | Pass rates by slice, with a margin for noise |
| Where a new version comes from | A person writes Java 1.1 | A refiner reads the failed evals and proposes the next prompt |
| What the shadow costs | Nothing much | Real money per call, so the governor shadows a sample |

## The story, step by step

The pipeline answers support tickets for a small shop. Each ticket goes through four steps, all published at version 1.x on Claude Opus 5.5:

- **classify:** what kind of ticket this is (refund, delivery, account, other);
- **extract:** the order, its date, the amount, what the customer asks for;
- **policy:** the policy text that applies (today a model call that reads the whole policy document);
- **draft:** the reply, which must give the right decision, cite the policy and keep the shop's tone.

The eval set is a few hundred tickets with known right answers: the category, the extracted fields, the correct decision (refund, partial refund, refuse, hand to a person) and the policy clause it rests on. It is sliced by kind, so a regression in one kind can't hide behind a good average.

## Storyboard sketch

Plain words, one paragraph per panel, as in `docs/articles/what-this-demo-shows.md`. Pictures come later.

### Act 1 · Evals refine the prompt

**Panel 1 · The pipeline as it is.** Four steps, one stream of live tickets answered throughout. The eval set runs against the published pipeline: 94% overall, but 71% on "refund outside the window". The failures are listed, each with the ticket, the reply and what was wrong.

**Panel 2 · A refinement, caught.** The refiner reads the failures and proposes `draft-reply@2.1` into the workshop, private to it. The evals pass the refund slice and fail "partial refund": the new prompt now refuses those too. The governor holds, naming the slice and the margin. This is Java 1.0's rounding bug again, caught the same way, before any customer saw it.

**Panel 3 · The regression becomes a case.** The partial-refund tickets that 2.1 got wrong join the eval set, as the rounding mismatch became `RoundingRegressionTest`. The refiner proposes 2.2. Every slice holds or improves.

**Panel 4 · Proved in shadow, then published.** The governor proposes widening 2.2 to shadow. Live tickets get both replies (the customer sees only the published one), and the judge compares them: same decision, same policy clause, tone within bounds. After enough agreement, the governor proposes publishing, and you press Enter. The decision is recorded with the eval run and the shadow evidence it relied on.

### Act 2 · Something smaller does it as well

**Panel 5 · A smaller model.** The governor proposes shadowing classify and extract on Claude Haiku 5.5, with prompts that keep the same contract. Same eval gate, then canary, promote, and Opus retired for those steps. At list prices the input tokens are 40 times cheaper ($0.10 against $4 per million).

**Panel 6 · Code.** The refund-window check inside the policy step turns out to be a date rule. A code step shadows the model step, matches on every eval case and every shadowed ticket, and replaces it. This is the pricing tour's fold-in in a new form: the step comes inside as code.

### Act 3 · The planner devises a shorter path

**Panel 7 · Fewer calls.** The steps carry contracts: extract ensures `order is identified`, draft requires `policy is retrieved`. The planner sees that one structured-output call ensures everything classify and extract did, and that policy lookup is now code. Four model calls per ticket become two. No one drew the plan.

**Panel 8 · Proved, then published.** As in the pricing tour's story 2, the governor shadows the planned recipe beside the published one, with cost evidence (calls, tokens, time). It publishes only if the evals and the judge hold, and holds if the new recipe costs more.

## Decided

9 December 2026, with the user:

1. **Its own demo.** Not an act of the pricing tour or the data pipeline demo. Own app, environment, `demo` script, storyboard and guide.
2. **Same repo, same framework.** It builds on `amorphic-systems/`; the pricing demo is not touched.
3. **The planner stays central,** with the governor and a human as before. Act 3 is the planner's; acts 1 and 2 use contracts the planner reads.
4. **The framework knows nothing of the demo.** The dependency rule from `docs/walking-skeleton-plan.md` applies. A file under `amorphic-systems/` that mentions tickets, refunds, prompts of this story or the tour is in the wrong place. Framework tests use neutral examples (`greeter`, the kitchen); a judged comparison is tested on greetings ("hello" and "hi" are close; "goodbye" is not).

Proposed here, to confirm (see "Decisions for you"):

5. **Layout.** `agent-demo-app/` (Gradle project `:agent-demo-app`) and `agent-demo-env/` (catalogue, workshop, instances, eval set, rules, recorded responses and `demo` script). Records go to `agent-demo-env/.run/`.
6. **Addresses.** A step's version is its prompt's behaviour; the model is an implementation qualifier, as `lang` is today: `pkg:agent/draft-reply@2.2?model=claude-haiku-5-5`. A code step is the same address with `lang=java`. Neutral names in the framework: the catalogue says nothing about prompts or models beyond what a qualifier and an aspect carry.

## What exists and what is missing

Read against the code on `main` at f2a7442.

| Needed | What exists | What is missing |
|---|---|---|
| **Prompts as versions** | Addresses with qualifiers (`Address`, `Resolver`); catalogue entries made of aspects, with a new aspect needing only a model and schema (spec 05 pass 4). | A `prompt` aspect (text, model, settings) and a binding that sends an envelope to a model with that prompt. The binding belongs in the demo app or a neutral `model` binding in `:access`; see question 1. |
| **The eval set** | Golden vectors (`amorphic-demo-env/golden/vectors.json`) read by tests; contracts on versions. | Evals as data the system runs, not tests the build runs: a versioned eval set in the catalogue, sliced, and an eval run recorded as evidence for a version (story 7's conformance run). |
| **Comparators** | Outcome comparison is exact JSON equality, in the demo app (`EvidenceRecorder.OutcomeCall.match`); step comparisons the same. | A comparator for each schema, named in the catalogue: exact, within a tolerance, or judged. The comparison moves out of the app into something the catalogue configures. |
| **A judge** | Any catalogued capability can be invoked through `Invoker`. | The judge as a capability (`pkg:agent/judge-reply@1.0`), whose verdict is an aspect of the comparison, and whose own evidence is agreement with human-labelled cases. A judge change is gated like any other change. |
| **Statistical gates** | Governor rules gate on counts of matches and mismatches (`governor-rules.yaml`). | Gates on pass rates by slice with a margin: "no slice worse than the published version by more than the noise at this many cases". Holds name the slice and the margin. |
| **A growing eval set** | The catalogue is an append-only log; a change is announced to readers. | Adding cases re-scores what is published and may raise a hold on something already serving. Old eval runs stay valid for the set they ran against. |
| **A refiner** | The planner writes to the workshop (`PlannedRecipes`, `FileCatalogue.writers`). | A second writer: an agent that reads failed eval cases and appends the next prompt version, private to itself, with a note naming the failures it addresses. |
| **Shadowing a sample** | Shadow and canary per call, the canary chosen once per plan (`PricingRoutes`, `ReloadableRouting`). | A shadow rate, so a costly shadow runs on a sample; proposals name the expected spend. |
| **Cost in tokens and money** | Story 2's cost: calls and ms per run (`Run.calls()`, `outcomes[].cost`, `recipe-costlier`). | Tokens and price per call recorded on the run; cost compared in money as well as calls. |
| **Contracts with judged conditions** | Clauses are `<schema> is <condition>`, only ever evaluated through `Clause.evaluate`, so a named condition can become something richer. | Conditions such as `reply is grounded` checked at run time by evals or the judge, so the planner's "facts held stay held" has evidence behind it. |
| **Decisions cite the evidence** | `DecisionLog` records who, rule, why, evidence and result. | The evidence names the eval run (set version, pass rates by slice) and the shadow sample it relied on. |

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
| 0 | **Groundwork.** `agent-demo-app/` and `agent-demo-env/`, the four steps as prompts behind a model binding, recorded responses so a run needs no network, the eval set, and the current pipeline as a recipe | `agent-demo-env/demo run` answers a ticket; `demo evals` prints pass rates by slice; the pricing tour is unchanged |
| 1 | **Eval runs as evidence, and the gate.** An eval run recorded against a version; a governor rule that holds a workshop version worse on any slice beyond the noise | Panel 2: `draft-reply@2.1` held, naming partial refunds and the margin |
| 2 | **Comparators and the judge.** A comparator for each schema in the catalogue; the judge as a capability with its own evidence; shadow comparisons by comparator | Panel 4: 2.2 shadowed, the judge's verdicts in `/evidence`, publish proposed and approved |
| 3 | **The refiner.** A workshop writer that proposes the next prompt from failed cases; failed cases joining the eval set | Panels 2 and 3 happen without a person writing a prompt |
| 4 | **Cost in tokens and money, and sampling.** Tokens and price recorded per call; a shadow rate; proposals name spend | Panel 5: Haiku shadowed on a sample, the proposal names the saving and the shadow's cost |
| 5 | **Code replaces a model step.** A code step in the same capability, shadowed and promoted on the same gate | Panel 6 |
| 6 | **The planner's shorter path.** Contracts on every step; a structured-output step that ensures what classify and extract ensured; the planned recipe shadowed and published | Panels 7 and 8: two model calls instead of four, with matching evals |
| 7 | **Tour, storyboard and guide.** `demo tour` tells the eight panels in plain words from the reader's side; a guide captured from a fresh clone | A newcomer can follow the guide and the tour without reading the code |

Slice 1 alone is worth showing: it is the headline, and it needs no judge.

## Questions

1. **Where the model binding lives.** In the demo app (simplest, and the framework stays ignorant of models), or as a neutral binding in `:access` that sends an envelope's primary aspect to a model with a prompt from the catalogue. The second is what other demos would reuse.
2. **Live or recorded.** Real calls are slow, cost money and vary run to run. Recorded responses (keyed by prompt version, model and ticket) make the tour repeatable offline; a live mode, needing credentials, shows it for real. Recorded must be honest: the tour says so.
3. **Who refines.** An agent proposing prompts is the stronger demo. A person writing 2.2, with the governor only gating, is less to build and still makes the point. A middle way: recorded refinements for the tour, a live refiner as an option.
4. **What counts as noise.** A fixed margin in points, or a proper interval on each slice's pass rate. The interval is right; a margin is easier to explain in the tour.
5. **Judge evidence.** How many human-labelled cases, where they live, and whether the judge's agreement gates every comparison or only publishing.
6. **Shadowing real customer text.** Fine in a demo with invented tickets; in real use, shadow traffic goes to another model or prompt and may need the customer's consent. Note it in the article, or show a rule for it?
7. **Domain.** Support replies (the leaning: clear right decisions inside fuzzy prose), claims intake, or contract clause extraction.
8. **Language.** The framework is Java, and the Anthropic Java SDK covers the calls; or the agent steps as a small Python service behind the adapter, as `pricing-calc-py` is today.

## Decisions for you

The short list, with a recommendation each. The rest of "Questions" can wait until its slice.

1. **Confirm the story and layout:** support replies, four steps, `agent-demo-app/` and `agent-demo-env/`. *Recommended as written.*
2. **Addresses:** the version is the prompt's behaviour, the model a qualifier. *Recommended.*
3. **Recorded responses for the tour,** live mode as an option. *Recommended.*
4. **Refiner:** recorded refinements first, a live refiner later. *Recommended.*
5. **Model binding:** in the demo app first, moved to `:access` once a second demo wants it. *Recommended.*
6. **Noise:** a fixed margin for the first cut, intervals later. *Recommended, if the tour names the margin.*

## Out of scope

- Training or fine-tuning models. Refinement here means prompt versions.
- A general eval platform. The eval set is a few hundred invented tickets; what matters is that evals are evidence the governor reads.
- Agents that choose their own tools. Each step is one call with a fixed prompt; the pipeline's shape is the recipe's or the planner's.
- Authenticated identity for approvers (future story 6 in `docs/walking-skeleton-plan.md`).

## Progress

| Slice | State |
|---|---|
| 0 to 7 | Not started. Waiting on "Decisions for you" |

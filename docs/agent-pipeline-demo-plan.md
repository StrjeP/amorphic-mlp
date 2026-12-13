# Agent Pipeline Demo — Plan

**Status: slice 0 under way.** 9 December 2026; recorded responses, and permission, anonymising and blocking, decided 11 December 2026, and "What exists" read again after the data pipeline demo; the same day, the story refined so the system proposes new safeguards, and every decision for the user taken (decisions 8 to 15), including a gate built to order. Terminology settled the same day (`docs/terminology.md`). On 12 December 2026 the first recordings were made, and the story changed to fit what they showed (decisions 20 to 22).

A third demo in this repo, apart from the pricing tour and the data pipeline demo (`docs/data-pipeline-demo-plan.md`, built). Its name is **Judging the answer**, the third of the series in the root README: *Moving the work* shows shapes changing safely, *Reshaping the pipeline* shows the system proposing the shape, and this one shows the system adding what the shape lacks, and asking for what does not exist yet. It builds on the same framework (`amorphic-systems/`) and has its own app, its own environment and its own storyboard. Read with `docs/planner-plan.md` and future story 7 in `docs/walking-skeleton-plan.md` (a build earns the specification versions it realises).

## Intention

The pricing tour proves every change by an exact comparison: the shadow's price is the served price, to the penny, or it isn't. That is the easy case. This demo takes the same moves to a pipeline whose steps are prompts on language models, where the output is prose and two good answers are rarely the same text.

The reader has just taken charge of the support-reply pipeline at Hearth & Hollow, an online homeware shop (invented). A customer writes in; four steps run, each a prompt on a large model: classify the ticket, pull out the facts (order, dates, amounts), look up the policy that applies, draft the reply. It mostly works. Last month it told some customers they could have refunds they weren't entitled to, and nobody can say whether that is fixed, or what last week's prompt edit broke.

They want three things, the pricing tour's three goals in a new setting:

1. **No customer gets a wrong answer, shown by evidence.** A prompt change goes live only once it has earned it, never as a big-bang edit. When the evals fail, the prompt is refined, and the refinement earns its way in like any other new version.
2. **Pay less per ticket,** once the evidence shows a smaller model, or plain code, does a step as well.
3. **A shorter path, devised rather than designed.** The planner finds that fewer calls reach the same outcome.

The point of the demo is that "the same answer" stops meaning equal text, and the framework still holds: the comparison becomes a judgement, the judge is itself a versioned capability with evidence of its own, and the gates count, slice by slice, the customers a change would leave worse off and better off.

**The system adds functionality as well as rearranging it.** In the other demos the planner works with the steps that exist. Here, when the evidence shows the pipeline is unsafe, the governor proposes a new want on the outcome, a person approves it, and the planner meets it by putting a step into the pipeline that was never there. One such safeguard is found in the catalogue, written by another team for another purpose. The other does not exist anywhere: the system raises a demand for it, a person approves the demand, and a coding agent builds it to order. Both are proved and published like any other change. This is the capability the demo adds to the series.

There is a further point, which the other demos never had to face: shadowing sends a customer's words somewhere new. Comparing a candidate prompt, or a cheaper model, against the one serving means the ticket goes to that model too. In real use that needs permission on record, signed with whoever runs the model, and the calls go through layers that anonymise the ticket and block what must not leave. The demo shows those layers as the framework's own moves: permission as a catalogue fact the governor checks, anonymising as a safeguard the planner adds and can't then plan around, and blocking as a decision on record.

**Nobody burns tokens.** The demo never calls a model. Every model response it shows is recorded, kept in the repository and the same on every machine, so the tour and the guide run offline and give the same result every time. The tour says so, as the data pipeline demo says its nights are simulated.

## What this demo shows that the pricing tour doesn't

| | Pricing tour | This demo |
|---|---|---|
| What a version names | A behaviour (round HALF_EVEN) | A specification: a contract and its evals. The instance is a prompt on a model, or code |
| What proves a version | Golden vectors, then shadow comparisons | An eval run, then shadow comparisons |
| How two answers compare | Exactly | Exactly for decisions and clauses; judged for prose |
| What the evidence looks like | Mismatches: zero or not | Customers lost and gained, slice by slice, against what chance would do |
| Where a new version comes from | A person writes Java 1.1 | A refiner reads the failed evals and proposes the next prompt |
| Where a missing step comes from | Nowhere: the steps are given | A demand the system raises, built to order by a coding agent |
| What the shadow costs | Nothing much | Real money per call, so the governor shadows a sample |
| Who may see the data | Anyone the table routes to | Only a model with permission on record for that use, and only once the ticket is anonymised |

## The story, step by step

Hearth & Hollow sells homeware online, in pounds. Its refund policy fits on a page (`policy.md`), in numbered clauses the replies cite: a full refund within 30 days of delivery; a partial refund for an opened item (80%) or for one item of a larger order; no refund on personalised items, or on sale items after 14 days; the delivery fee refunded when delivery is late; a damaged item replaced or refunded, as the customer chooses; and a person decides when the amount is over £250, when the customer mentions a solicitor or a chargeback, or when the facts disagree (the customer's date against the order's).

Each ticket goes through four steps, all published at 1.0 on `gpt-oss-120b`, an open model (decision 20):

| Step | Sent | Gives back |
|---|---|---|
| **classify** | the ticket | its category: refund, delivery, account or other |
| **extract** | the ticket and its category | the order reference, the items, what the customer asks for, and what they say about it: opened, damaged, when it came, a solicitor or a chargeback |
| **policy** | the category and the facts | the clause that applies (a model call that reads the whole policy, wasteful on purpose) |
| **draft** | the ticket, the facts and the clause | `{decision, clause, reply}`: refund, partial refund, replace, refuse, answer or hand to a person; the clause it rests on (none for `answer`); the reply |

Decisions and clauses compare exactly; only the reply needs the judge.

Two more capabilities are in the catalogue at the start, written as code by the data team, so they could share tickets for analysis, and used by no recipe:

- **anonymise:** replaces names, emails, phone numbers, addresses and card numbers with placeholders, keeps the order reference, and reports what it removed as quality facts that travel with the ticket, ensuring `ticket is anonymised`;
- **restore:** puts the customer's details back into the reply, in-process, after the last model step; it requires `ticket is anonymised` and ensures `reply is addressed`, so where the customer's name comes back is a step on record.

A third safeguard, the check **refund-rule**, is nowhere at the start. It is built to order in act 2.

The tickets are invented, every one; no real customer's words are in the repository, and card numbers are published test numbers. There are two sets, kept apart:

- **The eval set:** 275 tickets with known right answers (category, fields, decision and clause), sliced so a regression in one kind can't hide behind a good average. The right answers come from the policy applied to each ticket's facts by a hand-written table.

  | Slice | Cases | Why |
  |---|---|---|
  | refund in window | 60 | the common case |
  | refund outside window | 45 | the harm the reader inherited; no customer worse off |
  | partial refund | 30 | the headline |
  | delivery | 60 | common, and low harm |
  | account | 40 | wrong answers are cheap |
  | hand to a person | 40 | never answered by a model alone; no customer worse off |

  About ten knife-edge tickets, spread across the slices, have three recordings each instead of one, because a model can answer the same ticket differently on different runs. They are **unsteady**.

- **The live stream:** about 200 other tickets, with no answers attached, which arrive throughout the tour and are what the shadows compare. A live ticket a version gets wrong is labelled and joins the eval set.

## Storyboard sketch

Plain words, one paragraph per panel, as in `docs/articles/what-this-demo-shows.md`. Pictures come later.

### Act 1 · Evals refine the prompt

**Panel 1 · The pipeline as it is.** Four steps, one stream of live tickets answered throughout. The eval set runs against the published pipeline. On refunds outside the window, 11 of 45 customers are given something they aren't owed (10 refunds and a replacement), and 5 more are passed to a person for no reason. The failures are listed, each with the ticket, the reply and what was wrong, and the trace shows where they start: every one of the 27 mistakes followed the policy step answering that no clause applies, when the clause that refuses the refund does. Partial refunds do much better, with 27 of 30 right. (Recorded on 12 and 13 December 2026. The other four slices are still to be recorded, so how well they do isn't known yet.)

**Panel 2 · A refinement, caught.** The refiner reads the failures and proposes `policy@1.1` into the workshop, private to it: a prompt that says what to do when a return comes too late. As sketched, it fixes the refunds outside the window but has learnt the lesson too well, and customers owed a partial refund would now be refused; the governor holds it, naming them. This is Java 1.0's rounding bug again, caught the same way, before any customer saw it. Whether the first fix really goes too far is found out by recording it, not decided here (decision 22).

**Panel 3 · The regression becomes a case.** The tickets the fix lost join the eval set, as the rounding mismatch became `RoundingRegressionTest`. The refiner proposes 1.2. No customer is worse off on any slice.

**Panel 4 · Proved in shadow, then published.** The governor proposes widening 1.2 to shadow. Live tickets get both replies (the customer sees only the published one), and the judge compares them: same decision, same clause, tone within bounds. After enough agreement, the governor proposes publishing, and you press Enter. The decision is recorded with the eval run and the shadow evidence it relied on.

### Act 2 · The system adds what is missing

**Panel 5 · A new want, and nothing to meet it.** A better prompt fixed the refunds outside the window, but the evidence still shows the risk: every wrong refund in panel 1 was a decision the shop's own rules could have caught. The governor proposes a new want on the outcome: a reply that grants a refund must carry `decision is policy-checked`. A person approves it, recorded with the failures it rests on. The published recipe no longer meets the outcome, and when the planner plans again it finds nothing in the catalogue that ensures `decision is policy-checked`. So the system raises a demand: a specification in the workshop with no instance yet, its contract worked out from where the step must sit (it is sent the decision, the facts and the clause), its evals, and the failed cases it rests on. Finance, who own the refund rules, approve the demand.

**Panel 6 · Built to order.** A coding agent reads the demand and delivers `refund-rule` as code. Its first version doesn't know that sale items have a shorter window, and the evals catch it: customers on the refund-outside-window slice would be worse off, and that slice allows none. The agent's second version closes the gap. Code gives the same answer every time, so it has no unsteady cases, which is part of why a check written as code is trusted more than a prompt. The planner now finds a recipe that meets the outcome, with the refund check between draft and send; nobody drew it in. The recipe is proved like any other: the evals (every refund case checked, and the ones the check stops handed to a person), then shadow, then publish.

**Panel 7 · A safeguard from permission.** If the evals say `gpt-oss-20b`, a smaller model, does classify and extract as well, on prompts that keep the same contract, it is the one to try, and the governor would shadow it on a sample of live tickets. The catalogue says customer text may go to that model only once anonymised, and only under a permission on record for that use. So the governor holds, naming the missing permission; once the agreement is recorded (who signed, when, for what uses), the planner meets what the model requires with the data team's `anonymise` ahead of it and `restore` after the last model step, once the data team approve their code's first use in support's recipe. The safeguard arrives with the change that needed it, and every call to the model carries the anonymiser's facts: what was removed, from which ticket.

On the way, one ticket arrives with a card number the anonymiser can't place (written with spaces, inside a sentence). The blocking rule catches what is left that looks like a card number, the ticket goes to no model, and it is handed to a person, recorded like any decision with its evidence. The anonymiser's next version handles it, and earns its way in like any other.

### Act 3 · Smaller, and shorter

**Panel 8 · Something smaller does it as well.** `gpt-oss-20b`, now shadowed with the anonymiser ahead of it, passes the same eval gate, then canary and promote, and `gpt-oss-120b` is retired for classify and extract. The saving is worked out from the recorded tokens and the list prices of the day. The refund-window part of the policy step turns out to be what `refund-rule` already knows, so a code step shadows that part of the model step, matches on every eval case and every shadowed ticket, and replaces it: the pricing tour's fold-in in a new form.

**Panel 9 · Fewer calls, the safeguards kept.** The steps carry contracts: extract ensures `order is identified`, draft requires `policy is retrieved`, every model step requires `ticket is anonymised`, and the outcome requires `decision is policy-checked`. The planner sees that one structured-output call ensures everything classify and extract did, and that policy lookup is now code. Four model calls per ticket become two. Nobody drew the plan, and the planner can't plan the safeguards away: no plan reaches a model step without the anonymiser, or the customer without the refund check. As in the pricing tour's story 2, the governor shadows the planned recipe beside the published one, with cost evidence (calls, tokens, time), publishes only if the evals and the judge hold, and holds if the new recipe costs more.

## Decided

9 December 2026, with the user:

1. **Its own demo.** Not an act of the pricing tour or the data pipeline demo. Own app, environment, `demo` script, storyboard and guide.
2. **Same repo, same framework.** It builds on `amorphic-systems/`; the pricing demo is not touched.
3. **The planner stays central,** with the governor and a human as before. The planner adds the safeguards in act 2 and finds the shorter path in act 3; act 1 uses contracts the planner reads.
4. **The framework knows nothing of the demo.** The dependency rule from `docs/walking-skeleton-plan.md` applies. A file under `amorphic-systems/` that mentions tickets, refunds, prompts of this story or the tour is in the wrong place. Framework tests use neutral examples (`greeter`, the kitchen); a judged comparison is tested on greetings ("hello" and "hi" are close; "goodbye" is not).

11 December 2026, with the user:

5. **Recorded responses only.** The demo never calls a model, so nobody spends tokens to run it. Every response is recorded, keyed by instance (a prompt version on a model, decision 8) and ticket: the published steps, every candidate prompt, the smaller model, the judge's verdicts, the refiner's proposals and the coding agent's deliveries. The recordings are committed, so the tour and the guide run offline and the same everywhere, and the tour says they are recorded. A version shown needs a recording for every ticket it meets, which keeps the ticket set to a few hundred. A live mode with credentials is out of scope (see "Out of scope"); recording new responses is a script the maintainer runs, not part of the demo.
6. **Permission, anonymising and blocking are shown, not mentioned.** In real use, shadowing to another model or prompt sends customer text somewhere new and needs signed permission. The demo shows three layers, each built from what the framework already has:
   - **Permission is a catalogue fact.** A model's entry carries a `permission` aspect: who signed it, when, and the uses it covers (`eval`, `shadow`, `serve`). The governor proposes no shadow, canary or publish to a model whose permission doesn't cover that use, and holds naming the missing permission. The tickets are invented, and the tour says that the permission would have to be signed in real use.
   - **Anonymising is a step with a contract.** Code, ensuring `ticket is anonymised`, which a model step requires once customer text is to reach a new model; what it removed travels with the ticket as quality facts (slice 5 of the data pipeline demo). The planner puts it in when a model needs it (panel 7), can't plan a path around it after that, and a plan that skips it is faulty.
   - **Blocking is a decision on record.** A rule refuses a call outright: a ticket still holding something that looks like a card number after anonymising, or a model without permission for that use. The ticket goes to a person, and the block is recorded with its evidence, like any other decision.
7. **The system proposes new safeguards.** (Words, from `docs/terminology.md` §4: a **gate** is only the governor's threshold for evidence; a step that passes data through or stops the run is a **check**, the planner's `kind: check`, as `refund-rule` and the blocking rule are; `anonymise` changes the data, an `update`; all three are **safeguards**.) The anonymiser and the refund check are not in the published pipeline at the start. Each arrives because the evidence or a contract calls for it: the governor proposes a new want on the outcome (or a model's contract requires `ticket is anonymised`), a person approves it, and the planner meets it by adding a capability the recipe never used, found in the catalogue or built to order (decision 12). The new recipe is proved and published like any other change. This is what the demo adds to the series: functionality added by the system, as well as existing steps rearranged.

11 December 2026, later, with the user (walking through the decisions waiting on them):

8. **Specification, implementation and instance, as spec 01 has them.** The version (`draft@1.2`) is the specification: its contract and its evals. The implementation names what it is made with, as `lang=java` does: `draft@1.2?model=claude-haiku-5-5`, in the catalogue, and permission sits there, since it is about the model; code realising the same version is `draft@1.2?lang=java` (panel 8). The instance is the prompt itself, known by its hash as a built jar is, in the inventory, realising that implementation. A new model is a new implementation and a new instance; a new prompt text for the same version and model is a new instance only. Eval runs and shadow evidence belong to the instance. The topology of every call names the instance that answered, so the trace leads to the exact prompt, model, tools and evals. (First decided with the model kept out of the catalogue; changed the same day to follow spec 01, `docs/specs/01-consistent-addressing.md`, after the terminology draft, `docs/terminology.md` §5.)
9. **The refiner is an agent,** and its proposals are recorded like every other response.
10. **The shop is Hearth & Hollow,** an invented online homeware shop selling in pounds, with the one-page policy described under "The story". No shop of that name turned up in a search; the tour says it is invented.
11. **Four model steps start at 1.0** (classify, extract, policy, draft); the refiner proposes 1.1 and 1.2, as the pricing story does. Draft returns `{decision, clause, reply}`, so decisions and clauses compare exactly and only the reply is judged. A fixed order lookup in extract is held back as a possible later gate.
12. **Safeguards found and built to order.** `anonymise` is found: the data team's code, written to share tickets for analysis, catalogued from the start and used by no recipe; its first use in support's recipe waits for the data team's approval. `restore` (code, in-process, requires `ticket is anonymised`, ensures `reply is addressed`) is catalogued with it, so where customer details come back is a step on record. `refund-rule` is built to order: when the planner finds nothing ensures `decision is policy-checked`, the system raises a **demand** (a specification in the workshop with no instance: the contract from where the step must sit, the evals, the failed cases it rests on), finance approve it as the owners of the rules, and a coding agent (a second workshop writer, recorded) delivers the instance. Its first version doesn't know sale items have a shorter window; the evals catch it and its second version closes it. The right answers come from the policy applied to each ticket's facts by a hand-written table, not from `refund-rule`. Act 2 has three panels.
13. **Tickets.** 275 eval tickets with known answers, in six slices (the table under "The story"), and about 200 live tickets without answers, kept apart; live tickets a version gets wrong are labelled and join the eval set (panel 3). A maintainer's script writes each ticket's facts, has a model write the customer's words in varied styles, and records every response; card numbers are published test numbers.
14. **Layout.** `agent-demo-app/` (`:agent-demo-app`, package `dev.amorphic.agent`), one app with no Docker on port 8300, and `agent-demo-env/` (`catalogue.yaml`, `schemas/`, `instances.yaml`, `policy.md`, `tickets/`, `recordings/`, `governor-rules.yaml`, `demo`, `scripts/`). Records go to `.run/` under it (`RUN_DIR` moves it); `./agent-demo` runs it. Recordings are JSON lines keyed by instance and ticket, each with tokens and price. The recording script is Python with uv, outside the Gradle build. In the framework, tested on greetings: eval runs as evidence, the gate below, comparators named in the catalogue (the judge among them), the permission gate, and demands.
15. **The gate counts customers.** A candidate and the published version run on the same tickets, so the gate counts, per slice, the tickets **lost** (right before, wrong now) and **gained** (wrong before, right now); tickets both get right or both get wrong can't move it, which cancels most of the noise from which tickets are in the set. It holds when chance would give that many lost against that few gained less than 1 time in 20 (each changed ticket a coin toss: with none gained, 5 lost is enough), which is McNemar's test in its exact form. Some slices allow **no customer worse off**: any lost ticket holds (refund outside window, and hand to a person). Lost tickets that don't hold are noted and join the eval set. **Unsteady** tickets (about ten, three recordings each, which disagree with themselves) count on neither side, and the hold says how many were set aside; this keeps the second kind of noise, a model answering differently on different runs, in view. The 1-in-20 line and the slices that allow no customer worse off are part of the outcome's expectation in the catalogue, so changing them is a recorded change. The tour says lost, gained, unsteady, "chance would do this about 1 time in 256" and "no customer worse off"; it never says p-value, significant or McNemar, and the guide explains the chance test once, with the coin.

Terminology: settled on 11 December 2026 in `docs/terminology.md`, before slice 0's code. This plan follows it: specification, implementation and instance as spec 01 has them (decision 8), a language model as a catalogue entry of its own, gate for the governor's threshold and check or safeguard for a step that stops harm, want for what an outcome asks for.

12 December 2026, with the user, on reading the first tickets:

16. **Six decisions, not four.** `answer` (a question answered, nothing paid and no clause) and `replace` (a damaged item the customer wants again) join refund, partial refund, refuse and hand to a person. Account and most delivery tickets had no decision that fitted.
17. **A ticket carries the shop's order record,** attached by the contact form: what was bought, at what price, in a sale or personalised, when it was promised and delivered. Without it nothing could tell that a customer's facts disagree with the order. Extract still reads what the customer says; checking it against the record in a step of its own stays question 5.
18. **Personalised items sit in the refund-outside-window slice,** since the harm is the same: money offered that isn't owed.
19. **The eval set is 275 tickets,** the sum of the six slices. They are in `agent-demo-env/tickets/eval.yaml`, each message, decision and clause written by hand from `policy.md` (by Claude, in place of decision 13's script and model call); order numbers, dates and amounts are filled in by a script, and `scripts/check-tickets.py` works every answer out again to catch slips.

12 December 2026, later, with the user, after the first recordings (the 45 tickets of the refund-outside-window slice, on two models):

20. **The shop starts on `gpt-oss-120b`, and `gpt-oss-20b` is the smaller model,** in place of Claude Opus 5.5 and Haiku 5.5. Both are open models, recorded on Groq's free plan, so making the recordings costs nothing; the plan's daily limit spreads them over several days. Nothing else in the design depends on which models they are. (The model named in decision 8 is an example of the form.)
21. **Panel 1 tells what was recorded.** Of 45 customers, 17 were answered right, 27 wrong, and 1 differently on different runs. 10 were offered money they aren't owed, 10 were passed to a person for no reason, 6 were refused without naming the clause, and 1 was answered as if it were only a question.
22. **The policy step is the one to fix.** On this slice, whenever it named the right clause, the decision was right; every mistake followed it answering that no clause applies, because its prompt doesn't say what to do when a return comes too late. So panels 2 and 3 refine `policy`, not `draft`: 1.1 and 1.2 are `policy`'s versions, wherever an earlier decision says `draft`'s. Whether the first fix goes too far is found out by recording it. If it doesn't, panel 2 changes: no mistake is invented and put down to a real model.
23. **An answer is found by what the model was sent.** Each recording carries a fingerprint of its input (a hash of it as JSON with sorted keys), and the app works out the same from what the recipe sends the step. An answer given to one question can't be passed off as the answer to another: if a step ahead changes what it says, the steps after it need recording again, and until then the run stops and says so.
24. **The draft prompt says what a partial refund is.** The first partial-refund recordings showed the prompt, not the model, at fault: one item of a larger order refunded at its full price fitted both of its definitions, and five of 13 answers were marked wrong for choosing the other word. Reworded before 1.0 is final: a refund gives back everything paid for the order, or the delivery fee when it only came late; anything less is a partial refund. Only the draft step's answers are recorded again, so the counts in panel 1 and decision 21 may move.
25. **A candidate is judged alone.** It is run in the published recipe in place of the one step it would replace, beside the same other instances, so a difference can be put down to it. Only tickets both versions have been recorded answering are compared; a loss where none is allowed holds at once, a hold by chance waits until its slice is complete (spec 06), and nothing is ready until all 275 are compared.
26. **`policy@1.1` is a real attempt at the fix,** written by Claude acting as the refiner, from the 27 recorded failures and nothing else. It isn't written to go too far; its recordings will say whether it does (decision 22). The governor only says where a candidate stands for now: proposing the move to shadow, with a person's approval, comes with slice 2.
27. **The counts with the reworded draft prompt** (13 December 2026, replacing decision 21's). Refunds outside the window: still 17 right, 27 wrong and 1 unsteady, but the mistakes are different ones: 10 refunds and 1 replacement not owed, 5 passed to a person for no reason, 9 refused rightly without naming the clause, and 2 answered as if only a question. All 27 still follow the policy step saying that no clause applies. Partial refunds: 27 right, 2 wrong, 1 unsteady; all three followed the policy step naming clause 7, damaged items. The tour's example is T-0219 (a sale item returned on day 29), since T-0242 is now refused.
28. **The smaller model, on the same two slices** (13 December 2026, the same prompts as decision 27). Refunds outside the window: 22 right, 22 wrong, 1 unsteady; against the larger model it gains 10 customers and loses 5 (T-0203, T-0205, T-0211, T-0214, T-0235), so the gate would hold it. Partial refunds: all 30 right, gaining 2 and losing none. Both models sometimes give an amount in dollars or euros: in 10 of the larger one's 30 partial-refund replies and 5 of the smaller one's. Nothing the draft step is sent says the shop sells in pounds. One of the smaller model's replies also speaks of a "60-day return window" the shop doesn't have. Decisions and clauses can't show either, so they are real cases for the judge (slice 2), and the wording is left alone until then. The comparison changes all four steps at once, so it is about the recipe, not any one step (spec 06).
29. **The judge is asked one question about one reply: would you send it?** (13 December 2026, slice 2.) If not, it names the first of three problems: a wrong fact, promising too much, or unclear or unkind. It never sees two replies side by side, so it can't favour the first or the longer, and its verdicts go to the gate we have: a reply fit to send before and not now is a customer lost. (Panel 4's "compares them" means this.) Only replies with the right decision are judged, since decisions compare exactly. It runs on `qwen3.8-27b`, free on Groq like the others and from another maker, so it never marks its own family's work; the model is a preview there and may go, which the recordings outlive. It answers with what it found and then the problem, or none. (A first form also asked whether to send, and in 2 of the first 6 replies it said to send one it had just found a wrong fact in, so one question now has one answer. That was changed before its answers were compared with the marks beyond those first replies.)
30. **The judge's own evidence is a person's marks.** 40 recorded replies, picked by chance: ten from each of the two models on each of the two recorded slices (`judge/replies.jsonl`). The user marks them with `./agent-demo mark` under the judge's own rules, without being told which model wrote a reply or what the judge said. The first time, a whole reply on one screen with one question, all 40 were marked fit to send, at least seven of them plainly against the rules, so the tool is now a local page that asks three or four small questions about each, with the customer's email, the amounts in words, the rules in short and the days counted always in view beside the reply. It shows what to compare and never says what it found. The bar, proposed before either has answered: they agree on at least 36 of 40, and the judge catches at least 8 in 10 of the replies the person would not send. If the judge's prompt is changed after its answers are compared with the marks, it needs newly picked replies, or it would be fitted to these.
31. **The first judge misses its bar** (13 December 2026, `judge-1.0-aea1f17d2e90`). It agrees with the person on 36 of 40, which is enough, and catches 7 of the 9 they would not send, where the bar needs 8. So it isn't trusted yet, and nothing rests on it. It missed R-09 and R-14, both about the customer keeping the item, which the rules say nothing clear about and the marking page coloured as a possible offer. It held two the person would send: R-25 ("No need to send anything back", which can be argued either way) and R-38, where it counted 21 days and the reply's 22 is right. One of its 7 catches is for the wrong reason: in R-08 it never mentions the dollars. The marks stay as they were made: changing them after seeing the judge's answers would be marking to its score.
32. **Judge 1.1, and a second round.** The user's rule (13 December 2026): money back means the item comes back, so giving the money and letting the customer keep the item promises too much; offering that they keep it instead of having the money is fine. The judge is told this, and is sent the days since delivery, counted by code. A new version of the judge is tested only on replies not used before, since the first round showed where 1.0 fails: 20 more (`round: 2` in `judge/replies.jsonl`), five from each model and slice. Its bar, set before either has answered: agree on at least 18 of 20, and catch at least 8 in 10 of those the person would not send. Twenty is few, so a pass is trusted less than forty would be. The person would not send 7 of the 20, so the judge must catch at least 6. Two marks, R-41 and R-59, were changed to "send" before the judge answered: the customer's email could be read as two calendars sent and one paid for, and the order shows she paid for the one she was returning.
33. **Judge 1.1 meets its bar** (13 December 2026, `judge-1.1-673323d47b68`). It agrees with the person on 18 of 20, and catches all 7 they would not send, each for a reason that holds. It also held two good replies: R-54, for not saying the item must come back, which its rules say is fine, and R-60, for calling on clause 8 where it doesn't apply. So it errs on the side of holding. It passes with nothing to spare: the two marks changed before it answered (decision 32) are ones it agrees with, and as first made it would have agreed on 16 and missed the bar. It is trusted to judge replies in shadow, where a person sees what it holds, and its evidence grows as more replies are marked.
34. **The judge is in the app, and its bar is in the catalogue** (13 December 2026). How two replies are compared is a fact about `support-reply`: the decision and clause exactly, the wording by `judge@1.1`, whose verdicts count only while it agrees with a person on 9 replies in 10 and catches 8 in 10 of those they would not send (decision 30's bar, as shares). The app works the judge's agreement out from its recordings and the marks each time, and keeps it as an eval run of its own. A judge that misses the bar, or hasn't been compared on all its test replies, has its verdicts left out everywhere, not only at publishing: the trouble is put down to the judge, and the candidate is neither helped nor harmed. A trusted judge's verdicts are shown beside a candidate's and never hold it (decision 33). `judge@1.0` is withdrawn. Two replies that are word for word the same aren't judged. So far that is every reply policy 1.0 and 1.1 both decide right, 7 of 7, since the draft step was sent the same clause.

## What exists and what is missing

Read against the code on `main` at f2a7442, and again on 11 December 2026 after the data pipeline demo (slices 0 to 10), which built several of the pieces below in general form.

| Needed | What exists | What is missing |
|---|---|---|
| **Specifications and instances** | Addresses (`Address`, `Resolver`); `Instance` (identity, realises, host) declared in `instances.yaml` and named in each topology; catalogue entries made of aspects, with a new aspect needing only a model and schema (spec 05 pass 4); the data pipeline demo added `owner`, `cost` and `fusion` aspects that way. | Evals as an aspect of a version's specification; an instance that is a prompt (by its hash) on a model's refinement, named in the topology of every call it answers, its own record holding the prompt; a binding in the demo app that answers an envelope from the recordings, keyed by instance and ticket (decision 5: there is no live call to put anywhere else). |
| **Permission** | Visibility per caller and use (`Visibility`: serve, canary, shadow); approvals by owner, recorded with evidence (`Governance` in the data pipeline demo). | A `permission` aspect (who signed, when, uses) on the implementation, which names the model, and a gate that holds a proposal without it, naming what is missing. |
| **New wants and safeguards** | The governor's proposals can carry a catalogue change (`CatalogueChange`, spec 05 pass 7), approved by a person; outcomes carry an `expectation` with quality conditions (`:expectation`); the planner plans from wants and returns `NoPlan` naming the `missing` clauses nothing ensures and what would help. | A rule that proposes adding a want to an outcome from evidence (the failed cases it rests on); a published recipe found no longer to meet its outcome, and the planner's new recipe, with the added step, proposed in its place. |
| **Demands** | `NoPlan.missing`; versions at stage `planned`; the workshop and its writers (`FileCatalogue.writers`). | A demand: a specification in the workshop with no instance, its contract worked out from where the step must sit, its evals and the failed cases it rests on, approved by the owner of what it encodes; a coding agent, a second writer, whose delivery is an instance proved like any other. |
| **Anonymising and blocking** | Quality facts travel with the data (`Quality`, the envelope's `quality` aspect) and each step measures what it ensures (data pipeline slice 5); contracts with `requires`, and `Plan.faults` for a plan that breaks one. | The anonymise and restore steps and their facts; a blocking rule that refuses a call and hands the ticket to a person, recorded as a decision. |
| **The eval set** | Golden vectors (`amorphic-demo-env/golden/vectors.json`) read by tests; contracts on versions. | Evals as data the system runs, not tests the build runs: a versioned eval set in the catalogue, sliced, with unsteady cases, and an eval run recorded as evidence for an instance (story 7's conformance run). |
| **Comparators** | Outcome comparison is exact JSON equality in the pricing demo (`EvidenceRecorder.OutcomeCall.match`). The data pipeline demo compares by hash, then row by row, and `Differs` (in `:expectation`) sorts each differing row into expected, signed off, to sign off or unexplained against what a version declares. | A comparator for each schema, named in the catalogue: exact, within a tolerance, or judged. `Differs` is the nearest thing: a judged comparison is one more way to explain a difference. |
| **A judge** | Any catalogued capability can be invoked through `Invoker`. | The judge as a capability, whose verdict is an aspect of the comparison, and whose own evidence is agreement with human-labelled cases. A judge change is gated like any other change. |
| **The gate** | Governor rules gate on counts of matches and mismatches (`governor-rules.yaml`); the data pipeline demo's expectations gate on nights in a row met, with happy and unhappy paths (`Expectation`, `match: { runs }`). | The gate of decision 15: lost and gained per slice, the chance test, slices that allow no customer worse off, unsteady tickets set aside, all from the outcome's expectation. Holds name the slice, the counts and the tickets. |
| **A growing eval set** | The catalogue is an append-only log; a change is announced to readers. | Adding cases re-scores what is published and may raise a hold on something already serving. Old eval runs stay valid for the set they ran against. |
| **A refiner** | The planner writes to the workshop (`PlannedRecipes`, `FileCatalogue.writers`). | A writer that reads failed eval cases and appends the next prompt, private to itself, with a note naming the failures it addresses. |
| **Shadowing a sample** | Shadow and canary per call, the canary chosen once per plan (`PricingRoutes`, `ReloadableRouting`); a recipe held beside the serving one only on the occasions it is still needed (`FallbackGate`, data pipeline slice 8). | A shadow rate, so a costly shadow runs on a sample; proposals name the expected spend. |
| **Cost in tokens and money** | Story 2's cost: calls and ms per run (`Run.calls()`, `outcomes[].cost`, `recipe-costlier`). | Tokens and price per call recorded on the run; cost compared in money as well as calls. |
| **Contracts with judged conditions** | Clauses are `<schema> is <condition>`, only ever evaluated through `Clause.evaluate`, so a named condition can become something richer. | Conditions such as `reply is grounded` checked at run time by evals or the judge, so the planner's "facts held stay held" has evidence behind it. |
| **Decisions cite the evidence** | `DecisionLog` records who, rule, why, evidence and result; the data pipeline demo records each owner's approval with the evidence it saw, and regression cases from rows that differed. | The evidence names the eval run (set version, lost and gained by slice) and the shadow sample it relied on. |

### The headline, worked through

Panel 2 is the demo in one move, so it should be cheap to build first. `demo evals` would print something like this (the counts are a sketch until `policy@1.1` is recorded):

```
policy@1.1 on gpt-oss-120b, against 1.0 (published), eval set version 3 (275 cases)

  slice                   cases   lost  gained  unsteady
  refund in window           60      0       1         2
  refund outside window      45      0      10         1   no customer worse off
  partial refund             30      8       0         1   held: chance would do this about 1 time in 256
  delivery                   60      1       0         3   could be chance; the ticket joins the eval set
  account                    40      0       0         1
  hand to a person           40      0       0         2   no customer worse off

Held. 8 customers who got a partial refund right would now be refused. The 8 tickets: T-0305, T-0312, ...
```

Nothing judged is needed yet: decisions and clauses compare exactly. The judge arrives with panel 4, where the shadow compares whole replies.

Two things keep this honest:

- **The judge can be wrong.** It is a model too. Its verdicts are trusted only as far as its agreement with human labels goes, recorded as its own evidence, and a disagreement between judge and labels holds the judge, not the candidate.
- **Evals measure the set, shadows measure the traffic.** A prompt can pass every case and still meet tickets nobody wrote down. That is why act 1 shadows after the eval gate, as the pricing tour shadows after the golden vectors.

## Slices

Each slice ends with the pricing tour and the data pipeline tour still passing unchanged and this demo's acceptance step passing. Framework work is general, tested with neutral examples, and lands in `amorphic-systems/`; the demo's part lands in `agent-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **Groundwork.** `agent-demo-app/` and `agent-demo-env/`, the policy, the four steps as instances answering from the recordings (no model is ever called), `anonymise` and `restore` catalogued as the data team's code and unused, the tickets, the eval set with its unsteady cases, and the current pipeline as a recipe | `./agent-demo run` answers a ticket; `./agent-demo evals` prints each slice's results; the other tours are unchanged |
| 1 | **Eval runs as evidence, and the gate.** An eval run recorded against an instance; the gate of decision 15, read from the outcome's expectation | Panel 2: `policy@1.1` judged against 1.0, and, if it goes too far, held, naming the slice, the counts and the tickets |
| 2 | **Comparators and the judge.** A comparator for each schema in the catalogue; the judge as a capability with its own evidence; shadow comparisons by comparator | Panel 4: 1.2 shadowed, the judge's verdicts in `/evidence`, publish proposed and approved |
| 3 | **The refiner.** A workshop writer that proposes the next prompt from failed cases; failed cases joining the eval set | Panels 2 and 3 happen without a person writing a prompt |
| 4 | **A want from failures, and a demand.** A governor rule that proposes a new want on the outcome from the failed cases; the published recipe found short of it; `NoPlan` turned into a demand, approved by its owner | Panel 5: `decision is policy-checked` approved, the demand for it raised and approved by finance |
| 5 | **Built to order.** The coding agent as a second writer; its delivery an instance proved by the evals; the planner's recipe with `refund-rule` added, proved and published | Panel 6: refund-rule 1.0 held on the sale-items gap, 1.1 passing, the refund check in the recipe, nobody having drawn it |
| 6 | **Permission, the anonymiser, cost and sampling.** The `permission` aspect and a gate that holds without it; a model that requires `ticket is anonymised`, met by the planner adding `anonymise` and `restore`; a blocking rule that hands a ticket to a person; tokens and price recorded per call (from the recordings), a shadow rate, and proposals that name spend | Panel 7: `gpt-oss-20b` held until its permission is recorded, then shadowed on a sample with the anonymiser ahead of it; the proposal names the saving and the shadow's cost; one ticket blocked and recorded |
| 7 | **Smaller, and code.** `gpt-oss-20b` promoted on the same gate; a code step replacing part of a model step, shadowed and promoted | Panel 8 |
| 8 | **The planner's shorter path, the safeguards kept.** Contracts on every step; a structured-output step that ensures what classify and extract ensured; the planned recipe shadowed and published | Panel 9: two model calls instead of four, with matching evals, the anonymiser and the refund check still in |
| 9 | **Tour, storyboard and guide.** `./agent-demo tour` tells the nine panels in plain words from the reader's side; a guide captured from a fresh clone | A newcomer can follow the guide and the tour without reading the code |

Slice 1 alone is worth showing: it is the headline, and it needs no judge.

## Questions

Each can wait until its slice.

1. **Judge evidence** (slice 2). Settled by decisions 29 to 34. Left: whether an approved judge's word should ever hold a candidate by itself, once it has been tested on more replies.
2. **What a demand holds, and what the coding agent is sent** (slices 4 and 5). How the contract is worked out from where the step must sit; whether the agent sees the failed cases, the evals or only the contract; and whether a demand can be refused or expire.
3. **Shadowing real customer text** (slice 6). Whose permission it is (the shop's agreement with the model's provider, the customer's consent, or both), and whether a permission expires (it sits on the implementation, decision 8).
4. **What anonymising removes, and how well** (slice 6). A fixed list (names, emails, phone numbers, addresses, card numbers) with the shop's order references kept, measured on the invented tickets (version 1.0 works from patterns; read through by eye, it misses a few signatures, such as "Margaret Oyelaran (Mrs)" and "The Okonkwo family", some names inside a message, and card numbers written with spaces); and whether a missed item found later withdraws the anonymiser's version, as a wrong report withdraws a recipe.
5. **The order lookup** (later). Whether checking extract's facts against the shop's order records becomes a third safeguard, and whether that is this demo or the next.

## Out of scope

- Training or fine-tuning models. Refinement here means prompt versions.
- Calling a model while the demo runs. Every response is recorded (decision 5); recording new ones is the maintainer's job, outside the demo.
- A coding agent writing code while the demo runs. Its deliveries are recorded and committed, and the tour says so.
- Real customer data, and real agreements with model providers. The tickets and the permissions are invented; the tour and the guide say what would be needed in real use.
- A general eval platform. The eval set is a few hundred invented tickets; what matters is that evals are evidence the governor reads.
- Agents that choose their own tools. Each step is one call with a fixed prompt; the pipeline's shape is the recipe's or the planner's.
- Demands across many capabilities, with agents competing to fulfil them. That belongs to the extensibility end of the series.
- Authenticated identity for approvers (future story 6 in `docs/walking-skeleton-plan.md`).

## Progress

| Slice | State |
|---|---|
| 0 | Under way. Done: the policy, the 275 eval tickets, the four prompts, the recording script, the catalogue, the app, and `./agent-demo run` and `evals`. `anonymise` and `restore`, run by the app and used by no recipe. Still to do: the recordings for four of the six slices, and the live tickets |
| 1 | Built, waiting on recordings: the gate (`EvalGate` in `:expectation`, tested on greetings), read from the outcome's expectation in the catalogue, with a draft spec (`docs/specs/06-eval-runs-and-the-gate.md`); eval runs kept as evidence (`EvalRunLog`); `policy@1.1` in the workshop; and `./agent-demo candidates`, which compares it with 1.0 and says whether the governor holds it. On all 45 refunds outside the window (13 December 2026) `policy@1.1` gains 22 and loses none, with 1 unsteady: 40 right against 17. Two of the 5 still wrong (T-0229, T-0239) start at classify, which calls them delivery, and T-0229's reply still offers a full refund though its decision is `answer`. Panel 2 is told once the partial refunds are recorded, which say whether it goes too far |
| 2 to 9 | Not started |

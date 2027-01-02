# Spec 06: Eval runs and the gate

**Status:** pass 1, draft, 13 December 2026. Written by Claude from decisions 8, 15, 25 and 26 of the agent demo's plan (`docs/history/agent-pipeline-demo-plan.md`) and from the code, which came first this time. What has been settled with the user is at the end.

**Pass 1** covers comparing two instances on cases with known answers. **Pass 2** (section 10, the same day) covers comparing two answers by judgement, and what a judge must show first. **Pass 3** (section 11, the same day) covers the trial on live requests that follows.

Builds on [spec 01](01-consistent-addressing.md) (versions and instances), [spec 03](03-topology.md) (who answered), [spec 04](04-composition.md) (recipes) and [spec 05](05-catalogue.md) (the catalogue and the workshop). The words are those of `docs/terminology.md`. The examples here are a greeter, as in the framework's tests.

---

## 1. Purpose

A new version earns its place by evidence. Where the old and new answers should be identical, the evidence is a count of matches. Where they need not be, as when an answer comes from a language model, a mismatch says only that something changed. It does not say whether the change was for the better.

Cases with known right answers say which. Both versions answer the same cases, and the comparison is made case by case: who was right before and is wrong now, and the other way round. The gate turns that into one of two answers, held or not, by rules written down in advance.

## 2. Terms

| Term | Meaning |
|---|---|
| **Eval set** | Cases with known right answers, addressed `pkg:evals/<name>@<version>`. |
| **Case** | One input and its right answer, in one slice. |
| **Slice** | Cases of one kind, judged on their own. |
| **Eval run** | One instance's result on each case of an eval set: evidence about that instance. |
| **Unsteady** | Said of a case whose repeated answers, by the same instance, disagree. |
| **Lost, gained** | A case right before and wrong now; a case wrong before and right now. |
| **Gate** | The rules that say whether a candidate is held, kept in the outcome's expectation. |
| **Candidate** | The new version being judged, against the **published** one. |

## 3. The eval run

An eval run holds:

- the **instance** that answered, by its identity, and the address it **realises**;
- whatever answered **beside** it in the same runs, by identity, where the instance is one step of a recipe;
- the **eval set's** address, pinned to a version, with a hash of its content where it has one, so an edit that forgot to change the version still shows;
- the **result** for each case: right, wrong or unsteady.

**It belongs to the instance.** Two instances of the same version may do differently: the same contract met by two prompts, say. So evidence about one is not evidence about the other.

**An unsteady case counts neither way.** Some cases are answered several times, because an instance may answer the same input differently. Where its answers disagree, the result is unsteady, whether or not one of them was right.

**Runs are appended and never changed**, one JSON object to a line, with the time each was made:

```json
{ "at": "2026-12-13T09:00:00Z", "instance": "greeter-1.1", "realises": "pkg:demo/greeter@1.1",
  "eval-set": "pkg:evals/manners@1.0", "beside": ["voice-1"],
  "cases": [ { "id": "farewells-2", "slice": "farewells", "result": "wrong" } ] }
```

## 4. Comparing two runs

- **The same cases.** Runs over different eval sets, or different versions of one, are not compared. Nor are runs over different cases of the same set, unless both are first cut down to the cases they share.
- **One difference at a time.** A candidate for one step is run in the published recipe, in place of the step it would replace, beside the same other instances. Any difference can then be put down to it.
- **Only changed cases count.** A case both get right, or both get wrong, says nothing about which is better. In each slice, the comparison lists the cases lost, the cases gained, and the cases set aside because either run was unsteady on them.

## 5. The gate

The gate is part of the outcome's expectation, so changing it is a recorded change to the catalogue:

```yaml
expectation:
  evals:
    chance: 0.05
    none-lost: [farewells]
```

Each slice is judged alone, so a good average hides nothing. A slice holds the candidate when either is true:

1. **No case may be lost there** (`none-lost`), and at least one was.
2. **Chance would seldom lose that many.** If neither version were better, each changed case would be as likely lost as gained, like the toss of a coin. The chance is that of getting at least so many tails in so many tosses. The slice holds when it is less than `chance`, and only once the slice is **complete**: every one of its cases answered by both.

The first kind of hold doesn't wait, since luck plays no part in it. The second does, because the gate is looked at again as answers arrive, and each look is another chance for bad luck. With 20 changed cases and a candidate no better or worse, looking once at the end holds it about 1 time in 50, and looking after every change about 1 time in 10. Until a slice is complete, one that loses more than it gains is a **warning**, shown and not acted on.

This is McNemar's test in its exact form, one-sided, since only harm holds. Some results, with `chance` at 0.05:

| Lost | Gained | Chance | |
|---|---|---|---|
| 4 | 0 | 1 in 16 | not held |
| 5 | 0 | 1 in 32 | held |
| 8 | 0 | 1 in 256 | held |
| 5 | 3 | 93 in 256 | not held |

The candidate is held if any slice holds it. A hold names the slice, the cases lost and the reason. A gate that names a slice with no cases in it is refused, since a misspelt name would otherwise protect nobody.

**What the gate does not say.** A candidate that is not held has not been shown to be better, only not shown to be worse. A small slice can't show much: one with four cases can never hold by chance alone. That is why the slices where harm is worst go in `none-lost`.

## 6. Where a candidate stands

| State | When |
|---|---|
| **Held** | Any slice holds it, whether or not the other slices are complete. |
| **Waiting** | Nothing holds it, and not every case has been answered by both. |
| **Ready** | Every case is compared and nothing holds it. It may be tried beside what serves. |

A hold stands for the runs it was made from. Nothing lifts it but a new candidate, or new runs. While a candidate waits, nobody is at risk: it answers no one until it is ready and tried in shadow.

Ready is not published. An eval set measures the cases someone thought of, so a candidate goes on to shadow, beside the published version on live traffic, before a person approves it.

## 7. Expectations without a deadline

An expectation has a deadline, because an outcome made in cycles can be late (decision 24 of the data pipeline's plan). An outcome that is asked for rather than made in cycles has nothing to be late for in that sense. Its expectation may leave the deadline out, but only where it has an eval gate, so that no expectation expects nothing.

## 8. Out of scope for pass 1

- Comparing answers by judgement, and the judge's own evidence: pass 2, section 10.
- Live requests, and proposals and approvals: pass 3, section 11. Sampling them is still to come.
- Eval sets as entries of their own in the catalogue. They are addressed, and a run names the address. Since 2 January 2027 a version's spec can carry one, as its test cases ([spec 05](05-catalogue.md), section 54).
- Cases joining an eval set, and judging what is published again when they do.

## 9. Where it is built

`:expectation` has `EvalRun`, `EvalRunLog` and `EvalGate`, tested on greetings and farewells. `EvalSet` is for cases whose answers can be marked by comparing them: it sends each one and gives the run. `Expectation.evals` reads the gate from the catalogue's `expectation` aspect (`pkg:schema/catalogue-expectation@1.0`). Running a candidate in the published recipe, and the three states of section 6, are in the agent demo for now (`Candidates`), and move to the framework when a second demo needs them.

## 10. Comparing by judgement (pass 2)

Some answers are prose, and two good ones are seldom the same text. How two answers of a schema are compared is said once, on the schema's catalogue entry, in its `comparison` aspect (`pkg:schema/catalogue-comparison@1.0`, root definition `pkg:definition/schema@1.1`):

```yaml
- entry: pkg:schema/greeting@1.0
  comparison:
    exact: [to]
    judged: { field: words, by: pkg:demo/ear@1.0, agree: 0.9, catch: 0.8 }
```

- **The exact fields come first.** Where one differs, the answers are different and nothing is judged.
- **The same words aren't judged.** The judge is asked only when the judged field differs.
- **The judge reads one answer at a time,** and says whether it is fit to give. It never sees the two side by side, so it can't favour the first, or the longer. Its two words then make the comparison:

| Before | Now | |
|---|---|---|
| fit | fit | both fit |
| fit | not fit | lost |
| not fit | fit | gained |
| not fit | not fit | neither fit |

- **A missing word is said to be missing.** If the judge hasn't answered about either one, the two are not judged.

**The judge is a catalogued version like any other,** named at one version, since another version may judge differently. Its own evidence is **agreement**: what it says of answers that a person has marked too. The comparison sets the bar, in two shares:

- `agree`: of all the answers, those on which it says what the person said;
- `catch`: of the answers the person would not give, those it would not give either.

Both are needed. Where nearly every answer is fit, a judge that passes everything agrees nearly always and catches nothing. If the person marked none unfit, the bar isn't met, since nothing shows that the judge catches any.

Until the judge meets its bar, its verdicts don't count in any comparison. That says something about the judge and nothing about the candidate, which is neither held nor helped by it. A new version of a judge is tested on answers the earlier one wasn't, or it would be fitted to them.

`Comparison` and `Agreement`, in `:expectation`, hold this. The agent demo keeps a judge's agreement as an eval run: a case is right where the judge said what the person said, and the slices are what the person said.

## 11. The trial on live requests (pass 3)

A candidate that is ready (section 6) is tried: the published recipe with the candidate in place of one step is added to the workshop at stage shadow, so it answers every request beside the published one, and no caller gets its answer (spec 04, section 10). One candidate is tried at a time, so that a difference can be put down to it.

New versions of several steps can be one candidate, where each is held back by what another step gives it. The recipe with all of them in it is what is judged, tried, published or stopped, and nothing is put down to any one of them. What each did alone, a person's word included, says nothing about them together, or the other way round: those are other answers. Stopping them withdraws the recipe and leaves the versions as they were; publishing it publishes them all, one stopped alone included.

Nobody knows the right answers to live requests, so the two answers are compared with each other, by the schema's comparison:

- **The same in every exact field.** The wording is compared as section 10 says. The result is shown and holds nothing.
- **Different in an exact field.** A person says which answer is right: the new one, the old one, both or neither. They may change their mind, and their last word counts. Their word is about one pair of answers, so if either instance changes it doesn't carry over.

The expectation says how many live requests both must have answered:

```yaml
expectation:
  evals: { chance: 0.05, none-lost: [farewells] }
  live: { compared: 20 }
```

This isn't `match`, which counts results that must be the same. A fix is meant to differ somewhere.

| The governor proposes | When |
|---|---|
| **to try it** | It is ready, and nothing else is on trial. |
| **to publish it** | The gate still doesn't hold it, enough live requests are compared, every difference has been read, and the old answer was preferred on none. |
| **to stop the trial** | The gate holds it, or a person preferred the old answer somewhere. The version and its recipe are withdrawn, with the evidence as the reason. |

Each move waits for a person. The evidence is looked at again when they approve, and the decision is recorded with who approved it and what it rested on.

`Expectation.live`, in `:expectation`, holds the number. The trial and the proposals are in the agent demo for now (`Live`, `Governor`).

## 12. Testing a check on its own

18 December 2026, for slice 5 of the agent demo. The gate asks whether customers would be worse off than today. A check that misses something never makes them so: it only leaves things as they are. So a check is also tested by itself, before any recipe uses it, against the right answers and not against today's. It is sent each case with the facts as they truly are, so that no step before it can be to blame. It must pass every right answer and stop every wrong one it is offered. Any miss holds it, and the run is kept as evidence about the instance.

A recipe with a check added is then judged as a whole by the gate.

## Decisions

13 December 2026, with the user:

- **A change to several steps is judged as a recipe.** Where a candidate changes more than one step, the recipe itself is what is judged, against the published recipe, and the evidence is about the recipe. Nothing is put down to any one of its steps. (Built 18 December 2026 for a recipe that a step is added to, and 19 December for new versions of two or more steps, each taking the place of the one that serves. Not yet for two steps moving to a smaller model together.)
- **Changing the gate needs the outcome's owner.** Any change to an outcome's gate, looser or tighter, is approved by whoever owns the outcome, and recorded with who approved it. (Not built yet: the approvals of section 11 are any one person's.)
- **A hold by chance waits until its slice is complete,** with a warning until then. A loss where none may be lost holds at once. Judging several slices still holds a good candidate by bad luck a little more often than judging one, which is accepted: a hold only means a person looks again.

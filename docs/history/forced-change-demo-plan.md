# Forced Change Demo: Plan

**Status: built.** All the slices, 0 to 8, are done. `./forced-change-demo tour` tells the story, [the guide](../../demos/forced-change/docs/guide.md) walks it by hand, and [the article](../../demos/forced-change/docs/article.md) says what it shows. In order: the test, the six services, what is inside them, a patched build earning its place, a rewrite written once, proved and used again, the catch that puts it right everywhere, the three ways out for the service nothing here can patch, and what it all took. The decisions the user has made are marked; the rest are suggestions, including every service, date and library named here.

**Where its governor lives (22 December 2026).** What it looks for, what its changes do and its wording are this demo's own (`Governor`, `Trials`, `WaysOut`). Approving and the one decision log are the framework's shared governor, `:approval` ([the shared governor plan](shared-governor-plan.md), slice 5). A rewrite's history (`Rewrites`) and a risk accepted (`Acceptances`) keep their own logs in `:builds`.

A fifth demo in this repo. Its working name is **Patched by Friday**. In the series: *Moving the work* changes shapes safely, *Reshaping the pipeline* proposes the shape, *Judging the answer* adds what the shape lacks, *Making room* sees a shortage coming, and this one has to change by a date that somebody else set.

Like the others, it has its own app, environment and tour, and takes ideas, not code, from them. Read with future stories 5 and 7 in `docs/history/walking-skeleton-plan.md` (the redeploy is a goal; a build earns the versions it realises) and "Plans and topologies" in `docs/history/planner-plan.md`.

## Intention

The reader is in charge of a shop's six small services. They work, and nobody wants to change them. On Monday a notice arrives: a library has a hole, and everything that contains it must be patched by Friday.

In the other demos, waiting is safe. If the evidence isn't there, the governor holds and the old version carries on. **Here the old version is the danger, so every day of holding has a cost.**

The patch isn't only a new version number either. The library's fix renamed some methods, so the services' code must change too. That is work for a coding AI, but asking it to rewrite each service in turn leaves six answers that may not agree. Instead, **the AI writes the change once, as a tool, and the tool makes the same change everywhere.** So one catch can be put right once, and applied to every service.

The reader wants three things:

1. **Everything patched by Friday,** or a person knowingly accepting what isn't.
2. **No customer given a wrong answer by the patch,** shown by evidence.
3. **The same change made everywhere,** so what one service teaches, all of them get.

## What this demo shows that the others don't

| | The other demos | This demo |
|---|---|---|
| What starts a change | Something we want, or see coming | Somebody else's notice, with a date |
| What holding costs | Nothing: the old version is fine | Another day with the hole open |
| What the AI makes | A plan, a prompt or an answer | A tool that changes code, used again without the AI |
| What earns trust | A version | Each build, even when the version hasn't changed |
| What a plan is for | An answer or a report | A state of the system: nothing running contains the old library |

## Two rules

**Urgency never lowers the bar.** It can change how fast evidence is gathered, the order of the work and who is asked. It never changes what counts as evidence. If something goes ahead without enough, a person has accepted a named risk until a named date, and the record says so.

**Reuse saves the thinking, never the checking.** There are two proofs, and neither stands in for the other:

| | What it shows | When it is earned |
|---|---|---|
| **The rewrite** | It makes the intended change to code | Once for each version of the rewrite, then reused |
| **The patched build** | This service still gives the right answers | Every time, by every build |

On tokens, the claim is modest. Slice 0 found that writing a rewrite cost more than changing two small services directly, and would break even at about the fourth. The demo shows the counts as they are and doesn't lead with a saving.

So the AI is never trusted directly. A poor rewrite costs time and tokens, and still has to get past both. This makes a wrong answer much less likely, not impossible: live comparison can only catch what live requests contain. Panel 6 is about exactly that.

## The rewrite

[OpenRewrite](https://docs.openrewrite.org/) changes Java code by rule. Give it a rule, such as "this method is now called that", and it edits every place the rule applies, leaving the rest of the file alone. The same rule on the same code gives the same result, and running it costs no tokens.

OpenRewrite calls these rules *recipes*. That word already means something else here (the steps of an outcome), so this demo says **rewrite**.

A rewrite is catalogued like any other capability, for example `pkg:rewrite/tidy-dates-1.4-to-1.5@1.0`, with a version, a contract and a cost.

| Step | What happens | Tokens |
|---|---|---|
| **Look** | Does the catalogue already hold a rewrite for this change? If so, use it | None |
| **Prepare** | If not, the AI writes one, with before-and-after examples, from the library's release notes and the first service's code | Most |
| **Prove** | The checks below | None |
| **Approve** | A person reads it and says by name that it may be used. Each version needs its own approval | None |
| **Reuse** | The next service gets the same rewrite | None |
| **Improve** | A service shows a gap. The AI is sent the rewrite, its examples and that gap, not the whole service, and returns the next version | Some |

A rewrite is proved when:

- every "before" example becomes its "after";
- code it shouldn't touch comes out unchanged;
- running it a second time changes nothing more;
- it passes every example of the versions before it, except those of a version that has been withdrawn.

The last one is the rule the planner already applies to contracts: within a major, a later version promises no less than an earlier one, and withdrawing a version is how a wrong promise is put right. Rewrite 1.1 corrects an example that 1.0 had wrong (`parse(text)` becoming plain `read(text)`), so 1.0 is withdrawn, with the caught case as the reason.

### What a rewrite may not do

A rewrite is produced by an AI and then run on our code, so it has limits of its own:

- **It may not change how it is judged.** One that edits tests, recorded cases or build checks is refused.
- **Plain rules first.** OpenRewrite allows rules made only of settings (YAML), expression templates, and ordinary Java. The AI uses the first that can do the job. A rewrite containing Java is a program, and the demo refuses it.
- **It may not be used until a person approves it.** Proving it runs it on examples only.
- **It runs shut in:** it is given only a copy of the service's code, it may only edit those files, and anything it asks OpenRewrite to download is refused. This is the demo's own check and not a wall put up by the operating system. It is enough for a rewrite made of settings, and wouldn't be for one that is a program, which is why those are refused.

### An improvement goes back over earlier work

When a rewrite improves, the new version is applied again to every service already patched, starting from each one's **original** code, and the result is compared with what is running. Where they are the same, nothing happens. Where they differ, that service has a new build to prove.

It starts from the original because the rewrite looks for calls to the old library, and patched code no longer has any.

This is how one catch protects every service.

## The library and its trap

The library is invented, so the demo makes no claim about a real product. `tidy-dates` reads dates written by people.

| | 1.4, with the hole | 1.5, the fix |
|---|---|---|
| The hole | A very long date keeps it busy: 30 digits take half a minute, and each digit more about twice as long | Long text is refused |
| Computer dates (`2027-03-02`) | `parseIso(text)` | `readIso(text)` |
| People's dates (`02/03/2027`) | `parse(text)`, day first | `read(text)`, or `read(text, order)` |
| **Not in the release notes** | | `read(text)` tries **month first**, then day first |

So 1.5 still reads `31/08/2027` correctly, since there is no month 31. It reads `02/03/2027` as 3 February. Every test written with a date late in the month passes.

## The services

| Service | Faces | How it uses the library | What happens |
|---|---|---|---|
| **checkout** | Customers | `parseIso` | The first. The AI writes rewrite 1.0 from it |
| **delivery** | Customers | `parseIso`, passed as a method reference | Patched with 1.0, which handles this form too |
| **gift-cards** | Staff, about six calls a day | `parse`, on expiry dates | Patched with 1.0. Every recorded card expires at the end of a month, so nothing shows |
| **returns** | Staff, at the tills | `parse`, on dates of purchase | Patched with 1.0. Caught by live comparison. Rewrite 1.1 states the order |
| **labels** | Warehouse | Not directly: it is inside a supplier's label library | Nothing of ours to rewrite, and the supplier has no fix yet |
| **stock-count** | Warehouse | Doesn't | Left alone |

**The catch, in numbers.** A return is allowed for 28 days. On Thursday 4 March 2027 a customer brings back something bought on `02/03/2027`, two days ago. The patched build reads 3 February, 29 days ago, and would refuse it. The old build is still the one answering, so the customer gets their refund.

## Storyboard sketch

### Act 1 · The change is made once

| # | Panel | What the reader sees |
|---|---|---|
| 1 | **Where is it?** (Monday) | The notice names a library. The inventory names five running builds that contain it, one of them through a supplier's library |
| 2 | **What's the plan?** | A goal, "nothing running contains `tidy-dates` 1.4", and a plan that takes the services customers can reach first. No rewrite is catalogued, so the AI must write one |
| 3 | **Written once** (Tuesday) | Rewrite 1.0, its examples and what it cost. checkout is patched, compared beside the old build, and takes over |
| 4 | **Used again** | delivery is written differently, and the same rewrite patches it with no tokens spent |
| 5 | **The quiet one** (Wednesday) | Six calls a day would take weeks to count as evidence. The recorded requests are replayed instead, and gift-cards goes through with no tokens spent |

### Act 2 · The deadline

| # | Panel | What the reader sees |
|---|---|---|
| 6 | **The caught one** (Thursday) | returns passes every recorded case, then differs on a live one. The governor holds it and says what another day costs. Rewrite 1.1 states the day comes first, 1.0 is withdrawn, and the case joins the recorded ones |
| 7 | **One catch, every service** | 1.1 goes back over the earlier work. checkout and delivery don't change. **gift-cards does**: it had the same fault, live since Wednesday, and no customer had met it yet |
| 8 | **The one we can't patch** (Friday) | labels waits on its supplier. The reader chooses: the older label service, which doesn't contain the library; printing turned off; or the risk accepted until a date |
| 9 | **What it took** | What was patched and when, what was accepted and by whom, and the tokens spent beside what writing each change separately cost |

Panel 7 is the one to design everything else around. It is also the answer to "isn't this what Dependabot and CI do?" They propose the new version and run the tests you already have. Here the tests passed.

Panel 7 also admits something: gift-cards went live with a fault, on evidence that met the bar. The replayed requests had no date that could show it. The demo should say so plainly, and the gate's answer afterwards is a recorded case, not a higher count (future story 4, "the gate checks coverage, not just a count").

## Decided

1. **The AI prepares, proves, reuses and improves a rewrite** with OpenRewrite, so tokens are saved while it stays safe (the user's idea).

   After slice 0 (14 December 2026) the user agreed to go on with a changed claim: the demo's point is one change made everywhere and put right everywhere, with the token counts shown and not led with.
   On 20 December 2026 the user named what matters most about it: **a rewrite is deterministic, so the change is an asset that can be audited.** Asking an AI twice may give two answers. Once the rewrite is written, the same rewrite on the same code gives the same result, with no AI. So it can be read and approved before it is used, kept with its version and examples, and traced: which services it changed, which build each use gave, and why a version was withdrawn. This, and not tokens, is the reason to prefer it. The tour, the guide and the article should lead with it (slice 8).
2. **A test comes first:** one library, two tiny services, and a real rewrite written by an AI for the first and reused on the second. Nothing else is built until it has worked.

## Suggested

3. **Its own demo,** the fifth. The pricing story is already full.
4. **The specification's version doesn't change when a build is patched.** A patched checkout is a new build of the same version. It starts with no evidence and earns that version again. In the terms of `docs/terminology.md` §5, a build is an instance, known by its hash.
5. **The AI's work is recorded,** as in the agent demo: made once with the maintainer's own key, kept in the repo, and the demo never calls a model. The token counts shown are the recorded ones.
6. **The saving is measured, not claimed.** We also record the AI changing each service by itself, without a rewrite. If reuse turns out to save little on services this small, the demo says so.
7. **Nothing is staged.** If the AI notices the month-first trap by itself, we keep that recording and find a different catch. We don't tell it to miss one.
8. **The planner weighs tokens** as a cost, so it chooses reuse because it is cheapest, not because we told it to.
9. **Easy patches go through on an approval given in advance,** as in *Making room*. It covers a build made by a proved rewrite with every comparison matching, and nothing else. *Not built:* there are only four patches, and the reader approves each.
10. **Accepting a risk is a decision with an end date.** When the date passes, the governor asks again.
11. **The days are simulated,** like the nights in the other demos.

## What exists and what is missing

| Needed | Today | Missing |
|---|---|---|
| Old and patched builds compared on live requests | The composer's shadow runs, evidence for each pair of instances | Built in slice 3 without the composer, which shadows recipes of capabilities |
| Where a library is | The inventory knows what runs and what it realises | What is **inside** each build, including through other libraries |
| A build earning its version | `instances.yaml` declares it, and the handshake checks the declaration | A record of builds by hash, and evidence for what each realises (future story 7) |
| A plan to change the system | The planner plans over data | Facts and actions about the system: what contains what, patch, build, run |
| Choosing the cheapest way | Named costs on a version, weighed by the planner | Tokens as one of them |
| A deadline | `Expectation` judges an outcome's delivery against times | A deadline for a goal, and a governor that counts the cost of holding |
| Approvals in advance | `Standing`, inside the capacity demo | Not built here (decision 9) |
| Running rewrites | Nothing | OpenRewrite, shut in, with the checks above |
| Recorded AI work | `Recordings`, inside the agent demo | The same idea for a coding task |
| An accepted risk | Decisions are recorded | A decision that ends on a date and is asked again |

## Slices

Each slice ends with the other demos' tours still passing unchanged. Framework work is general, tested with neutral examples and lands in `amorphic-systems/`; the demo's part lands in `forced-change-demo-*`.

| # | Slice | Done when |
|---|---|---|
| 0 | **The test.** `tidy-dates` 1.4 and 1.5, tiny `checkout` and `returns`, and a script that asks an AI for the rewrite and applies it. No framework, no app | A rewrite written for checkout patches returns without the AI; both compile; returns passes its recorded cases and reads `02/03/2027` wrongly. Tokens are recorded, with and without reuse. **Then we decide whether to go on** |
| 1 | **Groundwork.** The app, the six services, their recorded cases, a day of requests | `./forced-change-demo run` sends a day's requests and every answer is right |
| 2 | **What is inside.** A record of builds by hash, with their contents, and the notice | Panel 1 |
| 3 | **A build earns its version.** Evidence belongs to the build; recorded cases, then live comparison, or replay for a quiet service | A patched checkout, changed by hand, starts with no evidence and takes over once it has earned it |
| 4 | **Rewrites as catalogued things.** The proof, the limits, reuse and improvement, from recordings | Panels 3 to 5, each step asked for by hand |
| 5 | **The goal and its plan.** System facts and actions, tokens as a cost, exposure setting the order | Panel 2, and the plan choosing reuse by itself |
| 6 | **The catch.** The governor's hold with its cost, and an improved rewrite going back over earlier work | Panels 6 and 7 |
| 7 | **The deadline.** Three ways out, and a risk accepted until a date | Panel 8 |
| 8 | **What it took, then the tour, guide and article** (panel 9) | A newcomer can follow them without reading the code |

## Questions

1. ~~**The name.**~~ "Patched by Friday" stayed.
2. ~~**Which AI writes the rewrite,** and does the demo say which?~~ `gemini-3.8-flash` (slice 0). `rewrite write` names it.
3. ~~**Will the trap survive?**~~ It did, for this model (slice 0).
4. ~~**Are patched services really compiled during the tour?**~~ Yes (slice 1): the app builds all six as it starts, in about a second, each loaded apart from the others.
5. ~~**How is the cost of holding put into words?**~~ In words, beside its opposite (slice 6): waiting leaves the hole open one more day, on a service staff use; letting it go gives a different answer to about 12 in every 30 requests.
6. ~~**Should the hole be shown?**~~ Yes (20 December 2026, after a review): `./forced-change-demo hole`. Until then the hole was only said to be there: 1.4 refused a very long date at once, like 1.5.

## Out of scope

- **Business value.** The order follows who uses a service, a ranking fixed in the demo's code. It could be prioritised by what each service contributes to the business, including what waits on it: without labels, orders may not leave. It would never lower the evidence a build needs. The user's idea, 20 December 2026; see the next demo in `docs/history/walking-skeleton-plan.md`, "Future stories".
- **Real notices and scanners.** The notice is a file in the demo.
- **Finding holes.** Somebody else has found this one.
- **Languages other than Java.** OpenRewrite's core and its Java support are under the Apache 2.0 licence; several of its newer languages are not ([licensing](https://docs.openrewrite.org/licensing/openrewrite-licensing)).
- **A retired AI model.** It is the same forced change with one hard difference: after the date, there is no old version left to compare with. It would make a good later act.

## Progress

| Slice | Notes |
|---|---|
| 0 | Run on 14 December 2026 (`forced-change-demo-env/slice0/`, `gemini-3.8-flash`, one run of each, answers in `recordings/`). **What worked:** a YAML rewrite written from checkout patched returns with no AI; both compile; the recorded cases pass and the live request is refused, so the month-first trap survived (question 3, for this model). The model's direct changes made the same mistake. **What didn't:** reuse cost more, 4,207 tokens for the rewrite against 2,670 to change both services directly (1,419 and 1,251). The rewrite would pay for itself at the fourth service of this size, before counting any improvements to it. The user decided to go on (decision 1). To check: whether OpenRewrite's own test kit checks that a second run changes nothing (its [testing page](https://docs.openrewrite.org/authoring-recipes/recipe-testing) describes before-and-after and no-change examples, but not that), and that a rewrite needs the old library to hand to recognise its calls |
| 1 | Built 14 December 2026. `:forced-change-demo-app` (port 8500, no Docker) and `forced-change-demo-env/`: the six services, each declared in a `service.yaml` with the libraries it uses; `tidy-dates` 1.4 and 1.5 and the supplier's `labelkit`; recorded cases; and Monday's 296 requests, their right answers worked out by `scripts/make-requests.py` and not by the services. The app builds each service into a folder of jars, with every library it contains, and the same source gives the same bytes. `./forced-change-demo run` answers all 296 right. Gift cards run to the end of a month, which is why its cases can't show the trap. Also learnt: the rewrite from slice 0 handles delivery's method reference, so the gap panel 4 had relied on doesn't exist. |
| 2 | Built 14 December 2026. In the framework, `:builds` (`amorphic-systems/builds`, tests are a greeter): every jar says in its manifest what it is and what it uses (`Stamp`), so a `Build`'s contents are read from the artefact and not from what was declared; a build is known by the hash of its parts, `BuildLog` keeps each once, and a `Notice` finds the builds that contain an affected version, with the way it got in. In the demo, `./forced-change-demo notice` is panel 1 (five of the six builds, labels through the supplier's library) and `builds` shows what is inside each. The notice is `notices/long-dates.yaml`. Nothing records a notice arriving or anything done about it yet. |
| 3 | Built 14 December 2026. In `:builds`, a `Run` sends requests to one build and keeps what it answered otherwise than wanted; a `Gate` says where the build stands (untried, failed a case, comparing, held, earned: every recorded case right, enough requests compared, none different); and `EvidenceLog` keeps the runs by build hash, a day's requests counting once. In the demo a patch is written by hand in `patched/` (checkout and gift-cards): `patch` builds it and runs its cases, `run` sends the day to the serving and the patched build, `replay` sends a quiet service's 102 earlier requests (`requests/history/`), and `take-over` is a person's, refused until the gate is met (100 comparisons, `gate.yaml`). The comparing is the demo's own, over `:builds`; the composer's shadow runs are not used. gift-cards earns its place on replay although its patch reads dates month first, which is panel 7's fault waiting. |
| 4 | Built 17 December 2026. In `:builds`, a `Rewrite` (address `pkg:rewrite/<name>@<version>`, the library version it reads and writes, its text, who made it and for how many tokens, its examples) and `Rewrites`, an append-only log of what became of each: written, proved, used (service and build), withdrawn. A rewrite can be used only once proved, and not once withdrawn. In the demo, `Rewriting` runs OpenRewrite (8.90.4, Apache 2.0 parts) shut in: settings only, so nothing the AI wrote runs as a program; files outside those given are refused; and a second run over its own output must find nothing to do. `Patching` takes the AI's rewrite from `recordings/tidy-dates-rewrite-1.0.json` (the slice 0 answer, 4,207 tokens, never a live call), proves its examples plus one of our own that must be left alone, and applies it to a service's source with no tokens, writing `records/patched/<service>` and putting that build on trial as in slice 3 (the hand patches are gone). It refuses a service whose own code doesn't use the old library, so labels is refused. Commands: `rewrite write`, `prove`, `apply <service>`, `list`. checkout, delivery (method reference), returns and gift-cards all patch with 0 tokens; the AI changing a service by itself was recorded for checkout (1,419) and returns (1,251) only. **Not done:** the improved rewrite 1.1 and withdrawing 1.0 (the log can, but 1.1 needs a new recording made with the user's key, so it waits for slice 6, where the catch needs it); rewrites are kept in a log of their own and not yet in the catalogue, which slice 5 decides when the planner needs them as actions. Delivery runs 40 requests a day, so it needs three days to meet the bar of 100; the demo has two. |
| 5 | Built 17 December 2026, in the demo only (no framework change: the planner was general enough). `Planning` (`GET /plan/<notice>`, `./forced-change-demo plan`) puts the goal to the planner as facts about the system: each affected build is *affected*, each wanted *patched*, with `weigh: [tokens]` and no preference for reuse. Each way of patching is an action with a contract and a cost: `write-rewrite` (the recorded 4,207 tokens), `prove-rewrite`, `patch-<service>` (0, needs a proved rewrite) and `change-<service>-directly` (the recorded cost, or for the two never recorded the average of the two that were, said to be estimated). The planner chose to write one rewrite and reuse it (4,207 against about 5,340 by hand), nobody told it to. It reads the log: once the rewrite is proved it plans 0 tokens, and a patched service drops out. A service nothing can patch (labels: the library is inside a supplier's) gets "No plan", and the rest is planned without it. **Exposure sets the order** only where the plan leaves it open, and the demo does that, not the planner: the steps making the rewrite first, then customers, staff, warehouse. **Not done:** the actions are built in code from the notice and the recordings, not read from a catalogue (rewrites aren't catalogued yet; that waits until something other than this demo needs them); a want can't say "each of these" (any one matching dataset meets it), so each service has a schema of its own; the plan isn't run as a recipe, since each step is asked for by hand as before; and no case where changing by hand wins is shown, because once the rewrite exists reuse is free (the test for fewer than four services would need a smaller shop). |
| 6 | Built 20 December 2026. Rewrite 1.1 was recorded that day with the maintainer's own key (`forced-change-demo-env/scripts/record.py`); the tests make up their own (`CatchTest`). **The catch:** on Thursday returns answers 12 of 30 requests differently, `02/03/2027` first. `Governor` (`GET /today/<notice>`, `./forced-change-demo today`) holds it and says what waiting costs beside what letting it go would. `rewrite withdraw returns` is a person saying the original was right: the 7 different requests among the 12 join its recorded cases (`Cases`, `records/cases.jsonl`), 1.0 is withdrawn, every build it made is in doubt, and none on trial may take over. **Going back:** `rewrite again` applies the next version to each service's original code. The same build keeps its evidence and nothing happens; a different one starts with none. A patched build is now always compared with the **original**, because the one serving may be the faulty one. **The bar stays at 100 with a day left:** `replay` sends any service what it was sent earlier in the week, each day counted once, which gives returns its 120. **gift-cards** shows what the plan said it should: 126 requests match and none of them tells the new build from the faulty one, so the demo says so and asks for a case that does. `case gift-cards 01/04/2027 2027-03-04` is answered "expired" by the build serving and "accepted" by the original. It is advice and not a gate, since two builds may differ in bytes and in no answer. In `:builds`: `Rewrites.owed` (a later version must satisfy the examples of earlier ones not withdrawn), and the recorded cases are run again when more have joined. **Told to the AI:** the release notes, 1.0 and its examples, how the old and new code each read the caught date, and notes on OpenRewrite found by trying it (arguments are called `arg0`, types need their package). It isn't told how to put it right, though the notes make that easier to find. Its rewrite was right at the first try and refused for one example that kept an import nothing used any more; the second try was kept. **What it cost:** 14,955 tokens over the two tries, so 19,162 for both versions, against about 5,340 for the AI changing all four services by itself. Reuse did not save tokens here, and the demo must not say it did. **But the cheaper way is wrong:** the change the AI made to returns by itself (slice 0) has the same fault. The planner first chose it as the cheapest, so the recorded changes (`recordings/direct/`) are now built and sent the recorded cases, and one that gets a case wrong is not offered to the planner. Before the catch nothing shows it; after it, returns' gets 7 of 11 wrong, and the plan is to improve the rewrite. Only checkout and returns were ever recorded. **The audit** (`POST /audit`, `./forced-change-demo audit`, decision 1): every logged use of a rewrite is done again, from the rewrite as logged and the original code, and must give the build written down, byte for byte; each line also says who approved it and whether it serves. All 8 uses in the story do. It also names any service whose serving build is neither the original code nor what a logged rewrite makes of it, so a rewrite altered in the log, or patched code edited by hand, shows. Its limit: it holds the records to each other and to the code, and nobody signs them, so somebody who rewrote all of them together would not be found. |
| 7 | Built 20 December 2026. labels has the library inside a supplier's, so a person chooses a way out, and none is chosen for anybody (`WaysOut`, `GET /ways/<service>`, `./forced-change-demo ways labels`, `choose labels older`, `off` or `accept <date>`). **older:** version 0.9, from before the supplier's library (`services/labels/older/`), closes the hole and can't do labels for more than 7 days, so 9 of Friday's 80 are written by hand. It must earn its place like any other build, on the 100 comparisons, counting only what it can do; on Monday it hasn't, and is refused. **off:** closes the hole, all 80 by hand. **accept:** nothing by hand and the hole stays open. An accepted risk is in the framework (`:builds`, `Acceptance` and `Acceptances`, tests are a greeter): it has a name, the risk in words, the day it ends, and the hash of the build it is for, so a changed build isn't covered; 14 days ahead at most (`gate.yaml`). It ends by itself: accepted on Friday 5 March until the 12th, the governor asks again on Monday 15 March. Choosing again replaces the last choice, and every choice is kept. From the last day, `run` ends with anything nobody has decided. Days now run to 5 March, then 8 and 15 March. **Not done:** the supplier never sends a fix, so the story ends on the reader's choice; and panel 9, what it all took, has no slice of its own, so it goes with the tour (slice 8). |
| 8 | Built 20 December 2026. **Panel 9:** `Took` (`GET /took/<notice>`, `./forced-change-demo took`) says when each service was patched, by whom and after how many comparisons, and what the AI's work cost, with the figures against reuse shown as plainly as the rest: 19,162 tokens against about 5,340. Decisions now carry the day. `rewrite show [service]` prints the rewrite itself, or the lines it changed in a service, since a change that can be read ought to be. **The tour** (`scripts/tour.sh`) tells the nine panels from a fresh run; the reader approves each patched build, says which of two answers is right, and chooses a way out for labels (`--labels` for `--no-pause`). **The guide** has output captured from a fresh run. **The article** and both of those lead with decision 1: the change is an asset that can be read, corrected once and run again. Panel 9 therefore opens with the audit, and the tokens come after it. Found while driving the tour by hand: an approver's name with a space in it broke every command that records one; fixed. The series picture now has five demos. |
| After 8 | Reviewed 20 December 2026, from a fresh clone. **The hole is now in the code:** 1.4 checks a date's shape with a pattern that refers back to itself (the same mark between the numbers both times), and tries every way of splitting a long run of digits, which is how many real holes of this kind come about. `hole [service]` asks a build for a date 60 digits long in a program of its own, stopped after three seconds, so nothing that serves is touched; the tour tries it before the patch, after it, and at the end. **What a rewrite may not do is now tested** (`RewritingTest`): a program, an unknown rule, and deleting, renaming or creating a file are refused, and so is anything it asks OpenRewrite to download, which is new. The builds made with 1.4 have new hashes; the AI's recorded work is as it was. |
| Approving the rewrite | Built 20 December 2026, at the user's word, for regulated readers. `Rewrites` has a state between proved and used, *approved*, with the name and the day; a use is refused without it, and a later version needs its own. `rewrite approve` (`POST /rewrites/approve?by=`) gives it, the planner has it as a step (`approve-rewrite`), the tour stops for it in panels 3 and 6, and the audit names who approved each version. Nothing checks who the person is, or that they may approve. |

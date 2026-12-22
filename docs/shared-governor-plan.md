# One governor for every demo

**Status:** built, every slice (0 to 6), 22 December 2026. Every demo's governor approves and records through `:approval`.

## Intention

Every demo has a governor: something that looks at the evidence, proposes a move, waits for the right person to approve it, makes the change and records the decision. Only the pricing demo's lives in the framework (`:governor-core`). The other four wrote their own, in demo code, and none of them uses `:governor-core`. That means five ways of proposing, approving and recording, about 3,000 lines of demo code, and no shared rules for who may approve what.

The data pipeline demo is about to grow a lot (hybrid observation goes into it). It should grow on a governor the framework owns, so that what it shows is the framework working, and so that the other demos gain from what it adds.

The aim: the shared parts move into the framework, each demo keeps only what is its own (what it looks for and what its changes do), and every tour prints exactly what it prints today.

## What there is now

| Demo | Where | Lines | Proposes | Who approves | Records |
|---|---|---|---|---|---|
| Pricing | `:governor-core` (`RuleGovernor`, `Proposal`, `Decision`, `DecisionLog`) | framework | a table, or a catalogue change | anyone (`?by=`) | `decisions.jsonl` |
| Pipeline | `Governance` | 870 | publish, withdraw, sign off, correct, retire | every owning team, or anyone; an owner may withdraw an approval with a cause; publishing waits for the next night | `decisions.jsonl`, state read back by rounds |
| Agent | `Governor` | 599 | try, publish, stop, want, demand, permit | anyone, or a named owner (`--as`) | `decisions.jsonl` (its own `Lines`) |
| Capacity | `Proposals`, `Standing`, `Programs`, `Governor` | 1,046 | delete, move, buy; try or switch a program; asks questions | the data's owner, or whoever is in charge; approvals in advance; decline; the governor stops a trial | `decisions.jsonl`, `program-decisions.jsonl`, `standing.jsonl`, `proposed.jsonl` (its own `Lines`) |
| Forced change | `Governor`, `Trials`, `Patching`, `WaysOut` | 613 and more | take over, withdraw a rewrite, accept until a date | a named person | `decisions.jsonl` (written by hand) |

### What they share

- **A proposal:** an id, what kind of move, what it concerns (an address), why, the evidence it rests on, who must approve it, and what approving would change.
- **Approving:** by someone, sometimes as someone (an owner, in charge). Re-checked before anything changes, since the world may have moved on (pricing's table generation, pipeline's next night).
- **Saying no:** declining (capacity), withdrawing an approval with a cause (pipeline), the governor stopping a trial itself (capacity, agent).
- **A decision record:** when, who, as whom, which proposal, what changed, and the evidence. Appended to a log, never edited, and read back to know where each proposal stands.
- **Changes to a catalogue:** all five append to one.

### What differs, and should stay in the demos

- **What the governor looks for.** Pricing reads rules from `governor-rules.yaml`; the others decide in code. Those situations are each demo's own.
- **What a change does** beyond the catalogue: routing tables (pricing), moving what a location shows (pipeline), deleting or moving files (capacity), switching a build (forced change).
- **Time.** Pricing lives in real time; the pipeline and capacity demos live in simulated nights. Decisions need both: the real moment, and the day the demo is on.

### Small duplications found on the way

- `Lines<T>` (a JSON-lines file of records) is copied in the agent and capacity demos, 51 lines each. The forced change demo writes its lines by hand. The framework has eight logs of its own, each written separately.

## Decided

- **A new module, `:approval`** (21 December 2026). It holds proposals, approvers, decisions and their log, and depends on nothing but `:addressing` and the catalogue change. `:governor-core` builds on it for routing tables and rules, so a demo can use approvals without taking the inventory or tables.
- **One decision log per demo** (21 December 2026). Every kind of decision goes in it, each line saying its kind; capacity's two decision files become one. Longer term the log becomes a data store, possibly an event stream, so it is written to through one interface (append, read back) and nothing reads the file directly.
- **The pipeline demo moves first** (21 December 2026). It has the richest approvals and is the one about to grow, so the shared governor is shaped by it; it is also the largest, so its tour and guide are the check.

## Suggested

- **Approvers** are one of: anyone; a named person or role; every one of a list (each owner approving for what is theirs). Each approval says `by` and `as`.
- **A decision** carries `at` (the real moment) and, where the demo has one, `on` (its day), plus `by`, `as`, `how` (approved, declined, withdrawn, stopped, by hand, in advance), the proposal, its kind and subject, the evidence, and what changed.
- **Effects** are a sealed list: a catalogue change (the framework's `CatalogueChange`, already shared), and an effect each demo defines, which it carries out when the approval is re-checked.
- **Approvals in advance** (capacity's `Standing`) belong in the framework: one action on one kind of thing, void if its specification or owner changes.
- **Old records still read.** Each demo's existing `decisions.jsonl` must read as it does today, tested with a kept copy, since records from before a change are what broke the agent demo on 21 December.
- **The check is the tours.** Each slice ends with every affected tour printing what it printed before, and the guides' captured output unchanged.

## Slices

0. **One JSON-lines log.** A framework `JsonLines<T>`, in a small module of its own, `:records` (append, read all, skip nothing silently). The agent and capacity demos' `Lines` and the forced change demo's hand-written lines move onto it. Framework tests with a neutral example.
1. **Proposals, approvers and decisions** in `:approval`, with tests on a neutral example (a kitchen: who may change the menu). Pricing's `Proposal` and `Decision` are expressed in it, and its existing decision records still read.
2. **The pipeline demo moves over.** `Governance` keeps what it looks for and its moves; approving, withdrawing, waiting and the record come from the framework. Its tour and guide unchanged.
3. **The agent demo moves over**, including owners (`--as`).
4. **The capacity demo moves over**, including declining, approvals in advance, and the governor stopping a trial. Its two decision files become one.
5. **The forced change demo moves over.**
6. **Tidy:** CLAUDE.md and each demo's plan say where the governor now lives.

Each slice is one pull request.

## Shapes for slice 1 (draft, 21 December 2026)

Package `dev.amorphic.approval`, module `:approval` (on `:addressing` and `:records`). Words are the demos' own where they agree.

### How a demo uses it

The demo works out what it proposes, as it does today, and asks `Approvals` where each proposal stands. A person approves by id; `Approvals` finds the proposal among those proposed *now* (so the world is re-checked), checks the person may approve it, and records the approval. When every approval needed is in, the demo carries out the change and tells `Approvals` it was made. Where each proposal stands is always read back from the decision log, never held apart from it.

```java
List<Proposal> now = demo.proposals();                  // the demo's own looking
Answer a = approvals.approve(id, now, by, as);          // Refused, Waiting (who is left) or Complete
if (a instanceof Complete c) {
    List<String> changes = demo.carryOut(c.proposal()); // catalogue appends, moves, deletions...
    approvals.made(c.proposal(), "governor", changes);  // the decision that it was done
}
```

### Proposal

```java
record Proposal(String id, String kind, Address subject, String why, List<String> evidence,
        Approvers approvers, List<CatalogueChange> changes, JsonNode details, boolean closes) {}
```

- `kind` is the demo's word (`publish`, `delete`, `try`); the framework never switches on it.
- `subject` is what it is about: a recipe, a dataset, a location, a build.
- `changes` are the catalogue changes approving it makes. `CatalogueChange` moves here from `:governor-core`, which keeps using it.
- `details` is whatever else the demo shows or carries out (moves, items, a purchase), kept as JSON so the framework never needs the demo's types.
- `closes`: carrying it out ends every round on its subject (pipeline: publish, withdraw, fall back, retire).

### Approvers

```java
sealed interface Approvers {
    record Anyone() implements Approvers {}
    record Named(String name) implements Approvers {}             // a person or role: finance, in-charge
    record Every(List<Owner> owners) implements Approvers {}      // each owner, for what is theirs
    record Owner(String name, List<String> concerns) {}
}
```

An approval says `by` (who did it) and `as` (whom they answered for). For `Named` and `Every`, `as` must be the name; `by` is still recorded, so "you, for finance" reads as it does in the agent demo.

### Decision

```java
record Decision(String schema, Instant at, String on, String by, String as, String how,
        String proposal, String kind, Address subject, String why, List<String> evidence,
        List<String> changes, JsonNode details) {}
```

- `schema` is `pkg:schema/decision@1.0` on every line written from now on. A line without it was written before, and goes to the demo's own reader (below).
- `at` is the real moment; `on` is the demo's day (a night, a story day), or null where it has none.
- `how` is one of: `approved`, `withdrawn` (an approval taken back), `declined`, `made` (the change carried out), `stopped` (by the governor, a wait or a trial), `by-hand` (a change nobody proposed), `in-advance` (an approval given ahead, or taken back).
- `changes` say what was done, in words (`pkg:catalogue/published change 58`).
- `details` is the demo's own (the pricing table's generation; the room a deletion made).

### Decisions (the log)

```java
interface Decisions {
    void add(Decision d);
    List<Decision> all();
}
final class FileDecisions implements Decisions {
    FileDecisions(Path file, Function<JsonNode, Decision> older);   // older: the demo's reader for lines before 1.0
}
```

One per demo. Nothing reads the file except through this, so it can later be a store or an event stream.

### Approvals

```java
final class Approvals {
    Approvals(Decisions log, Clock clock, Supplier<String> day);

    Answer approve(String id, List<Proposal> now, String by, String as);
    Answer withdraw(String id, List<Proposal> now, String by, String why);
    Answer decline(String id, List<Proposal> now, String by, String why);
    Decision made(Proposal p, String by, List<String> changes, String why);
    Decision stopped(Proposal p, String why);                  // the governor itself; approvals so far become earlier
    Standing standing(Proposal p);

    sealed interface Answer {
        record Refused(String why) implements Answer {}
        record Waiting(Proposal proposal, List<String> left, Decision recorded) implements Answer {}
        record Complete(Proposal proposal, Decision recorded) implements Answer {}
    }
    record Standing(List<Given> given, List<String> left, List<Given> earlier, boolean declined) {}
    record Given(String by, String as, Instant at, String on) {}
}
```

- A **round** is the decisions about one proposal since a `closes` proposal on its subject was last made.
- `Standing` is read from the round: who has approved, who is left, and approvals given before a wait stopped (`earlier`), which must be given again. The pipeline's "publishes after the next night" is the demo's own: it waits on `Complete` and calls `made` or `stopped` after the night.
- Refused when: nothing is proposed as `id` now; `as` isn't an approver; that approver has already approved; nothing to withdraw.

### Pricing in slice 1

`:governor-core` depends on `:approval`. Its `DecisionLog` writes through `FileDecisions`, turning its own `Decision` into the shared one (`how`, `by`, `proposal`, `why`, `evidence`; generation, table, catalogue and deploy in `details`) and back, so `/decisions` and `./demo decisions` print exactly what they do now. Its lines from before read through its own reader. Its proposals keep their shape for now; they become shared ones when the governor's approval moves over, which waits for the other demos.

### Later, not in slice 1

- **Approvals in advance** (capacity's `Standing`): `InAdvance.give(kind, subject, by, as, needs)`, void when the subject's specification (`needs`) or owner changes. Built with the capacity demo, slice 4.

### Settled on the shapes (21 December 2026)

1. **`kind` is text for now.** In time a kind should be an address, so that kinds can be catalogued and looked up like everything else (a follow-up).
2. **`details` is JSON**, so the framework never needs a demo's types.
3. **A round ends only where the proposal says so.** In the pipeline demo, signing off a night's figures concerns the same recipe as publishing it, but must not wipe the owners' approvals to publish; only publishing, withdrawing, falling back and retiring end a round (`CLOSES` in `Governance`). `closes` on each proposal says that, so nothing more is needed.

## Out of scope

- Signing decisions, or chaining them by hash so an edit shows. It is the natural next step once every decision is in one shape (walking skeleton, future story 6).
- Authenticated identity: `by` is still whatever the caller says.
- Deny by default.

## Follow-ups

- **A proposal's kind as an address** (21 December 2026). Kinds are words for now; later each kind is an address, catalogued like any other entry.

- **Rules from a file** (21 December 2026, to follow this work). Each demo's situations, what its governor looks for, move to a rules file like the pricing demo's `governor-rules.yaml`. It changes what each demo says, so it is a step of its own once the governors are shared.
- **The decision log as a store or an event stream.** Once every demo writes through the one interface.
- **The pricing governor's proposals in the shared shape.** It writes its decisions through `:approval` (slice 1), and its proposals keep their own shape, which waited for the other demos. They have all moved, so it can follow.
- **One way of showing decisions.** Each demo still prints its own decisions in its own words. A shared `./demo decisions` could read any demo's log the same way.

## Progress

- **Slice 0, built 21 December 2026.** `:records` (`amorphic-systems/records`) has `JsonLines<T>`: opening reads every line, a line that can't be read stops it naming the file and the line, empty lines are passed over, dates are written as text, and the mapper finds its modules as the old copies did. It is a module of its own, not part of `:approval`, since most of what the demos keep this way (nights, measurements, reservations) is not decisions. The agent and capacity demos' `Lines` copies are gone; the forced change demo's `ways.jsonl`, `cases.jsonl` and `decisions.jsonl` are kept through it. Checked: the three tours print what they printed on `main` (the capacity tours differ only in measured times and memory, which vary each run), and a capacity and a forced change run on `main` and on the branch wrote every record file this slice touches byte for byte the same.
- **Slice 1, built 21 December 2026.** `:approval` (`amorphic-systems/approval`, on `:addressing` and `:records`) has `Proposal`, `Approvers`, `Decision`, `Decisions` with `FileDecisions`, and `Approvals`, as drafted, with these changes found while building:
  - approving, withdrawing and declining also take `as` and a `why` to record (the pipeline demo writes its own words);
  - `Answer` has a fourth case, `Declined`;
  - a decision records `closes` when it made a proposal that closes, since a round is read from the log alone;
  - `FileDecisions` reads its file afresh each time, because the pricing demo's app and governor service both write it; `JsonLines.append` writes a line without holding the file.

  `CatalogueChange` moved from `:governor-core` to `:approval`. The pricing governor's `DecisionLog` writes through `FileDecisions`: each decision in the shared shape (`made`, `approved` for one waiting on a redeploy, `by-hand`), with its own record kept whole in `details`, so it reads back exactly; its lines from before read as they did. `picture.py` reads either (`decision`). Tests: 14 in the kitchen (`ApprovalsTest`), the pricing log's round trip and old lines (`DecisionLogTest`), and the picture cut the same from shared lines. Checked: the full build, and the pricing tour, whose output differs from `main` only in traffic counts; every decision it wrote was in the shared shape, `./demo decisions` printed them as before, and the picture cut the run into the same 12 periods and 3 report cuts.
- **Slice 2, built 21 December 2026.** The pipeline demo's `Governance` keeps what it looks for, what its changes do, its own `Proposal`, `Decision` and `Owner` records and its wording; approving, withdrawing, the stopped wait, rounds and the record are `:approval`'s. Each decision is written as `pkg:schema/decision@1.0`: its kinds map to the shared ones (approval to approved, approval-withdrawn to withdrawn, wait-stopped to stopped, falling back to by-hand, the rest to made), an owner approves `as` themselves, and the names moved and what was rebuilt go in `details`; `own` turns each back into the demo's record, and `older` reads a line written before (an approval's kind comes from its proposal's id). Added to `:approval` for it: `Approvals.on(day)` (a decision made on a given night), evidence passed to `withdraw`, `made` and `stopped`, `byHand`, `round` made public, and `Decisions.inMemory()`. Checked: the pipeline demo's tests; a fixture of the tour's 28 decisions in the old shape reads exactly and takes new ones after (`DecisionsBeforeTest`); the tour on the branch printed what `main` printed, and served the same decisions, apart from times and hashes; and the branch's app over `main`'s records served the same decisions and proposals byte for byte, and `./demo decisions` printed the same.
- **Slice 3, built 21 December 2026.** The agent demo's `Governor` keeps what it looks for, what its moves do, its own `Proposal` and `Decision` records and its wording; who may approve and the record are `:approval`'s. One approval settles each of its proposals, so `:approval` gained `Approvals.carryOut`: it checks who may approve, makes the change and records one `made` decision, and records nothing if the change fails, so the proposal can be approved again. A permission is signed, not proposed, so it is `by-hand`, with the id the demo gives it in `details` (`called`). `Governor.own` turns each decision back into the demo's record, and `Governor.older` reads a line written before. Checked: the full build; a fixture of the tour's 14 decisions, as `main` wrote them, reads exactly and takes new ones after (`DecisionsBeforeTest`; it has no stopped trial, which `TrialTest` covers); the tour printed what `main` printed; and the branch's app over `main`'s records served the same decisions, candidates and wants byte for byte.
- **Slice 4, built 22 December 2026.** The capacity demo keeps what it looks for, what its changes do, its own records and its wording; the record is `:approval`'s, in one log, `decisions.jsonl` (`DecisionLog`). Each decision is in the shared shape with the demo's own record whole in `details`, so `/decisions`, `/programs/decisions` and `/standing` read back exactly: a room change approved, or made under an approval in advance, is `made`; an undo is `by-hand`; a program trial or switch is `made`, a declined one `declined`, and one the governor stops `stopped`. Added to `:approval`: `InAdvance` (an approval in advance is an `in-advance` decision, taken back by another; it holds while the subject's specification and whoever would approve it are the same, `Given.holds`), and `Approvals.carryingOut`, `decline` and `stopped` that keep a demo's record in `details`. Lines from before still read: room decisions in the same file, through `DecisionLog.older`, and `program-decisions.jsonl` and `standing.jsonl`, which are read and no longer written. Checked: the full build; a fixture of the memory tour's records as `main` wrote them reads exactly (`DecisionsBeforeTest`); all four tours (`tour`, `tour --quick no`, `tour memory`, `tour memory --leaner no`) printed what `main` printed, apart from the memory measured, which varies each run; and the branch's app over `main`'s records from both tours served the same decisions, programs, approvals in advance, proposals and questions, and printed the same `./demo decisions` and `forecast`, byte for byte.
- **Slice 5, built 22 December 2026.** The forced change demo keeps what it looks for, what its changes do, its own records and its wording; the record is `:approval`'s, in one log, `decisions.jsonl` (`DecisionLog`), each decision with the demo's own record whole in `details`. A build patched, or unchanged by a new rewrite, is `by-hand`; taking over is the governor's proposal `take-over-<service>`, `made` by whoever approves it; a catch `declined` it; a way out chosen (older, off, accept) is `by-hand`. Lines from before still read: the builds' decisions in the same file, through `DecisionLog.older`, and `ways.jsonl`, which is read and no longer written. What a rewrite went through (`Rewrites`) and a risk accepted (`Acceptances`) keep their own logs in `:builds`: they are the asset's own history, not the governor's. Checked: the full build; a fixture of the tour's records as `main` wrote them reads exactly (`DecisionsBeforeTest`); the tour with each of `--labels older`, `off` and `accept` printed what `main` printed, line for line; and the branch's app over `main`'s records served the same took, trials, today, ways, rewrites and services, and printed the same `took`, `today` and `audit`.
- **Slice 6, built 22 December 2026.** CLAUDE.md and each demo's plan say where its governor lives: what it looks for, what its moves do and its wording are the demo's own; approving and the decision log are `:approval`'s. Two follow-ups are added: the pricing governor's proposals in the shared shape, and one way of showing decisions.

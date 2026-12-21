# One governor for every demo

**Status:** draft, 21 December 2026. Nothing built.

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

## Out of scope

- Signing decisions, or chaining them by hash so an edit shows. It is the natural next step once every decision is in one shape (walking skeleton, future story 6).
- Authenticated identity: `by` is still whatever the caller says.
- Deny by default.

## Follow-ups

- **Rules from a file** (21 December 2026, to follow this work). Each demo's situations, what its governor looks for, move to a rules file like the pricing demo's `governor-rules.yaml`. It changes what each demo says, so it is a step of its own once the governors are shared.
- **The decision log as a store or an event stream.** Once every demo writes through the one interface.

## Progress

- **Slice 0, built 21 December 2026.** `:records` (`amorphic-systems/records`) has `JsonLines<T>`: opening reads every line, a line that can't be read stops it naming the file and the line, empty lines are passed over, dates are written as text, and the mapper finds its modules as the old copies did. It is a module of its own, not part of `:approval`, since most of what the demos keep this way (nights, measurements, reservations) is not decisions. The agent and capacity demos' `Lines` copies are gone; the forced change demo's `ways.jsonl`, `cases.jsonl` and `decisions.jsonl` are kept through it. Checked: the three tours print what they printed on `main` (the capacity tours differ only in measured times and memory, which vary each run), and a capacity and a forced change run on `main` and on the branch wrote every record file this slice touches byte for byte the same.

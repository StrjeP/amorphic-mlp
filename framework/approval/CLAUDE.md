# approval: the shared governor

What every demo's governor records through. The plan was `docs/history/shared-governor-plan.md`.

- `:approval` (`framework/approval`) is the shared governor: a demo works out its `Proposal`s (id, kind in its own words, subject address, why, evidence, `Approvers`: anyone, named, or every owner; `CatalogueChange`s, moved here; `details` as JSON; `closes`), and `Approvals` records approving (`by`, `as`), withdrawing, declining, `made` and `stopped`, answering `Refused`, `Waiting`, `Complete` or `Declined`, and reads where each proposal stands (`Standing`: given, left, earlier) from the log, by rounds that end when a closing proposal is made on the subject.
- Each `Decision` is `pkg:schema/decision@1.0` (`at`, the demo's day `on`, `by`, `as`, `how`: approved, withdrawn, declined, made, stopped, by-hand, in-advance); `FileDecisions` is one log per demo, reading lines from before through the demo's own reader.
- Tests are a kitchen.
- `Approvals.on(day)` records on a given day, `byHand` a change nobody proposed, and `Decisions.inMemory()` keeps a log for tests.
- `carryOut` is for a proposal that one approval settles: it checks, makes the change and records one `made` decision, or nothing if the change fails.

- `InAdvance` keeps approvals given ahead: one kind of change to one subject. In the capacity demo it goes on until taken back; in `:governor-core` it covers one move, and the governor ends it.

## Who uses it

- Every demo's governor now records through `:approval`; what each looks for, what its moves do and its wording stay in the demo.
- The pricing governor's proposals keep their own shape (a follow-up).

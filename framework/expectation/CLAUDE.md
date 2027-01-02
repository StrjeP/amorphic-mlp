# expectation: what must be true, and by when

Say **expectation** (met or not met), never "promise".

## Expectations

- Expectations and deliveries (data pipeline slice 6, decisions 8, 14, 24 and 25): `:expectation` (`framework/expectation`) has `Expectation` (quality: named conditions; `Deadline` with chase and give-up, each the first at or after the cycle's start; happy and unhappy `Action`s: deliver, promote, try-again, tell-owners, hold, withdraw, fall-back, hand-to-person; optional `Match` runs for a recipe on trial; optional `Fallback`, how long the recipe is held as the fallback once replaced: per cycle (`Cycles`: daily, weekly on Sundays, month-end, quarter-end) the clean runs in a row that let it go and a ceiling, `judge(runs)` -> each `Cycle` with its let-go day, `released(runs)`), read from an outcome's `expectation` aspect, and `Differs` (where a version is meant to differ from the one it replaces: description, columns, an optional rule `field = value` over input rows, rows signed off as `validated`; `classify(cycle, key, was, now, accounted)` sorts each differing row into expected, signed off, to sign off or unexplained), read from an outcome's `differs` aspect, and `judge(start, zone, arrival, now)` -> `Verdict` (waiting, chasing, met, breached), so absence is a state
  - tests are dinner.
- `try-again` always has a limit, `again: { times }`, and `unhappy(tried)` says what is called for after that many tries: trying again and telling the owners while tries are left, then the rest and a person. Only a template (spec 07) may say it: the schema of an outcome's `expectation` doesn't have it.

## Expectations that outlive a run

- `OpenExpectations` (pipeline demo, act 2) keeps expectations that outlive a run: append-only events (opened with its own terms, chased, told, arrived, given-up) in JSON lines, `pkg:expectation/<outcome>?id=<cycle>`, where each stands read from them at any moment (`standing`, `all`), `look(now)` recording what hasn't come once each, and one that others serve judged by them alone.
- A `Deadline`'s boundaries are a time of day (`At`) or a length of time after the start (`After`, `P1DT6H`).
- An expectation's `milestones` (name, how long before the start) are what we should be told by when: `told` moves it along and never meets it, and silence at one is chased.
- One may say `at-least`, how long they have to answer from being asked, so asking late chases nobody.
- `Asked` reads the `asked` aspect.
- An expectation's `may-leave` names the only columns that may go to somebody outside: nothing meets it without that fact, which `Expectation.leaving(dataset, columns)` checks.

## Judging AI answers

- Also the agent demo's gate (its decision 15): `EvalRun` (an instance's result on each case: right, wrong or unsteady, by slice) and `EvalGate` (`chance`, `none-lost` slices; `judge(published, candidate)` gives each slice's lost, gained and unsteady cases and whether it is held, a hold by chance only once the slice is complete; tests are greetings), read from the expectation's `evals` (an expectation with one may leave its deadline out)
  - `EvalRunLog` keeps runs as JSON lines. `latest()` is the last one of each instance over each set.
  - `EvalSet` is a set whose answers can be marked by comparing them, as a spec's test cases are (spec 05, section 54): `run` sends each once. If the instance can't be reached it throws, and there is no run.
- `Comparison` says how two answers of a schema are compared, read from the schema entry's `comparison` aspect (root definition `pkg:definition/schema@1.1`, schema `catalogue-comparison@1.0`): fields `exact`, and one `judged` `by` a pinned judge, asked of one answer at a time whether it is fit (same, different, both fit, lost, gained, neither fit, not judged), whose word counts only while its `Agreement` with a person meets the bar (`agree`, `catch` shares).
- An eval set is addressed (`pkg:evals/support-tickets@1.0`, in `tickets/eval.yaml`).
- Spec 06 (draft) is `docs/specs/06-eval-runs-and-the-gate.md`.

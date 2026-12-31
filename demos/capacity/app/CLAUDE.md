# The capacity demo

"Making room". `./capacity-demo` at the top runs `demos/capacity/run/demo`. Paths are from the top of the repository unless they plainly are not.

## Its documents, and the app

- Capacity demo, "Making room" (`docs/history/capacity-demo-plan.md`, slices 0 to 9 built, so finished; `./capacity-demo tour memory`, `scripts/tour-memory.sh`, tells act 2, and the bigger program is only in the guide and the deep dive; `./capacity-demo tour` and `./capacity-demo tour ask` tell act 1, each from a fresh run, and the second follows the reader's answer about `exports-old`, `--quick yes|no`; `demos/capacity/docs/guide.md` walks both by hand with captured output; keep them in step with the commands and their wording; `demos/capacity/README.md` is the newcomer's short page, `docs/details.md` the reference): `:capacity-app` (`demos/capacity/app/`, package `dev.amorphic.capacity`, port 8400, no Docker) and `demos/capacity/run/`.
- A nightly sales report on a disk that slowly fills; the governor forecasts the shortage and will make room by what each kind of data's `retention` says (keep and add storage, move, delete, ask; the plan's decision 3).
- `Disk` (a folder of 40 MB, the size `pkg:location/disk`'s `storage` aspect says, that refuses a write that doesn't fit; room is counted from the files), `Shops` (orders made up as each night runs, the same every time; twelve more shops from 2027-01-25), `OldExports` (`exports-old`, 4.8 MB that nobody has described, on purpose: don't explain it in the demo's output), `Steps` (land, gather, remove-duplicates, add-regions, sum: three working copies a night; also the composer's router) and `Nights` (one after another from 2026-10-01 to 2027-09-30, each judged by the outcome's expectation; `nights.jsonl`, `deliveries.jsonl`).
- `Disk` keeps its count in memory and recounts from the files each night.
- `Parts` is the router both `Steps` and `MoveSteps` extend.
- `POST /nights[?until=]`, `GET /nights`, `GET /disk`, `GET /data`, `GET /forecast`; `./capacity-demo run`, `until <night>`, `disk`, `data`, `forecast`, `up`, `down`.
- The memory tour runs night by night until `try-leaner-program` is proposed: the memory is measured, so that falls on 8 or 9 March. Don't expect an exact date there.
- The later tours begin with `christmas_approved` (`tour-lib.sh`), which reserves 10 November as the first story does, and releases it once the others are deleted, as the guide does: a night somebody reserved is never deleted by catching up.
- `./capacity-demo approve <id> [--as <owner>]`, `reserve`/`release <data> <night>`, `read <data> <night>`, `decisions`.
- Left alone it first warns after 2026-12-03 and fails on the night of 2026-12-24.
- The sizes in the plan rest on `Shops` and `Steps`: changing what they write changes the story's dates.
- What the commands print has names, not addresses: `plain` and `day`, in `JQ_WORDS` in `demo`, turn one into the other. The JSON and the records keep addresses.

## The short tours

- Three short stories: "Full by Christmas" (`./capacity-demo tour`, `tour-christmas.sh`), "Ask before you buy" (`tour ask`) and "A leaner program" (`tour memory`). Each says what happens; the reasons go in `docs/deep-dive.md`. The page tells each in a few lines, and `docs/stories.md` in full. Run `tour ask` with each answer after changing it.
- `run/scripts/tour-lib.sh` is what they share. `expect` stops a tour when the app's numbers aren't what the next line is about to say.
- The memory tour's figures vary by a few tenths of a megabyte from run to run, since a real program is measured.

## Seeing it coming

- After each night `Governor.after` measures the disk (`pkg:location/disk`, `bytes-used`) into `measurements.jsonl` and keeps what it says in `outlooks.jsonl` (too soon, fine, filling, full; the first night that won't fit and the outcomes that stops), by `demos/capacity/run/governor-rules.yaml`; the line is `:measure`'s `Forecast` (`framework/measure`: `Measurement`, `MeasurementLog`; tests are a water butt).
- `Governor.roomMade` takes the room off earlier measurements so the line still shows what nights add.

## What each kind of data allows

- A folder on the disk is a kind of data, `pkg:dataset/<folder>`, and what is directly in it are its items, named by night; `Holdings` sorts each kind's items into stay, move, delete or ask by its entry's `retention` (`Retention` in `:delivery`: `keep`, `quick`, periods such as `P7Y` or `always`, and `rebuild.from`; the root's `DATASET` sort and `pkg:definition/dataset@1.0`).
- It only says what is allowed.
- `Uses` finds what still uses an item (an outcome's `reads` aspect, `Reads` in `:delivery`, root `pkg:definition/outcome@1.5`; a location showing it; kept data that would be made again from it; a person's reservation), and a kind no outcome says it reads is never proposed.
- Anything new that reads stored data must be declared in `reads` (a test checks the report's runs).
- Items whose names aren't nights count from `first-seen.jsonl` (`Holdings.since`).
- A location's `storage` aspect (`Storage` in `:delivery`, root `pkg:definition/location@1.2`) holds size, delay, price and `step` (how much more can be had at a time).

## Deleting, moving, asking and buying

- `Deletions` proposes `delete-<dataset>-to-<night>` only when the governor speaks up, what it covers fixed when first made (`proposed.jsonl`: it may shrink, never grow); the owner approves (`POST /proposals/{id}/approve?by=&as=`); each item leaves a line in `deleted.jsonl` before it goes; `decisions.jsonl` holds room promised against made, and every other decision too.
- Slice 4 moves data: `Store` finds an item by name on the disk or on `pkg:location/slower-storage` (`records/slower-storage`, 0.2 s a file; `places.jsonl`), so read data through it, never through `Disk`
  - `MoveSteps` are four catalogued steps ordered by the planner from their contracts (`Moves.recipe`, run once an item by the composer; each can be run again)
  - `Proposals` gives one proposal at a time (delete first, then `move-<dataset>-to-<night>`, approved `as` `in-charge`) and records decisions
  - `POST /proposals/{id}/undo`, `./capacity-demo undo <move>`.
- Approvals in advance: `Standing` (kept through `InAdvance` in the one decision log, `GET /standing`, `DELETE /standing/{id}`, `POST /proposals/{id}/approve?always=true`; `./capacity-demo approve <id> --always`, `ask-again delete-working-copies`), one action on one kind of data, void if its `retention` or owner changes
  - `Nights` runs `Proposals.afterNight` after each measurement
  - its `fullOnIf` (counting them in) is the date shown to people, while `Governor`'s plain line decides when to act.
- Slice 5 asks, then buys: `Ahead` walks a year ahead with all the specifications allow (`tight()`: less than `keep-free` percent within 21 nights; `needed()`), and `Proposals` then asks about a kind nobody described (`GET /questions`, `POST /questions/{dataset}/answer`, `./capacity-demo answer exports-old`) and proposes `buy-disk-of-<n>-mb` (never `--always`).
- Both are written to the run's own copy of the catalogue (`records/catalogue.yaml`, writer `governor`), so change `demos/capacity/run/catalogue.yaml` only before a run starts.
- The capacity demo is on it (slice 4): one log, `decisions.jsonl`, through `DecisionLog` (room, program and in-advance decisions, each with the demo's own record whole in `details`; `program-decisions.jsonl` and `standing.jsonl` from before are read, never written)
  - `InAdvance` in `:approval` keeps approvals in advance (`in-advance` decisions; `holds` while the specification and whoever would approve are the same), and `Approvals.carryingOut`, `decline` and `stopped` can keep a demo's record in `details`.

## Act 2: memory

- Slice 7 starts act 2, memory: `./capacity-demo start customer-spend` makes the outcome `customer-spend@1.0` visible to everyone (private until then, `Nights.started`, so act 1's output must not change), and each night's `Night.customers` holds how it went.
- Its step runs `Job`, which starts `:capacity-job` (plain Java, a program of its own, never a dependency; its jar is `capacity.job`) with `-Xmx` from `pkg:location/customer-spend-program`'s `memory` aspect (added by the demo's catalogue, `pkg:definition/location@1.3`).
- `Memory` measures (`bytes-held`), forecasts by the same `Rules` as the disk, and names the night less than a tenth is free, never the night it fails (`GET /memory`, `./capacity-demo memory`).
- It also works out `most`, what the program would hold once all 90 nights are as busy as the last week, and doesn't warn where that leaves a tenth free.
- Slice 8, `Programs`: each way out is a version of the outcome (1.1 leaner, `CustomerSpendByRow`; 1.2 bigger, `customer-spend-program-large`, its limit written on approval), private, then stage shadow on trial (the composer runs it beside, `Night.customers.trial`), then everyone's.
- Proposals `try-`/`switch-to-` `leaner-program`/`bigger-program`, one at a time, approved or declined (`/programs`, `program-trials.jsonl`; decisions in the one log); a trial that goes wrong is stopped by the governor.
- Both programs write `customer-spend/<night>/<hash12>.csv`, so the same report is the same file.
- Memory is measured per version of the outcome.

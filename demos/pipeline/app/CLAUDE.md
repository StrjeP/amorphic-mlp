# The data pipeline demo

Six stories, each adding an idea or two to the one before: "One check too many" (`./demo tour simple`), "Four teams" (`./demo tour`), "A change on purpose" (`./demo tour refunds`), "An order in danger" (`./demo tour order`), "Sent out, and checked on return" (`./demo tour accountant`) and "One late file" (act 3, `./demo tour network`). The article "Reshaping the pipeline" and `guide.md` cover the second and third; the article and guide "Work you don't run" (act 2) cover the fourth and fifth. The page tells each story in about 100 words, `docs/stories.md` tells them in full, and `docs/deep-dive.md` has the reasons: keep the three in step. `./demo` here is `demos/pipeline/run/demo`, the same as `./pipeline-demo` at the top. Paths are from the top of the repository unless they plainly are not.

## Its documents, and the app

- Data pipeline demo (`docs/history/data-pipeline-demo-plan.md`, slices 0 to 10 built): `./demo tour` (`demos/pipeline/run/scripts/tour.sh`) and `./demo tour refunds` (`tour-refunds.sh`) tell it from the reader's side, each from a fresh run, and `demos/pipeline/docs/guide.md` walks all of it by hand with output captured from a fresh clone
  - `tour.sh` is short on purpose. It says what happens; the reasons and terms go in `docs/deep-dive.md`. It leaves out the till fault (2026-12-11) and the late night (2026-12-13), which the guide has.
  - keep both in step with the demo's commands and output.
- `demos/pipeline/README.md` is the short page for a newcomer, for all three acts (under five minutes to read: keep it so), and `demos/pipeline/docs/details.md` is the reference, where new detail goes.
- `:pipeline-app` (`demos/pipeline/app/`, package `dev.amorphic.pipeline`) and `demos/pipeline/run/` (`catalogue.yaml`, `schemas/`, `data/` from `scripts/make-sample-data.py`, `demo`).
- Four teams' steps run in one app as local capabilities (`steps/TeamSteps`, also the router); each is sent a dataset by reference (`data/DatasetStore`) and replies with one plus its `work` (passes, copies).
- `NightlyRuns` runs `pkg:outcome/daily-sales-report@1.*` from the demo's catalogue and appends each run to `.run/records/runs.jsonl`; owners come from an `owner` aspect the demo's catalogue adds itself.
- `./demo run [night]` (port 8200, no Docker) says "8 passes, 3 copies".

## The simple pipeline

- "One check too many" (`./demo tour simple`, `run/scripts/tour-simple.sh`) introduces the demo: two teams, three steps, one of which adds nothing. Keep it small. A new idea belongs in a later story, which can build on this one.
- It is the same app on other files: `./demo up simple` sets `pipeline.catalogue` and `pipeline.data` to `run/simple/`. It makes the same outcome, `daily-sales-report`, so planning, shadow and approvals need nothing special. Only `steps/SumByShop` is its own.
- Its orders (`make-sample-data.py --simple`, nights 2026-11-02 to 10) have none sent twice, because no team there takes repeats out. Don't point it at the full pipeline's `data/`: the repeats would be counted twice.
- `SimplePipelineTest` covers it.

## The short tours of act 2

- `run/scripts/tour-order.sh` tells the wholesaler's part. It follows the reader's choice, so run it with `--rest elsewhere` and `--rest new-date` after changing it. The other outsiders are still at work in the same run (Quillmark's late list, for one), and the tour doesn't mention them.
- `run/scripts/tour-accountant.sh` tells the accountant's part. It runs the order quietly first, because the one missing book is what makes the figures wrong.
- They replaced one long tour of eight panels (`tour partners`, removed 2026-12-23). The late list, the withdrawn book, the popularity site and "without the wholesaler" are only in `guide-work-you-dont-run.md`, so run those steps by hand after changing them.

## What the commands print

- For somebody who has never seen the demo. The code, the JSON and the records keep their own words (`breached`, `staged`, `wait-stopped`, `differs`, a cycle let go) and addresses; what is printed says it plainly ("NOT MET", "copy kept in", "didn't go ahead with"). `demos/pipeline/docs/details.md` has the list of both.
- Addresses become names in `demos/pipeline/run/scripts/names.sh` (`plain_names`, and `published_names` for a list of what was published). What each kind of proposal and decision is called is in `WORDS`, near the top of `demo`: add a new kind there.
- The governor's sentences come from `Governance`, how two reports compare from `Deliveries.match`, and why a check adds nothing from `Explanation`. They are recorded, so older records keep the older wording.
- `scripts/tour-refunds.sh` reads one line of the governor's evidence with a pattern (the figure a person checks): change both together. The tours otherwise use the numbers in the app's JSON, and stop (`expect`) if they aren't what the next line is about to say.

## Contracts, costs and the plan (slices 1 to 4)

- Slice 1: every team step has a contract (catalogue changes 24 to 31), `problems.yaml` says what the report starts from, and `Explanation` (`GET /explain`, `./demo explain`) replays the published recipe and names the four checks that add nothing, with the team and step that first made each fact true.
- Slice 2: each version has a `cost` (passes, copies; the demo's catalogue adds the aspect, changes 32 to 41), `Planning` (`GET /plan`, `./demo plan`) plans the report weighed by passes then copies (intake, dedupe, join, sum: 4 and 3 against 8 and 3), runs record each step's catalogued cost, and `Evidence` (`GET /evidence`, `./demo evidence`) shows what runs did beside it and the plan.
- Slice 3: Enrichment picks the customer list (`enrichment-pick-customers`, cost 0) and join 2.0 takes it as an input (1.0 withdrawn), the teams' recipe is 1.1 (9 steps, still 8 passes and 3 copies; changes 42 to 46), the plan shows as a graph, and `POST /plan/runs` (`./demo run-plan`) runs the plan's recipe (outcome 1.2, private to the planner) with the two branches side by side
  - runs record their `waves`.
- Slice 4: dedupe, join 2.0 and the sum carry a `fusion` aspect (changes 47 to 51), every step is in-process, so the plan is Intake's step, then one bundle: 2 passes and 1 copy; the steps implement `Fusible` (`steps/InPass`, `Row`), runs record `bundles` (catalogued against `Bundle.cost`), and `./demo plan`/`run-plan` show the pass (`RUN_DIR` moves the demo's run folder).

## What a run checks and delivers (slices 5 and 6)

- Slice 5: each team step checks at run time what it ensures and reports it (`OrderChecks.Measured`, facts measured inside a pass name `pass:<team>/<night>/orders`), runs record `quality`, `./demo run` shows what the report carries, and `2026-12-11` (`make-sample-data.py --till-fault`) stops at Intake's check with the failing fact.
- Slice 6: the report lands at `pkg:location/sales-report` (catalogue changes 52 and 53: the location, and outcome 1.1's `delivers` and `expectation`)
  - the sum writes `reports/daily-sales/<night>/<hash12>.csv`
  - `Deliveries` gives each delivered report an id and hash in `.run/records/deliveries.jsonl` and judges each night (`GET /deliveries?at=`)
  - the workshop (`.run/records/workshop.yaml`, `pkg:catalogue/pipeline-workshop`) takes the planner's recipe (`POST /plan/workshop`), `./demo shadow` widens it to shadow by hand with an expectation adding `match: { runs: 7 }`, and the composer runs it beside the published one, delivering to shadow
  - nights are simulated (each run starts at 02:00 the morning after)
  - `./demo week` (2026-12-04 to 10, 7 of 7 matched) and `./demo night 2026-12-12 --shadow-late` (chasing at 06:30, breached at 07:15, live untouched).

## Publishing, falling back and retiring (slices 7 and 8)

- Slice 7: the published catalogue is a `FileCatalogue` over a copy in the run's records (`catalogue.yaml` and `schemas/`, writers `governor`)
  - `Governance` (in the demo for now) proposes from the deliveries view: `publish-<v>` when the trial met its expectation the nights it needs (changes: the recipe published, the old one to stage shadow as the fallback; moves: live shows the trial's latest report, shadow the old one, appended to the delivery log, nothing rebuilt), `withdraw-<v>` when the trial's own report was wrong (lifecycle withdrawn in every catalogue holding it; a late night only holds)
  - `fallBack` is the reverse, no proposal, back on trial with its trial expectation
  - decisions go to `.run/records/decisions.jsonl` (`GET /inventory`, `/proposals`, `POST /proposals/{id}/approve?by=`, `/fallback`, `GET /decisions`; `./demo inventory`, `propose`, `approve`, `fallback`, `decisions`, `night --fault-in-pass`, which makes the fused pass lose its last order).
- The composer runs an older recipe at stage shadow beside the one serving (`Recipes.heldBeside`), so the teams' recipe stays compared as the fallback.
- Its approvals, rounds and decision record are the shared governor's (`:approval`, `docs/history/shared-governor-plan.md` slice 2; decisions in `pkg:schema/decision@1.0`, lines from before read by `Governance.older`).
- Slice 8: publishing waits for every team owning a step of the recipe it replaces (`Governance.Owner`, from the steps' capability owners), each `approval` recorded with the evidence it saw (the quality facts on the last matching night)
  - once all are in, it waits for the next night's run and the governor publishes after it (`afterNight`, from `NightlyRuns.governed`) if that night met its expectation, else records `wait-stopped` and the approvals count as earlier (approve again)
  - `withdraw-approval` with a cause stops the wait.
- The state of each proposal is read back from the decisions log (a round ends at a publish, withdraw, fall-back or retire of its subject).
- The replaced recipe is held as the fallback per cycle, from its expectation's `fallback` (catalogue change 54: 7 nights, 2 Sundays, 1 month end, 1 quarter end, shortened for the demo)
  - `FallbackGate` (the composer's `Recipes`) runs it only on nights a cycle still needs (`holdsFallback`)
  - once every cycle is let go, `retire-<v>` goes to its owners (lifecycle withdrawn, "Retired: ..."), then `retire-staging-<team>` to the owner of each staging location (`pkg:location/staging-*`, changes 55 to 57) no recipe still running stages in (`Deliveries.staging`: an unbundled step of the serving or shadow recipe whose capability steps copies).
- A withdrawal is approved by anyone.
- `./demo approve <id> [--as <owner>]` (no `--as`: each owner in turn), `withdraw-approval <id> --as <owner> [why]`, `nights <from> <to>`, `decisions --short`; `night` prints the governor's decisions after the run, `inventory` the fallback per cycle and the staging.
- Nights run to 2026-12-31.
- The pipeline demo's `Governance` is on it (slice 2): its own records and wording, the shared log underneath (`own`, `older`).

## A report that is meant to differ (slice 9)

- Slice 9: from 2027 the order files carry a `refund` column (`make-sample-data.py --till-yes` before a night: one shop writes `yes`; nights 2027-01-04 to 14, 2027-01-12 the old till) and the sum counts refunds as sales; `reporting-sum-by-region@1.1` subtracts them (listed after 1.0 in `TeamSteps`, so only a recipe asking for it exactly gets it).
- `Fixes` (`POST /fixes/refunds`, `./demo fix`; both catalogues take `reporting` as a writer) publishes it and adds the report's next minor to the workshop: the serving recipe with its sum at `@1.1`, shadow, `differs` (sales, `refund = true`) and an expectation with `match: { runs: 3 }`.
- `Deliveries.match` classifies when the newer recipe has `differs`, the rule's account read from Intake's staged orders and the customers' regions (each refund moves its region's sales by twice its amount); a night with rows to sign off is `held`, one with unexplained rows breached.
- `Governance` proposes `sign-off-<v>-<night>` (to the location's owner: appends `differs.validated` where the recipe is) and, once a recipe with `differs` serves, `correct-<from>-to-<to>` (moves each earlier night's live name to its shadow report from that recipe, nothing rebuilt); both add the nights' differing rows to `records/regressions.jsonl` (`GET /regressions`, each row once).
- An approval records who answered (`by`) and, where that isn't the owner, for whom (`as`): `POST /proposals/{id}/approve?by=&as=`. `./demo approve` sends both when `DEMO_APPROVER` is set, which `--no-pause` tours do.
- `NightlyRuns.replay(night)` (`POST /replays`, `./demo replay <from> <to>`) runs the serving recipe for a past night into shadow, no fallback.
- `./demo month` runs December's story quietly (every proposal approved), `./demo regressions`.

## Act 2: work you don't run

- Pipeline demo, act 2, "Work you don't run" (`docs/history/pipeline-partners-plan.md`, slices 0 to 8 built, so finished; `./demo tour order` and `./demo tour accountant` tell the middle of it after running act 1 quietly; `demos/pipeline/docs/guide-work-you-dont-run.md` walks it by hand from a fresh run with captured output: keep both in step with the commands and output): the shops sell books, and outcomes come to rest on outsiders (suppliers, a wholesaler, an accountant, a popularity site), each followed as an open expectation (slice 1 on).
- Say **expectation** (met or not met), never "promise" (`docs/terminology.md` §8).
- Act 1's tour, guide and printed catalogue change numbers must not change, so act 2's entries live in `demos/pipeline/run/books.yaml` and are appended to the run's catalogue by `./demo books` (`Books.start`, `POST /books`, writer `stock`).
- From 2027-02-01 the order files carry `item` and `quantity` (`make-sample-data.py --february`, which also writes `data/books.csv` and `data/shelves.csv`).
- `Books` runs `pkg:outcome/sales-by-book@1.*` after each night's report (`NightlyRuns.then`), from the orders Intake staged, by a recipe the planner makes from `problems.yaml` (dedupe, then `steps/SumByBook`, one pass); it never holds the report up, keeps `records/books.jsonl`, and delivers to `pkg:location/sales-by-book` in the same delivery log (`Deliveries.view` reads only the report's).
- `Shelves` (`GET /shelves`, `./demo shelves [shop] [night]`) works out what is left from the count and those deliveries, stores nothing, and names nights it is missing.
- `BK-017` is made to run low by 2027-02-05.

## Act 2: suppliers and expectations

- Slice 1: `./demo books` also publishes `demos/pipeline/run/suppliers.yaml` (outcomes with an `asked` aspect and no recipe: the two suppliers' weekly lists, serving `pkg:outcome/book-list@1.0`).
- `Expectations` has a morning (06:00) for each day up to the one after the night just run (`mornings.jsonl`, never skipping any): it opens what is expected, lets the outsiders have their morning, checks and takes in what came (`BookList.check`; refused lists are sent back), and notices and chases what didn't.
- `./demo expectations [day]`, `book-list [day]` (`GET /expectations`, `/book-list`).
- `:pipeline-outsiders` (plain Java, a program of its own, never a dependency; its jar is `pipeline.outsiders`) plays every outsider from `demos/pipeline/run/outsiders/`, which the app never reads; they share only `.run/records/post/<who>/to` and `from`, and a file's modified time is when it came.
- Quillmark's list for 2027-02-08 comes only two days after a chase.

## Act 2: orders

- Slice 2: `Orders` proposes `order-<item>-<n>` (`GET /proposals`, merged with `Governance`'s; approved through `Expectations.approve`) by the `ordering` rules in `wholesaler.yaml`; the `made` decision holds the whole order in `details.order` and is the only record of it, and `send` opens its expectations and posts it from there each morning, safely again.
- The wholesaler (`Wholesaler` in the outsiders' program) says confirmed and sent (`told`, their word) and sends the box, a line a copy; `Orders.count` counts it, delivers to `pkg:location/goods-in` (cycle: the order's number), and that meets `pkg:outcome/purchase-order@1.0`, which serves `shelves-stocked@1.0`.
- `Shelves` adds what was counted in from the day it came.
- Slice 3: the wholesaler confirms 160 of the 240 (`answers.csv`), and `OpenExpectations` says the expectation is in danger (`told`'s `doubt`, the last word standing, no state of its own)
  - `Orders.choices` proposes `new-date-<order>` and `buy-elsewhere-<order>` (`pkg:outcome/quick-order@1.0`, the other wholesaler), and the `made` decision holds the whole `Split` in `details.split`, done from there by `send` like an order: `OpenExpectations.revise` (what it was, why, who agreed; nothing over is revised) and a second order whose opening says which it is `from`, both serving one expectation.
- `Orders.made()` is every order as split since; the rest from the same wholesaler is `<order>-rest`.
- Any message that covers part of an order must keep its doubt.

## Act 2: the accountant and the popularity site

- Slice 4: `Vat` (`accountant.yaml`; `GET /vat`, `./demo vat`) sends a finished month's sales by shop and kind and its purchases (`Orders.received`: invoiced beside counted) to the accountant, kept as sent at `pkg:location/to-the-accountant`, and `Vat.check` holds what comes back to those totals and its own sums (`complete`, `as-sent`, `adds-up`)
  - a wrong one is sent back with the line, a right one published to `pkg:location/vat-figures` with who stands behind each figure.
- The app never works out VAT and knows no rate (they are on the accountant's desk, `Accountant` in the outsiders' program).
- `Expectations.mornings` (`POST /mornings?until=`, `./demo mornings <day>`) goes on past the last night, never past a night the shops have files for; suppliers' lists end at 2027-03-15.
- Slice 5: `Popularity` (`popularity.yaml`; `GET /popularity`, `POST /popularity?by=`, `./demo popularity [agree]`) is a new reader of what is kept: `KeptSales.held` turns the delivery log's sales by book into a clause (only the conditions true of every night), `Problems.Spec.with` hands it to the planner, and the plan is one step (`steps/PopularTitles`, no passes over the orders).
- Nothing leaves until a person agrees (a `by-hand` decision, `share`); then each month goes on the first morning after it, to `pkg:location/to-the-popularity-site` and the post to Wellthumbed, checked at the door by the expectation's `may-leave` and `naming` (no value is a shop or a customer).
- Only shops under `shops.agreed` count (not York; read at each send, and kept with the month).
- A month not sent by the 3rd is told to the site as late, and goes once it can.

## Act 2: the present, and progress

- Slice 6: `Present` (`GET /now`) makes a graph of the present from the records each time (NetworkX's node-link form; an edge is "rests on", with `gone`: `breaks`, `goes-on` with a `note`, or `done`), from the catalogue's `asked`, each outcome's `rests` aspect and `uses.yaml` (what each is called), the open expectations, the shelves and the month's sales.
- `./demo touches <name>` and `./demo without <name>` ask it through `framework/present` (Python, uv, NetworkX; knows nothing of books, tests are the birthday party, run in CI; `uv run pytest` there; no Java depends on it).
- `BK-040` runs low by 2027-02-18 (`ENOUGH` in `make-sample-data.py`) and Quillmark withdraws it on the 22nd: `Orders` proposes `cancel-<order>` until it is told `sent`; the `made` decision holds it in `details.cancel`, and `send` tells the wholesaler and calls the expectation off (`OpenExpectations.callOff`, state `CALLED_OFF`: neither met nor broken, no longer counted in what it serves).
- Slice 8: two sets of states, both worked out from the events and never stored: the work's (`Work` in `:expectation`: new, started, running, complete, success or failed; only states seen are in `reached`; complete is their word or an arrival, success our check) and the expectation's (`Expectation.State`, with `IN_DANGER`: waiting but doubted by the last word).
- A milestone's `done: true` means that being told of it is complete.
- `./demo progress [day|name]` (`/expectations`, `/expectations/stories?named=`, printed by `scripts/progress.py`, tests in `scripts/test_progress.py`, run in CI).

## Act 3: one late file

- Pipeline demo, act 3, "One late file" (`docs/history/pipeline-network-plan.md`, slices 0 to 4 built, so finished; `./demo tour network`, `scripts/tour-network.sh`, tells it in four short steps from a fresh run, without the full table or the day-by-day chart, and `demos/pipeline/docs/guide-one-late-file.md` walks it by hand with captured output: keep both in step with the commands and output): pipelines that rest on each other, with "in danger" passed from one to the next.
- `./demo shops` (`Shops.start`, `POST /shops`, needs the books started) publishes `demos/pipeline/run/shops.yaml` (`shops-files@1.0`, served by a `file-from-<shop>@1.0` asked of each shop) and adds `hold` to the serving report's expectation; until it is run nothing is owed, so acts 1 and 2 print what they did.
- Then `NightlyRuns.waitingFor` opens each night's files as it is run (`Shops.expect`), and Intake (`LandOrders`) finds `every-shop`, holding the night while one is missing.
- `./demo night <night> --without <shop>` forces it (`DatasetStore.withhold`; late files are landed beside the rest with `land`).
- The shop is chased and sends it some days after (`outsiders/the-shops/late-files.csv`: Leeds 2, York 3, and both say when the next day); that morning `Expectations` takes it in, runs the held night (`Shops.ready`), dated by when its last file came (`NightlyRuns.starts`), and lets the month's VAT totals and popularity report go.
- A night whose files all came in time isn't shown once past (`Shops.uneventful`).
- Slice 1: an outcome's `rests` aspect (`Rests` in `:expectation`, root `pkg:definition/outcome@1.8`: which others, `cycles` same or each-day, `needs`, `goes-on`) says what it rests on
  - `Links` reads them (falling back to the demo's files for outcomes published before), for `Present` and for `Network` (`GET /network`, `./demo network [day]`, printed by `scripts/network.py`), which works out the network for the latest night and its month.
- A new outcome says its own `rests` in the file it is published from; `uses.yaml` keeps names, and the shelves.
- Slice 2: what is late travels as a `Delay` (`:expectation`: where it started, the last word, until when); `Rests.heldUp` absorbs it if there is time, or `passedOn` adds what this one needs.
- `OpenExpectations.willCome` records a word of when (good until it is past), `delay` says how long one may be waited for, and `restingOn` is how `Network.held` puts one in danger from what it rests on: worked out each time, with only `in-danger` (and its `cause`) and `cleared` recorded, once each.
- Slice 3: `./demo picture [from] [to]` (`scripts/network_picture.py`, tests beside it) asks `/network?day=` for each morning and writes `.run/network.html`, a picture for each morning that something changed (no days: the latest trouble); it only draws what the app says.

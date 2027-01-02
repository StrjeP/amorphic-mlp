# The pricing demo

"Moving the work". `./demo` here is `demos/pricing/run/demo`, the same as `./pricing-demo` at the top. The app's code is described in `demos/pricing/app/CLAUDE.md`. Paths are from the top of the repository unless they plainly are not.

- `README.md` and `docs/`: what a person reads. `run/`: what a run uses, and where `./demo` is. `app/`: the app that needs prices. `services/python` and `services/java`: the two pricing services.
- The git tags `pricing-calc-java/v1.0` and `v1.1` are older than this layout. `./demo` takes the core from its old place in the tag (`pricing-calc-java/pricing-calc-core`) and puts it in the new one before building.

## Its documents

- The demo's scope and its step table are in `docs/history/amorphic-mlp-plan.md`. Each of that plan's "repositories" is a top-level directory here.
- `demos/pricing/README.md` is the pricing demo's short page, for a newcomer (under five minutes to read: keep it so), and `demos/pricing/docs/details.md` is the reference, with the walkthrough and real captured output: new detail goes there.
- `demos/pricing/docs/guide.md` is the step-by-step guide for newcomers, with output captured from a fresh clone; keep it in step with `./demo` when commands or output change.

## What the commands print

- For somebody who has never seen the demo: who answers and what is compared, in words ("Java 1.1 as a service", "inside the app"). `scripts/names.sh` (`plain_names`) turns addresses into those names, for `demo` and `scripts/gate.sh`; add a name there, not in a command.
- Addresses stay where they are the point: address tables and their diffs, all JSON (`quote`, `report`, `evidence`, `inventory --json`) and the records.
- The number of the live table is `generation` in JSON and in the code, and "address table N" in what is printed.
- The governor's sentences come from `RuleGovernor`, the inventory's from `ObservedInventory`. The tour shows the governor's evidence up to ", comparing", says "totals matched" for a recipe, and leaves the reason to `./demo decisions`.

## How the spec gets better

- `./demo want java`, `answer` and `release` are what people do in the story, apart from approving. Each is recorded with `DEMO_APPROVER`. What they add to the catalogue is in `run/changes/`; `before_step` and `after_step` do the same for a step brought up without them, and record it as `the demo`, never as the person's doing.
- `./demo answer` asks both services itself, so it takes any amount they differ on. It has only the rule for Python's answer, and says so if given Java's. It makes 1.1's cases from 1.0's and that request (`scripts/add-case.jq`; `test_answer.py` checks that 732.98 makes the file in `run/cases/`).
- Once 1.0 is withdrawn, going back to a step with Python needs `./demo down` first.

## A whole move

- `./demo approve --whole-move` and `./demo take-back`; how it works is in `framework/governor-core/CLAUDE.md`.
- The system then changes the table without `./demo`, so `catch_up` brings `.run/addresses.yaml` and `.run/stage` up to date before any command that reads them. A new command that reads either has to be in its list in `main`.

## Asking for a version

- `./demo ask` (`cmd_ask`) turns plain words into an address and calls the app's `GET /ask`. Its table of answers for each step is in `docs/details.md`; check it in the running demo when a rule in `:concierge` changes.
- A no exits 0, since it is an answer. It exits 1 when there should have been a price and there is none, or the Concierge can't tell.

## The tours

- There is one for each story (the user, 2 January 2027): in the first you ask for something and the system gets there safely, and in the second something new turns up and the system finds a use for it. `scripts/tour-lib.sh` is what they share. Each starts afresh.
- `./demo tour` (`scripts/tour.sh`) tells the first in plain words from the reader's side: they have just taken charge of an app whose pricing runs in a separate Python service, and want one Java app (less to run, fewer calls, less time and CPU) with no customer getting a wrong price, shown by evidence, and no big-bang release (story 1, `demos/pricing/docs/deep-dive.md`).
- A steady stream of checked quotes runs throughout.
- It begins with `./demo want java`, which each proposal towards it quotes (the tour shows it once).
- Act 1: step 1 by hand (Java 1.0 and Python differ on half a penny, and no test case covers it), you say which is right (`./demo answer`, which publishes version 1.1 of the spec), Python passes it unchanged and Java 1.0 doesn't, the team releases Java 1.1 (`./demo release`), then the governor proposes each move to step 3b (Python retired).
- Act 2: the module comes inside the app the same way, 4a (redeploy, local shadow) to 4 (service retired), in three approvals: the restart, the whole move (4b, 4b at 50%, 4c; `watch_move` sends quotes until the governor has finished it, and fails the tour if it ends any other way), and switching the service off. Then the governor proposes withdrawing version 1.0 of the spec, which nothing needs any more. A blank reader found act 2 repeated act 1; one approval for the whole move is what it now adds (1 January 2027).
- `./demo tour shortcut` (`scripts/tour-shortcut.sh`) tells the second, from step 4: the account report makes one call per holding; the planner plans `account-value` as positions, batch-convert, sum (3 calls), the governor shadows the recipe beside the published one (checked account reports join the quotes) and then publishes it. You still ask the system for a better way: it doesn't notice the new converter by itself yet. After it, a proposal to withdraw version 1.0 of the spec is waiting, which the first story has already shown.
- Each proposal is approved with Enter (`--no-pause` approves all; `DEMO_APPROVER` defaults to `you`, or to `the tour` with `--no-pause`), and it ends with the recorded decisions.
- **It is short on purpose** (the user, 23 December 2026): it says what is happening and shows the result. Reasons, terms (shadow, canary, governor, contract, workshop) and further examples belong in `demos/pricing/docs/deep-dive.md`, which its last line names. The demo's `README.md` tells both stories shorter still.
- It says "the system proposes", where the other commands and documents say "the governor".

## Steps

- Steps are 0, 1, 1b, 2, 3, 3b, 4a, 4b, 4c and 4, with one `demos/pricing/run/addresses/stage-<id>.yaml` each.
- The step table in the plan is canonical. (The pricing story's stages became steps on 11 December 2026, `docs/terminology.md` §2, and champion became `serve`, §7: `./demo step <id>`, with `stage` kept as an alias; the files keep their `stage-*.yaml` names. Stage now means only visibility.)
- Run them with `demos/pricing/run/demo` (`APP_PORT` moves the app's host port off 8080).
- `./demo` builds Java images from the core at the tag plus the service shell from HEAD (labelled, so they rebuild when either changes).

## Where the tooling runs

- Tooling bindings: the address table's `catalogue`/`inventory`/`governor` entries (`serve` only, `local` or `remote`; no entry means local) route the catalogue (`TableCatalogue`), the app's `/inventory` and `/governor/...` per call (`RoutedInventory`, `RoutedGovernor`; `AddressTable.checkTooling`).
- Remote means `:catalogue-service`, `:inventory-service` (reads the app over `HttpSources`) or `:governor-service` (reads the app's `/inventory` and `/catalogue`, applies via `HttpTableSink`); each answers `/meta` as declared in `instances.yaml`.
- Step files hold only pricing-calc; `./demo` keeps tooling entries in `.run/tooling.yaml` and appends them to every table.
- `./demo` tells the inventory before it starts or stops a service (`tell_inventory`, `stop_service`). Any new command that does either must too, or the version shows as lost.
- Waiting for a service, and trying again, is `scripts/settle.sh`: it does what the inventory's `standings` say, and has no times of its own. `scripts/test_settle.py` runs it with a made-up inventory. `wait_for_answer` is only for when there is no inventory to ask.
- Only a human moves tooling (`./demo tooling local|remote [catalogue|inventory|governor]`; no name moves all three).

## Pictures of the shape

- Topology pictures (`docs/history/topology-picture-plan.md`, slices 0 to 3 built; under each box, what would stop if it went away, quotes and reports alike, in plain Python: NetworkX is kept for a larger demo that queries the current state): `./demo picture` (`demos/pricing/run/scripts/picture.py`, plain Python, tests in `scripts/test_picture.py`, run in CI) reads the pricing demo's `.run/records/topology.jsonl` and `decisions.jsonl` and writes `.run/picture.html`: the run cut into periods at each routing decision, each drawn with who answered (the instance's own `realises`, flagged when it isn't what was routed), the share each answered, what changed and who decided
  - a request goes to the latest period of its own table generation.
- Below that, the account report is cut at the catalogue decisions for `account-value`, each recipe drawn as its steps (the one answering, and one run beside, which is a request of its own caused by the report) with the calls a report took
  - the only thing read from the recipes (`catalogue.yaml`, `workshop.yaml`, a line scan) is which step has `each`, matched by plan address.
- `--keep`/`--from` hold a small copy (`demos/pricing/run/pictures/tour-2026-12-20.json`, drawn before any run).
- Names are read in one place (`boxes`), since instances are to become addresses everywhere (parked, the week of 21 December 2026).

# The forced change demo

"Patched by Friday". `./forced-change-demo` at the top runs `demos/forced-change/run/demo`. Paths are from the top of the repository unless they plainly are not.

## Its documents, and the app

- Forced change demo, "Patched by Friday" (`docs/history/forced-change-demo-plan.md`, slices 0 to 8 built, so finished; `demos/forced-change/docs/guide.md` walks the whole week by hand with captured output: keep both in step with the commands, and lead with the change being an asset that can be audited, not with tokens; `demos/forced-change/README.md` is the newcomer's short page, `docs/details.md` the reference): a library must be patched by a date, and an AI writes the code change once, as an OpenRewrite rewrite.
- `demos/forced-change/run/slice0/` is the test that was run first, apart from everything else (its own Gradle build; `ask.py` calls Gemini with the maintainer's key and records answers and tokens).
- `:forced-change-app` (package `dev.amorphic.forced`, port 8500, no Docker) builds each service in `demos/forced-change/run/services/` into a folder of jars with the libraries it contains (`libraries/`), loads each apart from the others, and answers recorded cases and a day's requests (`requests/`, from `scripts/make-requests.py`).
- `./forced-change-demo run [day]`, `cases`, `services`, `notice`, `plan`, `builds`, `rewrite write|prove|approve|apply <service>|list`, `replay <service>`, `evidence`, `take-over <service>`, `today`, `ways <service>`, `choose <service> older|off|accept <date>`, `audit`, `hole [service]`, `case <service> <request>`, `rewrite withdraw <service>`, `rewrite again`, `down`.
- What the commands print has names, not addresses ("tidy-dates 1.4"): `name`, in `NAMES` in `demo`. The JSON and the records keep addresses.

## The short tours

- Four short stories: "Written once" (`./forced-change-demo tour`, `tour-written.sh`, Monday to Wednesday), "Caught on Thursday" (`tour caught`; answering "patched" explains and asks again), "The one you can't patch" (`tour friday`; the choice is real, so run it with each `--labels`, and accepting twice, after changing it) and "Can you show it?" (`tour show`; it alters one word in its own run's `records/rewrites.jsonl`, restarts, audits, and puts it back). Each says what happens; the reasons go in `docs/deep-dive.md`. The page tells each in a few lines, and `docs/stories.md` in full.
- The audit doesn't notice a changed approver's name, because the records aren't signed. Don't claim more than that.
- `run/scripts/tour-lib.sh` is what they share. The short tours say "the rules" and "in use", never "rewrite", "build" or "serving", and `expect` stops one if its words would no longer be true.

## Builds, rewrites and evidence

- What is inside a build is the framework's `:builds` (`framework/builds`): `Stamp` writes and reads each jar's manifest (address, supplier, what it uses), a `Build` is read from its jars and known by the hash of its parts, `BuildLog` keeps each once (`.run/records/builds.jsonl`), and `Notice.exposed` finds the builds containing an affected version and the way in.
- Evidence belongs to the build (slice 3): `Run`, `Gate` (`demos/forced-change/run/gate.yaml`, 100 comparisons) and `EvidenceLog`
  - A rewrite (slice 4) is `Rewrite` plus the append-only `Rewrites` log in `:builds`: written, proved, approved (by a named person, on a day, for that version alone), used (only once approved), withdrawn
  - `Rewriting` in the demo runs OpenRewrite shut in (YAML settings only, files given only, a second run changes nothing) and `Patching` applies the AI's recorded rewrite (`recordings/tidy-dates-rewrite-1.0.json`) to a service's source into `records/patched/<version>/`
  - `Trials` builds those, compares them with the **original** build (days `requests/2027-03-01` to `-04`, or `replay`: `requests/history` and the days already sent, each counted once), and switches only on a person's `take-over`, restoring from `decisions.jsonl` on restart.
- `RewritingTest` holds what a rewrite may not do.
- The forced change demo is on it (slice 5): `DecisionLog` keeps the builds' decisions (a patch `by-hand`, taking over `made`, a catch `declined`, the proposal `take-over-<service>`) and the ways out chosen (`by-hand`) in one `decisions.jsonl`, each with its own record in `details`; `ways.jsonl` from before is read, never written; `Rewrites` and `Acceptances` keep their own logs in `:builds`.

## The plan, the catch and the audit

- `Planning` (slice 5, `GET /plan/<notice>`) puts the goal to `:planner` as facts about the system (each affected build *affected*, wanted *patched*; actions `write-rewrite`, `prove-rewrite`, `approve-rewrite`, `patch-<service>`, `change-<service>-directly`, each with a cost in tokens, weighed by `tokens` alone), so it chooses to reuse a rewrite because that is cheapest
  - a service nothing can patch is "no plan", and exposure orders the steps the plan leaves open.
- Slice 6, the catch: `Governor` (`GET /today/<notice>`) says where each service stands and what another day of holding costs
  - `Patching.withdraw` (a person: the original was right) adds the caught requests to the recorded cases (`Cases`) and withdraws the rewrite, which puts every build it made in doubt
  - `Patching.again` applies the next version to each one's original code (the same build keeps its evidence).
- `Patching.write` takes the next `recordings/tidy-dates-rewrite-<v>.json`, only once the last is withdrawn; 1.1 (14,955 tokens) was recorded by `scripts/record.py` with the maintainer's key (tests make up their own, `CatchTest`).
- `Patching.directly` builds the AI's recorded change to a service by itself (`recordings/direct/`) and sends it the recorded cases, so the planner is never offered one that gets a case wrong.
- `Patching.audit` (`./forced-change-demo audit`) does every logged use of a rewrite again and compares the build's hash: a rewrite is deterministic, so the change is an asset that can be audited, which is the demo's main point (not tokens).

## Ways out, what it took, and the hole

- Slice 7: `WaysOut` for a service with the library inside a supplier's (labels): `older` (`services/labels/older/`, must earn it; what it answers `WRITE BY HAND` counts as neither wrong nor evidence), `off` (`Services.turnOff`) or `accept` (`Acceptance`/`Acceptances` in `:builds`: by name, for one build's hash, until a date, then asked again).
- Slice 8: `Took` (`GET /took/<notice>`, `./forced-change-demo took`) says when each service was patched and by whom, and the tokens; `rewrite show [service]` prints the rewrite or the lines it changed.
- The hole is real (a pattern in `tidy-dates` 1.4 that takes twice as long for each digit more), so never send a long date to a build in the app: `Hole` (`POST /hole/<notice>[/<service>]`, `./forced-change-demo hole [service]`) asks in a program of its own (`Asked`, JDK only) and stops it.

# The agent demo

"Judging the answer". `./agent-demo` at the top runs `demos/agent/run/demo`. Paths are from the top of the repository unless they plainly are not.

## Its documents, and the app

- Agent demo, "Judging the answer" (`docs/history/agent-pipeline-demo-plan.md`, slices 0 to 9 built; live tickets joining the eval set by themselves is left out on purpose, decision 73; the refiner's first real proposal, `policy@1.4`, is held, and the next, `policy@1.5`, passes the eval set and is stopped on the live ticket L-012, and is held when judged together with `draft@1.2`; the next, `policy@1.6`, passes the tests and the live tickets together with `draft@1.2`, and the governor proposes publishing the two, which the first two short tours tell (decisions 71 and 72; `candidates policy-1.6-and-draft-1.2` shows one pair; a pair in `together.yaml` is left out until the workshop has both); four short tours tell the story, each from a fresh run (below), and `demos/agent/docs/guide.md` walks it by hand with captured output: keep them in step with the commands, the recordings and their figures, decision 70; `demos/agent/README.md` is the newcomer's short page, `docs/details.md` the reference; the recordings hold `gpt-oss-20b` on both steps, decision 54): `:agent-app` (`demos/agent/app/`, package `dev.amorphic.agent`, port 8300, no Docker) and `demos/agent/run/`.
- A shop's support pipeline, `pkg:outcome/support-reply@1.0`: classify, extract, policy, draft, each a prompt on `gpt-oss-120b` (`pkg:support/<step>@1.0?model=`; the prompt is the instance, named by a hash, in `instances.yaml`).
- `./agent-demo run [ticket] [--with policy@1.4]` (`--with` answers by a version in the workshop, held or not, through `Candidates.answer`), `evals [slice]`, `candidates`, `live [ticket [word]]`, `approve <id>`, `decisions`, `judge`, `up`, `down`.

## The short tours

- Four short stories: "A fix that isn't safe" (`./agent-demo tour`, `tour-fix.sh`; `tour fix` works too), "You are the judge" (`tour judge`), "Something is missing" (`tour missing`) and "The same answers for less" (`tour less`). Each says what happens; the reasons go in `docs/deep-dive.md`. The page tells each in a few lines, and `docs/stories.md` in full.
- `tour less` goes straight to `read 1.1` after `policy 1.3`. The guide and the article move `classify` to the smaller model first, so their figures between the two differ ($1.64 and $1.02 for a thousand tickets, where the tour has $1.72 and $1.11). Both end at 265 right, 2 wrong promises and $0.79.
- After changing `tour-judge.sh`, run it answering `new` and answering `old`: some lines depend on what the reader said.
- `run/scripts/tour-lib.sh` is what they share, with the earlier stories run quietly (`story_one`, `story_two`, `story_three`). `expect` stops a tour when the app's numbers aren't what the next line is about to say.
- In the app's JSON a slice's `held` is a word (`NOT_HELD`, `NONE_MAY_BE_LOST`, `SELDOM_BY_CHANCE`), so a test in jq must compare it: every one of them counts as true.

## What the commands print

- For somebody who has never seen the demo. `demos/agent/run/scripts/names.sh` turns addresses into names (`plain_names`, and `added_names` for a list of what was added to a catalogue); the code, the JSON and the records keep addresses. `demos/agent/docs/details.md` lists both.
- What is printed says "kind of ticket" (slice), "test tickets" (the eval set) and "today's version" (what serves).
- The governor's sentences come from `Governor`, and are recorded in the decisions, so older records keep the older wording.

## Recorded answers: no model is ever called

- **No model is ever called by the demo**: `steps/Prompt` answers from `recordings/<instance>.jsonl`, found by ticket, run and a fingerprint of exactly what the model was sent (`Recordings.fingerprint`, the same as `fingerprint` in `scripts/record.py`; change both together), and stops the run with "not recorded" otherwise.
- The app reads the recordings when it starts.
- Changing a prompt, its answer schema or `policy.md` makes a new instance, so its recordings must be made again.
- `scripts/record.py` (uv) makes recordings with the maintainer's own key, on Groq, or with `--provider cerebras` (the same instance; `--check` compares it with what is recorded, into `recordings-check/`), `--candidate policy@1.1` records a new version of one step in place of the published one, given twice the two together, `--beside policy@1.2` names a version published since (the candidate is recorded beside it), `--provider cloudflare` asks for `gpt-oss-20b` there (with `--provider cerebras`, each serves its own model), `--live` records the live tickets and `--wording` the judge on replies a candidate words differently, `--score` scores them without the app
  - `scripts/check-tickets.py` works the right answers out again.

## Judging a new version

- `Evals` compares each decision and clause with `tickets/eval.yaml` (281 tickets, six slices, ten unsteady with three runs), counting only fully recorded tickets.
- `Candidates` runs each version in `demos/agent/run/workshop.yaml` (`policy@1.1`) in the published recipe in place of the step it would replace, compares it over the tickets both have recorded, with the gate from the outcome's expectation, and keeps each run in `.run/records/eval-runs.jsonl` (`GET /evidence`)
  - `Governor` puts it in words (held, waiting until all 275 are compared, ready; `GET /candidates`) and proposes the next move: `try-<step>-<v>` (the serving recipe with the candidate goes into the workshop at stage shadow as the outcome's next minor), then `publish-` (the version and the recipe into the published catalogue) or `stop-` (both withdrawn)
  - a person approves (`POST /proposals/{id}/approve?by=`, `records/decisions.jsonl`, through the shared governor `:approval`; lines from before read by `Governor.older`).
- Both catalogues are copied into the run's records on first start.
- `Together` (`together.yaml`) names new versions of different steps that are judged as one change besides alone: the serving recipe with all of them in it, judged whole, with its own proposals (`try-policy-1.2-and-draft-1.2`; `Finding.together`; decision 59), and only its recipe is withdrawn when stopped.
- `Live` answers the 20 tickets of `tickets/live.yaml` (`L-001` on, no right answers) with the serving recipe and the one on trial; where they decide differently a person says which is right (`new`, `old`, `both`, `neither`; `old` holds it), and the expectation's `live: { compared: 20 }` (`Expectation.Live`) says how many a trial needs (decision 35, spec 06 section 11).
- The agent demo's `Governor` is on it (slice 3; a permission is `by-hand`).

## The judge of replies

- The judge (decisions 29 to 34) says whether it would send a reply (`prompts/judge@1.1.md`, on `qwen3.8-27b`; 1.0 missed its bar, decision 31); `./agent-demo mark` (`scripts/mark.py`) collects a person's marks on the replies in `judge/replies.jsonl` (a new round for each version of the judge, `mark.py --pick`), and `scripts/record.py --judge [version]` records the judge on its round and scores it.
- In the app, `Judge` asks `judge@1.1` (named in the comparison of `support-reply`, catalogued and in `instances.yaml` with the round it is `tested-on`; `SupportSteps.ask`, outside any recipe), works out its agreement from the recordings and marks (`GET /judge`, `./agent-demo judge`; kept in `eval-runs.jsonl`), and gives its verdict on replies with the right decision (`./agent-demo run`) and on a candidate's wording (`Candidates.Wording`, shown and never holding).

## The refiner

- Slice 3 (decision 71): `scripts/refine.py` asks a model, with the maintainer's key, for the next prompt of `policy` or `draft` from the step's own mistakes, shows it at most half and holds the rest back (`--score`), and writes `prompts/`, `instances.yaml` and `refinements.yaml`
  - `Refiner` (`POST /refinements`, `./agent-demo refine`) puts the next one in the workshop as `refiner`
  - tests in `scripts/test_refine.py`, run in CI, and `RefinerTest`.

## A missing safeguard, asked for and built

- Slice 4: `Wants` (`GET /wants`, `./agent-demo wants`) applies `demos/agent/run/governor-rules.yaml` (a kind of mistake on the eval set, the want it calls for, what to ask for and whose rules they are): it proposes `want-policy-checked` (adds the clause to the published outcome's `wants`), then replays the serving recipe and plans again from `problems.yaml` plus those wants, and where nothing ensures the want proposes `build-refund-rule`, which only its owner may approve (`approve <id> --as finance`, `Proposal.owner`) and which puts `pkg:support/refund-rule@1.0` in the workshop as a planned version with its contract and a `demand` aspect.
- `Governor.look` leaves planned versions out.
- The four steps have contracts, and a test checks that the planner draws the published recipe from them with the same answer on every ticket, so a change to a step's request or reply changes its contract too.
- Slice 5: `./agent-demo deliver` (`POST /deliveries`, `Built`) adds the next version in `deliveries.yaml` to the workshop as `coding-agent` (code in `built/RefundRule`: 1.0 misses the sale clause on purpose, 1.1 doesn't; no code is written while the demo runs).
- A version whose contract is a check is tested on its own first (`Built.prove`: each eval ticket with its hand-written `facts`, must pass the right answer and stop a full refund not due), because the gate, which compares with today, can't see a check that misses something.
- Once it passes, `Wants.recipeWith` has the planner make the recipe, `Candidates.judge(candidate, recipe)` judges it whole, and it is tried and published like any version (publishing `--as finance`).
- A step with a `planned` version is served by it (`SupportSteps.chosen`).
- A check stops a run by an error carrying a quality fact that didn't hold; `Support` then hands the ticket to a person, which the expectation's `unhappy: [hand-to-person]` says and `Problem.stopsHandled` lets the planner rely on.

## A smaller model, code, and fewer calls

- `data/DataSteps` is the data team's code, run by the app and used by no recipe: `anonymise` (`Anonymiser`, patterns; version 1.0 misses card numbers written with spaces on purpose, for panel 7; its details come back apart from the ticket and must never reach a model) and `restore` (refuses a reply with a placeholder nothing stands for).
- Slice 6: what a model costs (`price`) and may be sent (`permission`: uses `eval`, `shadow`, `serve`, who signed, and the terms, `instead`) is on its entry (`pkg:model/...`), read by `Models`; `Permission` is in `:planner`.
- `Wants` puts the terms on each action before planning, so a candidate on `gpt-oss-20b` (`classify@1.0`, `extract@1.0`, the same versions on another model) can't simply stand in (`Wants.standsIn`) and the planner makes its recipe, adding the data team's `anonymise` and `card-check` (which stops a ticket still holding a card number, L-021).
- The governor proposes no trial without `shadow` and no publishing without `serve` (`Finding.needs`; `POST /models/{model}/permission`, `./agent-demo permit gpt-oss-20b shadow`), and the trial is the data team's to approve.
- `tickets/anonymised.jsonl` is written by `./gradlew :agent-app:anonymiseTickets` for `record.py` (a test fails while it is behind; run it after changing a ticket or the anonymiser); `record.py --candidate classify@1.0 --model openai/gpt-oss-20b` records one step on that model.
- The policy step is also code, `policy@1.3?lang=java` (`steps/PolicyRules`, sharing no code with `RefundRule` on purpose; decision 64); `record.py --candidate policy@1.3` reads what it says from `tickets/clauses.jsonl` (`./gradlew :agent-app:policyClauses`, run after changing the rules or recording `classify` or `extract`).
- Slice 8: `read@1.0` (on `gpt-oss-20b`) does what `classify` and `extract` do in one call (decision 67; 1.0 is held, 1.1 is published on recorded answers, decisions 68 and 69)
  - the planner weighs calls to a model first (`Models.CALLS`), `Wants.recipeWith` is empty where it has no use for a version, and `record.py --candidate read@1.0` takes the place of both, asking the app for the code step's clauses itself part way.
- `TrialTest` and `ShorterPathTest` make up their recordings (`MadeUp`), in their own folders only.

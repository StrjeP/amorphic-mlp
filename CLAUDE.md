# amorphic-mlp

A framework for systems that change their own shape safely, and five demos built on it. `README.md` says what that means in plain words, and `docs/README.md` is the map of the documents.

**Current work: consolidating, with no new features** (the user, 22 December 2026). The aim is that somebody new, who knows none of the ideas, can read what is here. `docs/whats-left.md` says what is finished, what is left and the order of the tidying. Finished plans are in `docs/history/`.

## Where things are

Each folder has a `CLAUDE.md` with its own notes. **Read the one for the code you are about to change**, and the framework part's too if you use one.

| Demo | Run it | Code and notes | Scripts, data and catalogue |
|---|---|---|---|
| Moving the work (pricing) | `./pricing-demo` | `demos/pricing/app/`, `demos/pricing/services/` | `demos/pricing/run/` (notes in `demos/pricing/CLAUDE.md`) |
| Reshaping the pipeline, and its two later stories | `./pipeline-demo` | `pipeline-demo-app/`, `pipeline-demo-outsiders/` | `pipeline-demo-env/` |
| Judging the answer | `./agent-demo` | `agent-demo-app/` | `agent-demo-env/` |
| Making room | `./capacity-demo` | `capacity-demo-app/`, `capacity-demo-job/` | `capacity-demo-env/` |
| Patched by Friday | `./forced-change-demo` | `forced-change-demo-app/` | `forced-change-demo-env/` |

**Each demo is moving to one folder of its own,** `demos/<name>/`, all with the same shape: `README.md`, `docs/`, `run/` (settings, data and scripts), `app/`. The pricing demo is there; the other four are next.

The framework is in `amorphic-systems/`; its `CLAUDE.md` lists the parts. The five commands at the top run each demo's own `demo` script, passing every argument on (`DEMO_NAME` names the launcher in `help`).

## Build and test

- Java 21, one root Gradle build: `./gradlew build`, or one project's tests with `./gradlew :planner:test`. The projects are listed in `settings.gradle.kts`.
- Python with uv: `uv run pytest` in `demos/pricing/services/python` and in `amorphic-systems/present`. `.github/workflows/ci.yml` has the script tests.
- Only the pricing demo needs Docker. `APP_PORT` moves a demo to another port, and `RUN_DIR` moves its records (not the pricing demo's).

## Rules that hold everywhere

- **The framework never depends on demo code**, and no demo depends on another. The build checks it (`checkFrameworkDependencies`).
- **Tours, guides, articles and short pages quote real output.** When a command, its wording or its figures change, change them too, and capture the output again: never edit it by hand.
- **Write for a newcomer.** Plain words, purpose before mechanism, each term explained where it first matters. Each demo's `README.md` is read in under five minutes; new detail goes in the `DETAILS.md` beside it, or `docs/details.md` for the pricing demo.
- **Use the words in `docs/terminology.md`.** Say *expectation* (met or not met), never "promise". *Step* is a point in the pricing story; *stage* means only who may see a version.
- **Specs change with the code.** They are in `docs/specs/`; edit one in the same pull request as the code it governs.
- **No demo calls an AI while it runs.** What a model said was recorded beforehand. Changing what a model is sent means recording it again, with the maintainer's key.
- **Keep the notes where they belong.** New detail goes in the folder's `CLAUDE.md`, not here.

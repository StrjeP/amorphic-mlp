# amorphic-mlp

A framework for systems that change their own shape safely, and five demos built on it. `README.md` says what that means in plain words, and `docs/README.md` is the map of the documents.

**Current work: new features are open again** (the user, 24 December 2026), while a newcomer reviews the demos for a few days. Leave the demos and their pages as they are until then, unless asked. What is added still has to be readable by somebody who knows none of the ideas. `docs/whats-left.md` says what is finished and what is waiting. Finished plans are in `docs/history/`.

## Where things are

Each folder has a `CLAUDE.md` with its own notes. **Read the one for the code you are about to change**, and the framework part's too if you use one.

| Demo | Run it | Its folder | Its code |
|---|---|---|---|
| Moving the work (pricing) | `./pricing-demo` | `demos/pricing/` | `app/`, `services/python/`, `services/java/` |
| Reshaping the pipeline, and its later stories | `./pipeline-demo` | `demos/pipeline/` | `app/`, `outsiders/` |
| Judging the answer | `./agent-demo` | `demos/agent/` | `app/` |
| Making room | `./capacity-demo` | `demos/capacity/` | `app/`, `job/` |
| Patched by Friday | `./forced-change-demo` | `demos/forced-change/` | `app/` |

**Every demo's folder has the same shape:** `README.md` (the short page), `docs/` (the article, the guide, and `details.md`), `run/` (the commands, settings, data, scripts and catalogue) and `app/`. The Gradle projects are named after the demo: `:pipeline-app`, `:capacity-job`.

The framework is in `framework/`; its `CLAUDE.md` lists the parts. The five commands at the top run each demo's own `demo` script, passing every argument on (`DEMO_NAME` names the launcher in `help`).

## Build and test

- Java 21, one root Gradle build: `./gradlew build`, or one project's tests with `./gradlew :planner:test`. The projects are listed in `settings.gradle.kts`.
- Python with uv: `uv run pytest` in `demos/pricing/services/python` and in `framework/present`. `.github/workflows/ci.yml` has the script tests.
- Only the pricing demo needs Docker. `APP_PORT` moves a demo to another port, and `RUN_DIR` moves its records (not the pricing demo's).

## Rules that hold everywhere

- **The framework never depends on demo code**, and no demo depends on another. The build checks it (`checkFrameworkDependencies`).
- **Tours, guides, articles and short pages quote real output.** When a command, its wording or its figures change, change them too, and capture the output again: never edit it by hand.
- **Write for a newcomer.** Plain words, purpose before mechanism, each term explained where it first matters. Each demo's `README.md` is read in under five minutes; new detail goes in its `docs/details.md`.
- **Use the words in `docs/terminology.md`.** Say *expectation* (met or not met), never "promise". *Step* is a point in the pricing story; *stage* means only who may see a version.
- **Specs change with the code.** They are in `docs/specs/`; edit one in the same pull request as the code it governs.
- **A record never says that somebody approved what they didn't.** With `--no-pause`, a tour records `the tour`.
- **No demo calls an AI while it runs.** What a model said was recorded beforehand. Changing what a model is sent means recording it again, with the maintainer's key.
- **Keep the notes where they belong.** New detail goes in the folder's `CLAUDE.md`, not here.

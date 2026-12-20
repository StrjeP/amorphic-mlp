# Amorphic Systems

Amorphic systems are built to change shape safely, and this project is where I am trying to build working examples in the open.

The ideas that underpin this approach have evolved over the years, I've worked with AI Assistant to try turn my sometimes chaotic tumbling thoughts into a collection of articles. These articles are part of a digital garden with changes appearing when I get a chance and learn what is practical.
https://medium.com/@stephen.james.price/amorphic-systems-a-map-of-the-series-and-why-its-one-idea-not-fourteen-5aad6932a998

## Series of Demonstrations

The intention is to realise a working Minimum Loveable Product, by building demonstrations of capabilities. The intention is for each to build upon the others to avoid overloading with the entire set of ideas. Also, the demonstrations aim to show how the approach travels, it isn't just applications.

The code is AI generated at the moment, when I have the walking skeleton that is loveable, the refinement will begin.

---

The ai generated notes below - will re-write when I get a chance.

---

# amorphic-mlp

A minimal, runnable demo of an "amorphic" capability. `pricing-calc` starts out as a Python service, gets re-implemented in Java, earns trust through shadow and canary traffic, and is then folded into the calling app the same way. Then a planner finds a cheaper way to value an account from the contracts in the catalogue, and its recipe is proved in shadow before it is published. The full plan is in [docs/amorphic-mlp-plan.md](docs/amorphic-mlp-plan.md). For the high-level narrative, see [docs/story.md](docs/story.md).

The code as described in [The Governor](docs/articles/the-governor.md) article is at tag [`mlp/102`](https://github.com/StrjeP/amorphic-mlp/tree/mlp/102). `main` is moving on to the walking skeleton ([docs/walking-skeleton-plan.md](docs/walking-skeleton-plan.md)).

## Run a demo

Amorphic systems are built to change shape safely. There are five demos, each adding a capability to the one
before: four are finished, and one has a part still to build. These will keep growing, towards the full system, its tooling, and how
others extend it.

**Moving the work: the foundation.** A pricing capability moves from a Python service to a Java service and then into
the app that calls it, and each move is proved correct on live traffic before it serves anyone. Read
[what it shows](docs/articles/what-this-demo-shows.md), or follow [its guide](docs/guide.md) (about ten minutes for
the tour; needs Docker, curl and jq):

```bash
./pricing-demo tour
```

**Reshaping the pipeline: the system proposes the shape.** The planner finds a cheaper way to build four teams'
nightly report, across their lines (2 passes over the data and 1 staged copy, against 8 and 3). The shape is
machine-generated, adopted through evidence night by night, and earned from the teams who own the work. Read
[what it shows](docs/articles/reshaping-the-pipeline.md), or follow [its guide](docs/pipeline-guide.md) (about five
minutes for the tour; needs Java 21, jq and python3):

```bash
./pipeline-demo tour
```

**Judging the answer: the system adds what is missing.** The steps are prompts on language models, so two
good answers are rarely the same text and each must be judged, and when the evidence shows the shape is unsafe the system proposes
a new safeguard the pipeline never had, found in the catalogue or, where none exists, raised as a demand and built to
order by a coding agent. It runs on recorded responses, so nobody spends tokens. Read
[how the judging works](docs/articles/judging-the-answer.md), follow [its guide](docs/agent-guide.md), or read
[its plan](docs/agent-pipeline-demo-plan.md), which has one part still to build (about ten minutes for the tour; needs Java 21,
curl and jq):

```bash
./agent-demo tour
```

**Making room: the system sees a shortage coming.** A nightly report runs on a disk that slowly fills. The system names
the night it runs out, three weeks ahead, and makes room with the cheapest thing the data's own specification allows:
delete, move to cheaper storage, ask the owner, and buy more last. In a second
story a program runs short of memory, and its replacement has to prove itself before it takes over. Read
[what it shows](docs/articles/making-room.md), follow [its guide](docs/capacity-guide.md), or read [its plan](docs/capacity-demo-plan.md) (about five minutes for each tour;
needs Java 21, curl and jq):

```bash
./capacity-demo tour
```

```bash
./capacity-demo tour memory
```

**Patched by Friday: the system has to change by a date.** A library in a shop's six services has a hole. An AI writes the
change once, as a short set of rules, and plain software applies it to every service. The same rules always give the same
result, so the change can be read, corrected once for all of them, and made again later to check what was done. Each patched
build still earns its place. Read [what it shows](docs/articles/patched-by-friday.md), follow
[its guide](docs/forced-change-guide.md), or read [its plan](docs/forced-change-demo-plan.md) (about seven minutes for the
tour; needs Java 21, curl and jq):

```bash
./forced-change-demo tour
```

Each launcher runs its demo's own script (`pipeline-demo-env/demo`, `amorphic-demo-env/demo`), so any command
works from the root as well: `./pipeline-demo help` lists them, and `./pipeline-demo down` stops the demo and
removes what it wrote. The guides use `./demo` from the demo's folder; it is the same command.

## Where it stands

- **Done:** the tour's three acts.
  - **Act 1:** Python to Java, steps 0 to 3b, including the planted bug and its fix.
  - **Act 2:** the module into the app, steps 4a to 4, earning its place in shadow, canary and serving before the service is retired.
  - **Act 3 (story 2):** the planner plans the account report in 3 calls instead of one per holding, and the governor shadows the recipe and then publishes it.
- **How it runs:** address tables apply live (hot reload). An inventory observes what is running, a rule-based governor proposes every move from 1b onwards, and a human approves each one. Every decision is recorded with its evidence (`./demo decisions`). The catalogue, inventory and governor have their own addresses in the table, so each runs in-process or as its own service.
- **Walking skeleton:** the framework in `amorphic-systems/` (addressing, envelope and access, topology, composer, catalogue, planner) is built beside the demo and never depends on it. Its plan is [docs/walking-skeleton-plan.md](docs/walking-skeleton-plan.md), and the planner's is [docs/planner-plan.md](docs/planner-plan.md).

**To run it yourself, follow the [step-by-step guide](docs/guide.md).** It takes about 45 minutes and needs only Docker, git, curl and jq. To see the whole story in about ten minutes first, run `./demo tour` from `amorphic-demo-env`: it takes every move in turn and says in plain words who answered the customers and what the evidence showed. The [demo README](amorphic-demo-env/README.md) is the full reference, with more captured runs, and the progress table in the plan has the detail.

## Articles

- [What this demo shows](docs/articles/what-this-demo-shows.md): the isomorphic, polymorphic and amorphic framing, with a storyboard of every step.
- [Reshaping the pipeline](docs/articles/reshaping-the-pipeline.md): what the data pipeline demo shows, panel by panel: the planner proposes the shape, and evidence and the teams who own the work earn it.
- [Judging the answer](docs/articles/judging-the-answer.md): how evidence works when the steps are prompts: customers lost and gained, and when a loss is more than bad luck.
- [Making room](docs/articles/making-room.md): a shortage seen three weeks ahead, and room made by what the data's owners allow, with buying last. Then the same for memory.
- [Patched by Friday](docs/articles/patched-by-friday.md): a change an AI writes once, as rules that can be read, corrected for every service, and run again to show what was done.
- [The Governor: Letting Evidence Reshape a System](docs/articles/the-governor.md): the wider argument the demo is a first step towards.

## Layout

| Path | What it is | Tooling |
|---|---|---|
| `pricing-calc-py/` | Incumbent Python service (v1.0, HALF_EVEN) | Python 3.12, FastAPI, uv |
| `pricing-calc-java/pricing-calc-core/` | Plain-Java library (1.0 has the planted HALF_UP bug, 1.1 has the fix and a regression test) | Java 21, Gradle |
| `pricing-calc-java/pricing-calc-service/` | Spring Boot REST wrapper over core | Java 21, Gradle |
| `amorphic-demo-app/` | Calling app: asks the composer for outcomes (`/quote`, `/accounts/{account}/value`); routing with shadow and canary, `/evidence`, the inventory, governor and planner endpoints | Java 21, Spring Boot 3, Gradle |
| `agent-demo-app/` | The agent demo's app: a support pipeline of four prompts on a language model, answering from recordings (`agent-demo-env/` holds its catalogue, policy, tickets, prompts and recordings) | Java 21, Spring Boot 3, Gradle |
| `amorphic-systems/measure/` | Measurements of what a system runs on, kept over time, and a straight-line forecast of when one passes a limit (the capacity demo) | Java 21, Gradle |
| `capacity-demo-app/` | The capacity demo's app: a nightly sales report and the disk it fills (`capacity-demo-env/` holds its catalogue and commands) | Java 21, Spring Boot 3, Gradle |
| `amorphic-systems/builds/` | What is inside each build, the evidence each has earned, rewrites and what became of them, and risks accepted until a date (the forced change demo) | Java 21, Gradle |
| `forced-change-demo-app/` | The forced change demo's app: six services to be patched by a date (`forced-change-demo-env/` holds them, the libraries and the AI's recorded work) | Java 21, Spring Boot 3, Gradle |
| `amorphic-systems/addressing/` | Consistent addressing (spec 01): addresses, versions and ranges, instances, and the resolver (walking-skeleton slice 1) | Java 21, Gradle |
| `amorphic-systems/envelope/` | The envelope (spec 02): a header plus self-describing aspects, and its JSON form (walking-skeleton slice 2) | Java 21, Gradle |
| `amorphic-systems/access/` | Uniform access (spec 02): one `invoke(address, envelope)`, with local, remote and adapter bindings (walking-skeleton slice 2) | Java 21, Gradle |
| `amorphic-systems/topology/` | Topology (spec 03): the fixed record of what each call ran on, addressed by a hash of its content, in an append-only log (walking-skeleton slice 3) | Java 21, Gradle |
| `amorphic-systems/composer/` | Composition (spec 04): an outcome in, a plan of addressed steps out, with one topology for the whole plan (walking-skeleton slice 4) | Java 21, Gradle |
| `amorphic-systems/catalogue/` | The catalogue (spec 05): what exists and may run, as entries made of aspects in an append-only log; readers ask lookups and cache the answers, marked stale by change events; a published catalogue and a private workshop (walking-skeleton slice 5) | Java 21, Gradle |
| `amorphic-systems/planner/` | The planner: actions with contracts, planned with A* from what you have to what is wanted, over what the inventory says is running; a plan becomes a recipe ([planner plan](docs/planner-plan.md)) | Java 21, Gradle |
| `amorphic-systems/catalogue-service/` | The catalogue as its own service, for a `remote` binding | Java 21, Spring Boot 3, Gradle |
| `amorphic-systems/inventory-core/` | The inventory: observes the live table, `/health` and `/evidence` against the catalogue; reads the declared instances and checks the handshake | Java 21, Gradle |
| `amorphic-systems/inventory-service/` | The inventory as its own service, for a `remote` binding | Java 21, Spring Boot 3, Gradle |
| `amorphic-systems/governor-core/` | The governor: applies the rule table to the inventory and proposes the next address table; a human approves | Java 21, Gradle |
| `amorphic-systems/governor-service/` | The governor as its own service, for a `remote` binding | Java 21, Spring Boot 3, Gradle |
| `amorphic-demo-env/` | Compose files, per-step address tables, catalogue, governor rules, golden vectors, traffic and gate scripts | docker compose, bash |

The Java modules share one Gradle build at the repo root. The demo app depends on `:pricing-calc-core` as a project, so `mavenLocal()` isn't needed.

## Common commands

```bash
./gradlew build                                # all Java modules
./gradlew :amorphic-demo-app:bootJar -PfoldIn=true # step 4: core in-process
cd pricing-calc-py && uv run pytest            # Python tests
```

## Versions and tags

There is only one tag namespace in a monorepo, so the Java bug/fix tags carry a prefix: `pricing-calc-java/v1.0` and `pricing-calc-java/v1.1`. A version names the behaviour, so Python and Java share them: Python 1.0, Java 1.0 (the planted bug, withdrawn) and Java 1.1 (the fix). The older tags `v2.0` and `v2.1` are kept for the Governor article (`mlp/102`).

## Steps

`0` baseline → `1` shadow (java 1.0, gate fails) → `1b` fix (java 1.1 plus regression test, gate passes) → `2` canary → `3` promote (java serving version, python shadow) → `3b` deprecate (python stopped) → `4a` module inside the app as a shadow (redeploy) → `4b` its canary → `4c` it is serving version, the service checks it → `4` service retired. Each step has one address table at `amorphic-demo-env/addresses/stage-<id>.yaml`. See the step table in the plan for exit criteria.

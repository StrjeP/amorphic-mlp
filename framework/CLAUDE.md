# The framework

It **never depends on demo code**, and its tests use neutral examples (a greeter, a kitchen, a bakery), never a demo's. It grew from the walking skeleton (`docs/history/walking-skeleton-plan.md`), whose "Decided" section still says why it is as it is.

`README.md` here is the newcomer's page: how the parts fit together. A part's own `README.md` is a short page (about two minutes to read) with one small example from a kitchen, which its `ReadmeTest` checks against the code: `envelope` shares `access`'s page, `records` shares `approval`'s, and `present`'s is checked by `tests/test_readme.py`. `lens` uses a person, Ana, because its spec does. The example's output is captured from the code: change the page when the test says so, never the other way round.

Each part has its own `CLAUDE.md`, except the small ones described here.

| Part | What it does |
|---|---|
| `addressing` | Names things, and finds the version a name asks for |
| `envelope`, `access` | The shape of a request and a reply, and one way to send them |
| `front` | A REST layer over any module, and the check that it answers as the module does. No demo uses it yet |
| `topology` | Which instances actually answered |
| `composer` | Runs a recipe |
| `catalogue`, `catalogue-service` | What is known about: versions, recipes, schemas, locations, datasets |
| `inventory-core`, `inventory-service` | What is actually available |
| `concierge` | Which running version a caller should use |
| `lens` | One item seen for one purpose, with only what it needs. `docker-reader` uses it, and no demo yet |
| `docker-reader` | Docker's reader: a command that writes what two lenses show of `docker inspect`, for the inventory. No other part depends on it |
| `planner` | Works out a recipe from what each step needs and gives back |
| `governor-core`, `governor-service` | The pricing demo's governor |
| `approval`, `records` | The shared governor: who approved what, kept as JSON lines |
| `making` | From a no to something that runs: a recipe that would suit a caller is tested, proposed, approved by two people, started by command, and replaced when it is out of date. No demo uses it yet |
| `expectation`, `delivery` | What must be true and by when; which dataset is where |
| `measure` | Measurements over time and the straight-line `Forecast` (tests are a water butt). See `demos/capacity/app/CLAUDE.md` |
| `builds` | What is inside a build, and rewrites. See `demos/forced-change/app/CLAUDE.md` |
| `present` | Python (uv, NetworkX): questions asked of a graph of the present. No Java depends on it. See `demos/pipeline/app/CLAUDE.md` |

- `checkFrameworkDependencies` also keeps the demos apart (a project whose directory starts `pipeline-demo-` is the pipeline demo's, `agent-demo-` the agent demo's, `capacity-demo-` the capacity demo's).

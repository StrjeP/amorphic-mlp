# The demos

There are five, and each builds on the one before. Start with the first.

| | Demo | What it shows | Run it, from the top of the repository |
|---|---|---|---|
| 1 | [Moving the work](pricing/README.md) | Pricing moves from a Python service to Java, and then inside the app, with no customer given a wrong price | `./pricing-demo tour` |
| 2 | [Reshaping the pipeline](../pipeline-demo-env/README.md) | A nightly report gets a cheaper recipe | `./pipeline-demo tour` |
| 3 | [Judging the answer](../agent-demo-env/README.md) | AI steps are tested and approved before a customer sees what they say | `./agent-demo tour` |
| 4 | [Making room](../capacity-demo-env/README.md) | A shortage is seen coming and dealt with in time | `./capacity-demo tour` |
| 5 | [Patched by Friday](../forced-change-demo-env/README.md) | One change is written once, applied to six services, and can be audited | `./forced-change-demo tour` |

Each demo is getting one folder here, all with the same shape. The first has moved, and the others are next.

| In each folder | What it is |
|---|---|
| `README.md` | What the demo shows, in five minutes. Start here |
| `docs/` | The article, the guide, and everything in detail |
| `run/` | What a run uses: settings, data and scripts |
| `app/` | The demo's own program |

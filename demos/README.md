# The demos

There are five, and each builds on the one before. Start with the first.

| | Demo | What it shows | Run it, from the top of the repository |
|---|---|---|---|
| 1 | [Moving the work](pricing/README.md) | Pricing moves from a Python service to Java, and then inside the app, with no customer given a wrong price | `./pricing-demo tour` |
| 2 | [Reshaping the pipeline](pipeline/README.md) | A nightly report gets a cheaper recipe | `./pipeline-demo tour simple`, then `./pipeline-demo tour` |
| 3 | [Judging the answer](agent/README.md) | AI steps are tested and approved before a customer sees what they say | `./agent-demo tour`. Three later stories are on [its page](agent/README.md) |
| 4 | [Making room](capacity/README.md) | A shortage is seen coming and dealt with in time | `./capacity-demo tour`. Two later stories are on [its page](capacity/README.md) |
| 5 | [Patched by Friday](forced-change/README.md) | An AI writes a change once, a person reads it, and it patches every service it can | `./forced-change-demo tour`. Three later stories are on [its page](forced-change/README.md) |

Each demo has one folder here, all with the same shape:

| In each folder | What it is |
|---|---|
| `README.md` | What the demo shows, in five minutes. Start here |
| `docs/` | The article, the guide, and everything in detail |
| `run/` | What a run uses: the commands, settings, data and scripts |
| `app/` | The demo's own program |

Some have one more thing: the pricing demo's two services (`services/`), the program that plays the outside companies in the pipeline demo (`outsiders/`), and the capacity demo's second report (`job/`).

What they are all built on is [the framework](../framework/README.md).

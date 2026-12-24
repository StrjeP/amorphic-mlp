# The demos

There are five. Each has a subject of its own, so start with the one that interests you. The later ones use ideas from the earlier ones, and link back to where each is explained.

If none stands out, start with the first. It is the simplest idea, and takes ten minutes. The shortest is the pipeline's first story, which takes about a minute.

| | Demo | What it is about | What it shows | Run it, from the top of the repository |
|---|---|---|---|---|
| 1 | [Moving the work](pricing/README.md) | **Currency prices** given to customers | A job moves from a Python service to Java, and then inside the app, and no customer is given a wrong price | `./pricing-demo tour` |
| 2 | [Reshaping the pipeline](pipeline/README.md) | **A nightly sales report** from six shops | Work that nobody needs is found and removed | `./pipeline-demo tour simple` |
| 3 | [Judging the answer](agent/README.md) | **Customer messages** answered by an AI | AI steps are tested and approved before a customer sees what they say | `./agent-demo tour` |
| 4 | [Making room](capacity/README.md) | **A disk filling up** | A shortage is seen coming and dealt with in time | `./capacity-demo tour` |
| 5 | [Patched by Friday](forced-change/README.md) | **An urgent security fix** | An AI writes a change once, a person reads it, and it patches every service it can | `./forced-change-demo tour` |

The first needs Docker. The other four need Java 21, and each has more stories on its page.

Each demo has one folder here, all with the same shape:

| In each folder | What it is |
|---|---|
| `README.md` | What the demo shows, in five minutes. Start here |
| `docs/` | The article, the guide, and everything in detail |
| `run/` | What a run uses: the commands, settings, data and scripts |
| `app/` | The demo's own program |

Some have one more thing: the pricing demo's two services (`services/`), the program that plays the outside companies in the pipeline demo (`outsiders/`), and the capacity demo's second report (`job/`).

What they are all built on is [the framework](../framework/README.md).

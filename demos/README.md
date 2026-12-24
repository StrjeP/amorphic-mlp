# The demos

Each demo is a working system that you can run on your own machine, and watch it change shape. Start with the one that interests you: the later ones link back to anything they use from an earlier one. If none stands out, start with the first.

| Demo | Why run it | Run it | Time |
|---|---|---|---|
| **[Moving the work](pricing/README.md)**<br>currency prices | Shows how logic can safely migrate between programming languages, from Python to Java, and then from a REST service to running in process. No customer is given a wrong price on the way. Leads to the system proposing a way to improve the application's performance itself, taking one job from 19 calls to 3. | `./pricing-demo tour` | 10 min |
| **[Reshaping the pipeline](pipeline/README.md)**<br>a nightly sales report | Shows how a data pipeline can be optimised across the teams that share it. The system finds the checks that are repeated and the steps that can be merged, then proves that the report is unchanged. Leads to four teams' pipeline reading its data twice instead of eight times, and to pipelines that depend on outside companies. | `./pipeline-demo tour simple` | 1 min |
| **[Judging the answer](agent/README.md)**<br>customer messages | Shows how an agentic AI workflow can be improved safely, when no two good answers are worded the same. An AI rewrites the prompts, and a change that would do a customer serious harm is held back, even when the overall score goes up. Leads to the system asking for a guardrail that nobody had built, and to better answers at about half the cost. | `./agent-demo tour` | 2 min |
| **[Making room](capacity/README.md)**<br>a disk filling up | Shows how a system can predict that it will run out of disk three weeks ahead, and fix it before anything fails. It deletes or moves only what the data's owners allow, and buys more only as a last resort. Leads to a program that needed 125 MB of memory being replaced by one that uses 4. | `./capacity-demo tour` | 2 min |
| **[Patched by Friday](forced-change/README.md)**<br>an urgent security fix | Shows how AI can help to patch a vulnerable library across many services, with changes that are deterministic and repeatable. The AI writes the change once, as rules short enough to review. Ordinary software then applies them, so the same rules on the same code always give the same result. Each patched service is proved beside the old one first. Leads to an audit that makes every change again, and gets the same build, byte for byte. | `./forced-change-demo tour` | 2 min |

Run the commands from the top of the repository. The time is for the first tour. All but the first demo go on with more stories, of about two minutes each, on their own pages. The first needs Docker, and the others Java 21.

Each demo has one folder here, all with the same shape:

| In each folder | What it is |
|---|---|
| `README.md` | What the demo shows, in five minutes. Start here |
| `docs/` | The article, the guide, and everything in detail |
| `run/` | What a run uses: the commands, settings, data and scripts |
| `app/` | The demo's own program |

Some have one more thing: the pricing demo's two services (`services/`), the program that plays the outside companies in the pipeline demo (`outsiders/`), and the capacity demo's second report (`job/`).

What they are all built on is [the framework](../framework/README.md).

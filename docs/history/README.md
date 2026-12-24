# History: the finished plans

**You can skip all of these.** Everything they describe is built, and the [articles and guides](../README.md) explain it better.

They record what was decided and why, day by day. They were written for whoever was building, so they assume you know the ideas, and some use words that have since changed ([the glossary](../terminology.md) has the current ones). Other documents and the code refer to their decisions by number.

They also use the folder names of their day. Each demo now has one folder in [`demos/`](../../demos/README.md), and the framework has a plainer name:

| Then | Now |
|---|---|
| `amorphic-demo-env/`, `amorphic-demo-app/` | `demos/pricing/run/`, `demos/pricing/app/` |
| `pricing-calc-py/`, `pricing-calc-java/` | `demos/pricing/services/python/`, `demos/pricing/services/java/` |
| `pipeline-demo-env/`, `pipeline-demo-app/`, and the same for the other demos | `demos/pipeline/run/`, `demos/pipeline/app/`, and so on |
| `pipeline-demo-outsiders/`, `capacity-demo-job/` | `demos/pipeline/outsiders/`, `demos/capacity/job/` |
| `amorphic-systems/` | [`framework/`](../../framework/README.md) |
| a demo's article and guide, in `docs/` | that demo's own `docs/` |

What is still to do is in [what is finished, and what is left](../whats-left.md), not here.

| Plan | State |
|---|---|
| [The first demo](amorphic-mlp-plan.md) | Finished |
| [The walking skeleton](walking-skeleton-plan.md), which the framework grew from | Finished |
| [The planner](planner-plan.md) | Finished as far as the demos need it |
| [The data pipeline](data-pipeline-demo-plan.md), [act 2](pipeline-partners-plan.md) and [act 3](pipeline-network-plan.md) | Finished |
| [The agent demo](agent-pipeline-demo-plan.md) | Finished |
| [Making room](capacity-demo-plan.md) | Finished |
| [Patched by Friday](forced-change-demo-plan.md) | Finished |
| [The shared governor](shared-governor-plan.md) | Finished |
| [Pictures of the system's shape](topology-picture-plan.md) | Finished |
| [How the inventory follows deployments](inventory-bindings-plan.md) | Finished |
| [The Concierge](concierge-plan.md) | Finished |
| [Places: where each thing runs, and which is nearest](places-plan.md) | Finished |
| [Recipes of parts: from a no to something that runs](parts-plan.md) | Finished, in the framework. A demo's own module waits |
| [Addresses for running instances](instance-addresses-plan.md) | Finished, but for one entry that waits for lenses |

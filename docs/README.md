# Which document do I need?

**New here?** Read the [front page](../README.md), then run a tour of [the demo that interests you](../demos/README.md). You don't need anything else on this page to follow one.

## To understand a demo

Each demo can be met in three ways. The **tour** tells the story in your terminal. The **article** explains what it shows and why. The **guide** walks through it one command at a time. [The demos page](../demos/README.md) says what each is about, so start with the one that interests you. *Moving the work* is the simplest idea, and the others link back to it.

| Demo | Tour | Article | Guide |
|---|---|---|---|
| **Moving the work** | `./pricing-demo tour`, then `./pricing-demo tour shortcut` | [Moving the work](../demos/pricing/docs/article.md) | [Guide](../demos/pricing/docs/guide.md) |
| **Reshaping the pipeline** | `./pipeline-demo tour simple`, `./pipeline-demo tour`, then `./pipeline-demo tour refunds` | [Reshaping the pipeline](../demos/pipeline/docs/article.md) | [Guide](../demos/pipeline/docs/guide.md) |
| · act 2, work you don't run | `./pipeline-demo tour order`, then `./pipeline-demo tour accountant` | [Work you don't run](../demos/pipeline/docs/article-work-you-dont-run.md) | [Guide](../demos/pipeline/docs/guide-work-you-dont-run.md) |
| · act 3, one late file | `./pipeline-demo tour network` | [One late file](../demos/pipeline/docs/article-one-late-file.md) | [Guide](../demos/pipeline/docs/guide-one-late-file.md) |
| **Judging the answer** | `./agent-demo tour`. Three later stories are on [its page](../demos/agent/README.md) | [Judging the answer](../demos/agent/docs/article.md) | [Guide](../demos/agent/docs/guide.md) |
| **Making room** | `./capacity-demo tour`. Two later stories are on [its page](../demos/capacity/README.md) | [Making room](../demos/capacity/docs/article.md) | [Guide](../demos/capacity/docs/guide.md) |
| **Patched by Friday** | `./forced-change-demo tour`. Three later stories are on [its page](../demos/forced-change/README.md) | [Patched by Friday](../demos/forced-change/docs/article.md) | [Guide](../demos/forced-change/docs/guide.md) |

Each demo has a deep dive, which explains why each step works, with nothing to run: [moving the work](../demos/pricing/docs/deep-dive.md), [reshaping the pipeline](../demos/pipeline/docs/deep-dive.md), [judging the answer](../demos/agent/docs/deep-dive.md), [making room](../demos/capacity/docs/deep-dive.md) and [patched by Friday](../demos/forced-change/docs/deep-dive.md). [The Governor](articles/the-governor.md) is an earlier article on the idea that runs through all of them: a system that proposes its own changes, from evidence.

## To know where things stand

- [What is finished, and what is left](whats-left.md)
- [Trying it on a newcomer](newcomer-test.md): how to find out whether somebody new can follow a demo
- [The series and the code](series-comparison.md): each idea in the articles, and how much of it runs here

## To work on the framework

- [The parts of the framework](../framework/README.md): what each one is for, and how they fit together. The `CLAUDE.md` in each folder has notes for AI assistants: dense, but the most detailed account of the code
- [Versions of the spec](spec-versions-plan.md): a plan, agreed with the user. All four steps are built
- [Terminology](terminology.md): what each word means here, and why it was chosen
- The specs: [addressing](specs/01-consistent-addressing.md), [the envelope and access](specs/02-envelope-and-uniform-access.md), [topology](specs/03-topology.md), [composition](specs/04-composition.md), [the catalogue](specs/05-catalogue.md) and [judging AI answers](specs/06-eval-runs-and-the-gate.md). [The Concierge](specs/07-the-concierge.md) is built. [Lenses](specs/08-lenses.md) has its first step built. [Answers made of parts](specs/09-answers-made-of-parts.md) is agreed, and one kind is built: a part put in front of a module, from the first no to something that runs. [Recipes, instances and resources](specs/10-recipes-instances-and-resources.md) is agreed, and its four steps are built in the framework.

## Kept, but not needed

- [History](history/README.md): the finished plans. They record what was decided and why, and you can skip all of them.
- [Work planned back from objectives](objectives-demo-plan.md): a draft plan for another demo. It is parked, and nothing is built.

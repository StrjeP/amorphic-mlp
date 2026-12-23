# composer: runs a recipe

A **recipe** is a list of steps that together make something people want, which is called an **outcome**. The composer runs it. It calls each step in turn, gives each one what it needs from the steps before, and hands back the result.

It does none of the work itself. It doesn't know how to bake; it knows who to ask, and what to give them.

## A recipe for bread

```text
mix    pkg:kitchen/mix@1.*    is given input.food
prove  pkg:kitchen/prove@1.*  is given mix.food
bake   pkg:kitchen/bake@1.*   is given prove.food
```

Each line says which step is wanted and where its food comes from. `input` is what you gave the composer, and `mix.food` is what the `mix` step made. The order follows from that: steps that don't need each other run at the same time.

A recipe asks for `bake@1.*`, which is any version 1. Which one is used is decided when it runs, so an oven can be replaced without changing the recipe.

## Trying a new oven safely

Version 1.0 of `bake` is in use, and we would like to try version 1.1. So the composer gives both of them the same dough:

```text
what you are given:     ingredients, mixed, proved, baked
from the new oven:      ingredients, mixed, proved, burnt
```

You are given the bread from the old oven, as you always were. What the new oven would have given you is worked out too, and only compared. This is called running in **shadow**, and it is how a change is shown to be right, or wrong, before anybody depends on it.

A whole recipe can run in shadow in the same way, beside the one in use.

## What else it does

- **Records what happened.** Each run notes which program answered each step. That is its [topology](../topology/README.md).
- **Stops when a step fails,** and says which step it was and why.
- **Carries what was checked along with the data.** If one step finds that nothing is missing, that fact goes all the way to the result.
- **Runs several steps in one go** where the [planner](../planner/README.md) has found that they can share a pass over the data.

## Where to look

| | |
|---|---|
| `Recipe` | The steps, and what each is given |
| `Composer`, `Run` | Running it, and what happened |
| `Router` | Says which version serves each step, and which is only compared |
| [`ReadmeTest`](src/test/java/dev/amorphic/composer/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pricing-demo tour`, where a new version is compared on real requests before it takes over
- **The rules in full:** [spec 04](../../docs/specs/04-composition.md)
- **Next:** [access](../access/README.md), which is how each step is called

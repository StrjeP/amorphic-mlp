# planner: works out the steps

Give the planner what you have and what you want, and it works out the steps from one to the other. Nobody draws the route. It is worked out from what each step says about itself, so when a new step is added, a better route can appear.

It is an ordinary search, like a satnav's, and not an AI. The same question always gets the same answer.

## What a step says about itself

Each step has a **contract**: what it requires, and what it ensures in return. These are two of the four steps in a small kitchen:

```yaml
  - address: pkg:kitchen/prove@1.0
    request: pkg:schema/prove-request@1.0
    requires: { dough: pkg:schema/dough@1.0 }
    ensures: { dough: pkg:schema/dough@1.0 is proved }
    cost: { pence: 20, minutes: 60 }
  - address: pkg:kitchen/bake@1.0
    request: pkg:schema/bake-request@1.0
    requires: { dough: pkg:schema/dough@1.0 is proved }
    ensures: { bread: pkg:schema/bread@1.0 }
    cost: { pence: 20, minutes: 40 }
```

Proving leaves dough to rise. Baking needs dough that *is proved*, so proving has to come first. Nobody wrote that order down: it follows from the contracts. The other two steps are `mix`, which makes dough from ingredients, and `buy`, which gets bread from a shop for £3 in ten minutes.

## Asking it

We have ingredients and a purse, and want bread. Here is what the planner says, as things change:

```text
cheapest first:           mix, then prove, then bake (60p, 105 minutes)
quickest first:           buy (300p, 10 minutes)
no oven:                  buy (300p, 10 minutes)
no oven, and no money:    no plan. It would help to have [pkg:kitchen/bake@1.0]
```

- **You say what matters.** Baking is cheaper and buying is quicker. The planner can't know which you care about, so you tell it.
- **It only uses what is there.** With no oven running, baking isn't offered.
- **When it can't be done, it says what would help.** Here, that is an oven.

The answer is a **plan**. The [composer](../composer/README.md) can run it, once it is turned into a recipe, and nobody is given what it makes until it has been proved beside the way things are done today.

## What else it can do

- **Find checks that add nothing.** Follow the contracts through a recipe, and a step that checks what is already certain shows up.
- **Do several steps in one go,** where each deals with one row at a time. The data is then read once and not three times.
- **Say what is missing.** Where no step can do what you asked, it works out the contract of the one that somebody would have to build.

It believes what a contract says. If a step doesn't do what its contract claims, the plan will be wrong, which is why a plan always goes on trial before anybody relies on it.

## Where to look

| | |
|---|---|
| `Contract`, `Clause`, `Cost` | What a step says about itself |
| `Problem` | A question: what you have, what you want, and what matters |
| `Planner`, `Plan` | The search, and its answer |
| `Replay` | Follows a recipe that already exists, to find the steps that add nothing |
| [`ReadmeTest`](src/test/java/dev/amorphic/planner/ReadmeTest.java), [`readme.yaml`](src/test/resources/problems/readme.yaml) | The example above, checked each time the tests run |

- **See it working:** `./pipeline-demo tour`, where it finds a way to make a nightly report by reading the orders twice and not eight times
- **How it was decided:** [the planner's plan](../../docs/history/planner-plan.md), which you can skip
- **Next:** [the composer](../composer/README.md), which runs what the planner works out

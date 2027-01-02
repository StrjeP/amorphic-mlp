# catalogue: what is known, and never forgotten

Before a system can suggest a better way of doing something, it has to know what there is: each step, each version of it, what it needs and what it gives back. The catalogue is where that is written down.

It holds what is *known*, and not what is *running*. A version can be in the catalogue before anybody has started it, and stays there after the last one is switched off. What is running now is the [inventory](../inventory-core/README.md)'s business.

## A list of changes

A catalogue is a text file that you can read and edit. It is a list of changes, and each change says something about one [address](../addressing/README.md):

```yaml
changes:
  - entry: pkg:kitchen/bake
    about: { kind: capability, description: Bakes dough into bread. }

  - entry: pkg:kitchen/bake@1.0
    placement: { locations: [local] }

  - entry: pkg:kitchen/bake@1.1
    placement: { locations: [local] }

  - entry: pkg:kitchen/bake@1.1
    lifecycle: { withdrawn: It burnt the crust. }
```

The first change says what the job is, and the next two add two ways of doing it. The last one withdraws version 1.1, and says why. Each piece of information, such as `about` or `placement`, is called an **aspect**. An entry gathers aspects over time, from whoever knows them.

Now ask it for any version 1, and then for 1.1 exactly:

```text
pkg:kitchen/bake@1.*
    pkg:kitchen/bake@1.0
pkg:kitchen/bake@1.1
    pkg:kitchen/bake@1.1
    warning: pkg:kitchen/bake@1.1 is withdrawn; resolved because it was asked for exactly
```

## Why you can only add to it

Version 1.1 was a mistake, so why not delete it? Because then nobody could explain last month's bread, and somebody might make the same mistake again. So the catalogue only takes new changes at the end. Take that last change back out of the file, and it refuses:

```text
refused an edit to catalogue.yaml: it removes change 4. The catalogue is append only: add a change at the end instead. Still serving change 4.
```

It goes on giving the answers it gave before, so a bad edit can't take the system down.

Some things may never be changed at all. What a version needs and gives back is its **contract**, and others rely on it. A contract that has to change needs a new version.

## What else it holds

- **Specs:** what a version has to do, in words and as a contract, whoever builds it. A gas oven and a wood oven can both be built to the same one. Nobody can be sent to a spec, because there is nothing there to do the work. One with a known problem can be marked **deprecated**, with the one to use instead. Whatever was built for it carries on, and nothing new is brought in for it.
- **Recipes:** the steps that make something people want, called an **outcome**. The [planner](../planner/README.md) can add these. A recipe may ask for what another one makes, but never for itself, however far down.
- **Schemas:** the shape of the data that each step is sent and gives back.
- **How to call a version.** One that runs as a service may answer in several ways, such as over REST as well as in the framework's own form. The catalogue can list them all, with the usual one first.
- **Places:** where things may run, such as Paris, or one kitchen in it. Each kind of place says how its address is read, so two kitchens called `main` are never mixed up. Ask for everything in Paris, and it finds things of every kind.
- **Recipes of parts:** what is brought together to make something that stays, such as a service. A part can be left open, as in *a gratin of any vegetable*. The catalogue checks whatever is chosen for it, and says everything that is wrong with it. It also adds up how much memory the whole thing needs. Nothing is started from one yet, but [`making`](../making/README.md) can propose one.
- **Who may see a version.** One can be private, on trial, or open to everyone.

A system can have more than one catalogue. Some of the demos keep a second, called the **workshop**, where new versions wait until they have earned a place in the first.

## Where to look

| | |
|---|---|
| `FileCatalogue` | Reads the file, answers questions, and refuses what breaks the rules |
| `Lookup`, `Answer` | A question, and what comes back |
| `Places`, `PlaceKind` | What is inside what, and how each kind of place is addressed |
| `RecipesOfParts`, `RecipeOfParts`, `FilledRecipe` | A recipe with a part left open, and what happens when it is filled |
| `CatalogueCache`, `RemoteCatalogue` | Asking a catalogue that runs as a [service of its own](../catalogue-service) |
| [`ReadmeTest`](src/test/java/dev/amorphic/catalogue/ReadmeTest.java) | The example above, checked each time the tests run |

- **A real one:** [the first demo's catalogue](../../demos/pricing/run/catalogue.yaml), with a comment on each kind of entry
- **See it working:** `./pipeline-demo tour`, where the system reads four teams' contracts and finds the checks that add nothing
- **The rules in full:** [spec 05](../../docs/specs/05-catalogue.md)
- **Next:** [the planner](../planner/README.md), which reads the contracts and works out a recipe

# inventory: what is running now

The [catalogue](../catalogue/README.md) says what is known. That doesn't tell you what is there this morning: a step may be switched off, or a different version may have been put in its place. The inventory goes and looks.

Each time it is asked, it looks again, so its answer can't be out of date. It goes to wherever calls are sent, and to wherever a version is said to be. At each address it asks whether anything is there, whether it is well, and which version it is. It also keeps a record of what it saw, so a version that has gone is still known.

## Looking at a kitchen

Calls to `mix` stay inside the program. Calls to `bake` go to an oven that should be running version 1.1. Here is what the inventory finds on three different days:

```text
All is well
    available: pkg:kitchen/mix@1.0, pkg:kitchen/bake@1.1

The oven is switched off
    available: pkg:kitchen/mix@1.0
    not ready: pkg:kitchen/bake@1.1 (serve, http://oven) isn't answering its health check: no answer

Somebody has put the old oven back
    available: pkg:kitchen/mix@1.0, pkg:kitchen/bake@1.0
    not ready: pkg:kitchen/bake@1.1 (serve, http://oven) isn't there: pkg:kitchen/bake@1.0 answers instead
    problem: the serving version of bake is routed to pkg:kitchen/bake@1.1, but http://oven is oven-2, which runs pkg:kitchen/bake@1.0
```

- **Only what answers is available.** The [planner](../planner/README.md) is given this list, so it never plans to use an oven that is off.
- **Being well isn't enough.** On the third day an oven answers happily, but the inventory also asks *who* is there. It is the old one, so that is what counts as available, and the version we meant to use doesn't. The difference is reported as a problem.
- **One version can be in several places.** The same version of an oven may stand in London and in Paris. Each is an instance with its own web address, declared in a list, and the inventory looks at them all. If London closes, the version is still available. Without a list, it looks at the one address in the version's catalogue entry.
- **It reports, and changes nothing.** What to do about it is for a person to decide.

## Where is everything?

Whoever runs the kitchens can also say what stands where. Docker, for example, knows every program on a computer. The inventory joins that to what we know, so a question can start from a place, or from what something was made from:

```text
In Paris
    old-oven: nobody we know
    oven-7: pkg:instance/oven-paris

Made from the same drawing as oven-7
    pkg:instance/oven-paris, in pkg:place.bench/window?kitchen=main&region=paris
    pkg:instance/oven-london, in pkg:place.kitchen/main?region=london

Worth a look
    old-oven, which head-office runs, doesn't say which instance it is
```

- **A label isn't proof.** Each oven here is labelled with the instance it is. If the oven itself says something else, that is reported, and what it says counts.
- **An old answer isn't used for today.** After ten minutes with no new report, the inventory says where things were, and that it doesn't know where they are now.
- **Docker can be asked.** The kitchens here are invented. [`docker-reader`](../docker-reader/README.md) writes the same kind of report for a real computer.

## Ready to judge?

An inventory also says whether there is enough to go on. If something isn't answering, the wrong version is, or too few calls have been made since the last change, it isn't **ready**, and it says why. The first demo's [governor](../governor-core/README.md) waits until it is ready before it proposes a move.

## Where to look

| | |
|---|---|
| `Inventory`, `InventorySnapshot` | Asking, and what was found |
| `ObservedInventory` | Where the looking and comparing is done |
| `Instances` | The declared instances, and where each version can be reached |
| `Bindings`, `Binding` | The record of what was seen, and where each version stands: expected, confirmed, lost, failed or ended |
| `PlatformReport` | What one platform says is there, in the form that every platform's reader writes |
| `Whereabouts` | What those reports come to, joined to the declared instances and the places in the catalogue |
| `Planning` | Looks, then gives the planner what it found |
| `Notice` | Telling it that something is about to start, or be stopped on purpose, so that isn't taken for a fault |
| `RemoteInventory` | Asking an inventory that runs as a [service of its own](../inventory-service) |
| [`ReadmeTest`](src/test/java/dev/amorphic/inventory/ReadmeTest.java) | The first example above, checked each time the tests run. `WhereaboutsTest` checks the second |

- **See it working:** `./pricing-demo inventory`, while the first demo is running
- **Next:** [the planner](../planner/README.md), which works out a recipe from what is available

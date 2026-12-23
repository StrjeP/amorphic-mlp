# inventory: what is running now

The [catalogue](../catalogue/README.md) says what is known. That doesn't tell you what is there this morning: a step may be switched off, or a different version may have been put in its place. The inventory goes and looks.

It keeps nothing between one look and the next. Each time it is asked, it reads where calls are sent, asks each program there whether it is well and who it is, and compares the answers with the catalogue. So it can't be out of date.

## Looking at a kitchen

Calls to `mix` stay inside the program. Calls to `bake` go to an oven that should be running version 1.1. Here is what the inventory finds on three different days:

```text
All is well
    available: pkg:kitchen/mix@1.0, pkg:kitchen/bake@1.1

The oven is switched off
    available: pkg:kitchen/mix@1.0
    not ready: pkg:kitchen/bake@1.1 (serve, http://oven) isn't answering its health check: no answer

Somebody has put the old oven back
    available: pkg:kitchen/mix@1.0, pkg:kitchen/bake@1.1
    problem: the serving version of bake is routed to pkg:kitchen/bake@1.1, but http://oven is oven-2, which runs pkg:kitchen/bake@1.0
```

- **Only what answers is available.** The [planner](../planner/README.md) is given this list, so it never plans to use an oven that is off.
- **Being well isn't enough.** On the third day the oven answers happily, so it still counts as available. But the inventory also asks *who* is there, finds that it isn't the oven we meant to use, and reports that as a problem.
- **It reports, and changes nothing.** What to do about it is for a person to decide.

## Ready to judge?

An inventory also says whether there is enough to go on. If something isn't answering, or too few calls have been made since the last change, it isn't **ready**, and it says why. The first demo's [governor](../governor-core/README.md) waits until it is ready before it proposes a move.

## Where to look

| | |
|---|---|
| `Inventory`, `InventorySnapshot` | Asking, and what was found |
| `ObservedInventory` | Where the looking and comparing is done |
| `Planning` | Looks, then gives the planner what it found |
| `RemoteInventory` | Asking an inventory that runs as a [service of its own](../inventory-service) |
| [`ReadmeTest`](src/test/java/dev/amorphic/inventory/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pricing-demo inventory`, while the first demo is running
- **Next:** [the planner](../planner/README.md), which works out a recipe from what is available

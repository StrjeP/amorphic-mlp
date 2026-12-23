# present: what would this touch?

The mill rings to say that it is closing. Whose problem is that? Perhaps only the baker buys from it, but the party cake comes from the baker. This part answers that kind of question about how things stand now.

It is a small Python program, and the only part that isn't in Java. It uses [NetworkX](https://networkx.org), a library for working with things that are connected.

## Asking about the mill

It is given a list of things, and which rests on which. Here "`source` rests on `target`":

```json
{
  "directed": true,
  "graph": {
    "now": "Saturday morning",
    "kinds": { "expectation": "Expected", "who": "People", "made": "Made every week" }
  },
  "nodes": [
    { "id": "mill", "kind": "who", "label": "The mill" },
    { "id": "baker", "kind": "who", "label": "The baker" },
    { "id": "cake", "kind": "expectation", "label": "The party cake", "state": "waiting", "open": true },
    { "id": "music", "kind": "expectation", "label": "The music", "state": "waiting", "open": true },
    { "id": "bread", "kind": "made", "label": "Bread on Sundays", "standing": true },
    { "id": "menu", "kind": "made", "label": "The menu", "standing": true }
  ],
  "edges": [
    { "source": "baker", "target": "mill" },
    { "source": "cake", "target": "baker" },
    { "source": "bread", "target": "baker" },
    { "source": "menu", "target": "bread", "gone": "goes-on", "note": "without bread" }
  ]
}
```

There are two questions. The first is what the mill **touches**, however far away:

```text
What The mill touches, Saturday morning

Expected:
  The party cake: waiting (through the baker)

People:
  The baker

Made every week:
  Bread on Sundays (through the baker)
  The menu (through the baker)

Nothing is proposed about any of it.
```

The second is what we would be **without**, if it went away now:

```text
If the mill went away now, Saturday morning

These expectations couldn't be met:
  The party cake: waiting (through the baker)

These couldn't be made again:
  Bread on Sundays (through the baker)

These would go on:
  The menu, without bread

One other open expectation doesn't rest on it.
```

The two answers differ, and that is the point. The menu is touched by the mill, but it wouldn't be lost. An [expectation](../expectation/README.md) that has already been met isn't lost either.

It knows nothing about cakes or mills. Whoever keeps the records makes the list, and this part only follows the connections. It looks, and changes nothing.

## Trying it

Save the list above as `kitchen.json` in this folder. You need [uv](https://docs.astral.sh/uv/):

```bash
uv run present touches the mill --graph kitchen.json
```

## Where to look

| | |
|---|---|
| [`src/present/__init__.py`](src/present/__init__.py) | All of it, with a description of the list at the top |
| [`tests/test_readme.py`](tests/test_readme.py) | The example above, checked each time the tests run |

- **See it working:** [step 8 of this guide](../../demos/pipeline/docs/guide-work-you-dont-run.md#8-every-expectation-at-once), where a bookshop asks what it would lose without its wholesaler
- **Back to:** [all the parts](../README.md)

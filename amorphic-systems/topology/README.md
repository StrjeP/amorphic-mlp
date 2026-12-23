# topology: who actually answered

A recipe says what should happen. In a system that changes its shape, that isn't enough to explain what *did* happen. If Wednesday's bread was burnt, you need to know which oven it was in.

A **topology** is the record of one shape the system had: for each step, what was asked for, which version was used, and which program answered.

## Three days of bread

```text
Monday: pkg:topology/bread?hash=abc1e4ec...
    mix: asked for pkg:kitchen/mix@1.*, used pkg:kitchen/mix@1.0, and mixer-1 answered
    bake: asked for pkg:kitchen/bake@1.*, used pkg:kitchen/bake@1.0, and oven-1 answered
Tuesday: pkg:topology/bread?hash=abc1e4ec...
    mix: asked for pkg:kitchen/mix@1.*, used pkg:kitchen/mix@1.0, and mixer-1 answered
    bake: asked for pkg:kitchen/bake@1.*, used pkg:kitchen/bake@1.0, and oven-1 answered
Wednesday: pkg:topology/bread?hash=346648a4...
    mix: asked for pkg:kitchen/mix@1.*, used pkg:kitchen/mix@1.0, and mixer-1 answered
    bake: asked for pkg:kitchen/bake@1.*, used pkg:kitchen/bake@1.1, and oven-2 answered
```

The same thing was asked for every day. On Wednesday something else answered.

Each topology has a name of its own, and the letters and numbers at the end are a fingerprint, worked out from everything in it. (It is cut short here.) So the same shape always has the same name, and any difference gives a new one. Comparing two days is a matter of comparing two names.

A shape is written down once, however often it is used. Each run is one more line, saying when it ran, what caused it and which shape it had. Lines are only ever added, so an old answer can still be explained long after the system has changed.

## Where to look

| | |
|---|---|
| `Topology` | One shape |
| `CallRecord` | One run, and the shape it had |
| `TopologyLog` | The file they are kept in |
| [`ReadmeTest`](src/test/java/dev/amorphic/topology/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pricing-demo tour`, where every price can be traced to the program that worked it out
- **The rules in full:** [spec 03](../../docs/specs/03-topology.md)
- **Next:** [expectation](../expectation/README.md), which says whether the result was good enough

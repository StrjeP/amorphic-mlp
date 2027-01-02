# governor: when to propose a move

Somebody has to look at the evidence and say "this is ready for the next step". The governor does that. It reads what the [inventory](../inventory-core/README.md) found, looks for the first rule that fits, and proposes one move. A person approves it, or doesn't. The governor never makes a change that nobody has approved.

This is the first demo's governor. Each of the others has its own, because each decides about different things. What they share is how a decision is made and kept, which is in [approval](../approval/README.md).

## Rules anybody can read

The rules are in a file, and are tried from the top. Here are three for a kitchen with a new oven:

```yaml
rules:
  - id: hold-on-mismatch
    when: mismatch
    propose: hold
    why: The ovens disagree. Nothing moves until somebody understands why.

  - id: start-shadow
    when: serving-alone-newer
    propose: shadow-newest
    why: There is a newer oven. Compare its bread with today's before anybody eats it.

  - id: shadow-to-canary
    when: shadow-newer
    gate: 1000
    propose: canary
    weight: 10
    why: The new oven has matched enough times in a row. Let a few customers have its bread.
```

Three words need explaining. In **shadow**, a version is only compared, and nobody is given its answers. As a **canary**, it answers a few real requests: here, 10 in every 100. A **gate** is how much evidence is needed first.

This is what the governor says as the evidence comes in:

```text
A newer oven is known
    proposed: start-shadow
    why: There is a newer oven. Compare its bread with today's before anybody eats it.

400 loaves compared, all the same
    waiting: 1000 answers in a row have to match before the next move. So far 400 have (rule shadow-to-canary)

1200 loaves compared, all the same
    proposed: shadow-to-canary
    why: The new oven has matched enough times in a row. Let a few customers have its bread.
    evidence: 1200 answers in a row matched, and none differed (1000 are needed), comparing pkg:kitchen/bake@1.0 vs pkg:kitchen/bake@1.1

1200 loaves compared, and one was different
    holding: The ovens disagree. Nothing moves until somebody understands why.
    evidence: pkg:kitchen/bake@1.0 vs pkg:kitchen/bake@1.1: 1 of 1200 answers differed
```

- **It moves one step at a time,** and each step has to earn the next.
- **You can approve the whole move at once:** a few customers, then more, then everyone. The governor then makes each step itself, when that step has earned it. The approval ends when the move is finished, when one answer differs, or when you take it back.
- **One difference is enough to stop it,** however many matched. That is why the rule about disagreeing comes first.
- **It says why, every time,** including when it is only waiting.
- **It works towards what you ask for.** "Bake with gas" is kept in the record, and each proposal on the way quotes it. It still needs the evidence, and your approval. Otherwise, a higher number on an oven isn't a reason to change, if today's already does all that the newest recipe card says.
- **Nothing serves anybody until it passes the newest test cases,** where there are some. If two ovens differ on a loaf that no case asks for, it offers that loaf as one, and you say which is right.

If the system has changed since a proposal was made, approving it is refused: the evidence was about something else. And the governor may not propose moves of itself, the inventory or the catalogue. Only a person can make those.

## Where to look

| | |
|---|---|
| `RuleTable` | Reads the rules |
| `RuleGovernor` | Finds the rule that fits, and proposes. Makes the steps of a whole move that was approved |
| `Proposal`, `DecisionLog` | What is proposed, and the record of what was decided |
| `RemoteGovernor` | Asking a governor that runs as a [service of its own](../governor-service) |
| [`AskedForTest`](src/test/java/dev/amorphic/governor/AskedForTest.java) | Asking for gas, and how what has to be baked gets a better description on the way |
| [`WholeMoveTest`](src/test/java/dev/amorphic/governor/WholeMoveTest.java) | One approval for a whole move, and everything that ends it |
| [`ReadmeTest`](src/test/java/dev/amorphic/governor/ReadmeTest.java) | The example above, checked each time the tests run |

- **The real rules:** [the first demo's](../../demos/pricing/run/governor-rules.yaml), with a comment on each situation
- **See it working:** `./pricing-demo propose`, while the first demo is running
- **Back to:** [all the parts](../README.md)

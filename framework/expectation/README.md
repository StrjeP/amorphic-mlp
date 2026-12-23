# expectation: what must be true, and by when

"It ran without an error" doesn't mean that it was right, or that it arrived. An **expectation** writes down beforehand what good looks like, so that nobody has to decide afterwards. It is either **met** or **not met**.

## Waiting for a cake

There is a party this afternoon, and a cake is coming from the baker. This is what we expect of it:

```json
{
  "quality": ["iced"],
  "deadline": { "chase": "12:00", "give-up": "15:00" },
  "happy": ["deliver"],
  "unhappy": ["tell-owners", "hand-to-person"]
}
```

It must be iced. If it isn't here by 12:00, somebody should ask about it, and at 15:00 we stop waiting. The last two lines say what to do if all goes well, and if it doesn't.

Here is how the day could go:

```text
09:00, no cake yet
    waiting: nothing yet; the chase is at 12:00
12:30, still no cake
    chasing: nothing by the chase at 12:00; the owners are told
    to do: tell-owners
15:00, still no cake
    breached: nothing by 15:00: given up
    to do: tell-owners, hand-to-person
or it came at 11:00, iced
    met: arrived in time, iced held
    to do: deliver
or it came at 11:00, with no icing
    breached: iced failed on the cake
    to do: tell-owners, hand-to-person
```

(In the code, `breached` is the word for not met.)

- **Nothing arriving is noticed.** Most systems report what goes wrong. When something simply doesn't come, there is no error to report, and it is easily missed. Here, silence has a time limit.
- **There are two times, not one.** The first leaves room to do something about it.
- **Arriving isn't enough.** The cake that came with no icing was on time, and still doesn't meet the expectation.

## What else it can do

- **Wait for days, and for other people.** An expectation can stay open, with things we should be told on the way. Being told that the cake is baked doesn't count as having it.
- **Judge a new version against the old one,** such as "the same result, seven times in a row".
- **Judge answers that have no single right wording,** such as those written by an AI, on a set of cases where the right answer is known.
- **Say how a new version is meant to differ,** so that anything else that changes stands out.

## Where to look

| | |
|---|---|
| `Expectation` | What is expected, and judging one day by it |
| `OpenExpectations` | Those that stay open for days |
| `EvalGate`, `Comparison` | Judging an AI's answers |
| `Differs` | A change that is meant to be different |
| [`ReadmeTest`](src/test/java/dev/amorphic/expectation/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pipeline-demo tour order`, where a delivery is in danger days before it is due; or `./agent-demo tour`, for an AI's answers
- **The rules in full:** [spec 06](../../docs/specs/06-eval-runs-and-the-gate.md) covers judging an AI's answers
- **Next:** [delivery](../delivery/README.md), which records what arrived

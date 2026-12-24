# making: from a no to a proposal

A restaurant has a small program that knows what is in the larder. It can only be asked from inside the program that plans the menus. The head waiter would like to ask it from a tablet, which uses REST, a common way for programs to talk across a network.

[The Concierge](../concierge/README.md) finds what is already running, so it has to say no. But the kitchen has a recipe for exactly this: a REST layer that can be put in front of any small program like the larder's. This part finds the recipe, has it tried, and asks the people it concerns.

## How far will you go?

A caller can say how far the system may go to find an answer, in one word:

| Accept | You will take |
|---|---|
| **single** | One thing that is running |
| **running** | Several things joined together, if they are running already. This is what you get if you don't say |
| **known** | Something that was approved before, and has to be started |
| **new** | Something that has to be made, tested and approved first |

The head waiter doesn't say. So nothing is done, but the no isn't the end of it:

```text
no: nothing that can be used now meets pkg:kitchen/larder, asked over REST
    it could be pkg:kitchen/larder@1.0?lang=java, made into something that is asked over REST by following pkg:recipe/over-rest@1.0
    to have that, ask again and accept new
```

The head waiter asks again, and accepts something new:

```text
proposed, as larder-over-rest-1.0
    head-waiter asked for pkg:kitchen/larder, over REST, and nothing running can answer
    the same questions, asked both ways: 3 of 3 the same
    it needs 128 MB of memory and 0.35 of a processor
    it may take up to 3 minutes to start
    waiting for head-waiter
        would own what is made from it, and pay for it
    waiting for larder-team
        owns pkg:kitchen/larder@1.0?lang=java, which anybody who can reach this could ask over REST. Nothing checks who is asking
```

- **It was tried before anybody was asked.** The larder's owner keeps questions beside it, some of which it should refuse, and samples for it to work with. They were put to the larder itself, and through [the REST layer](../front/README.md). If one answer had differed, nothing would have been proposed.
- **Two people are asked, for two reasons.** The head waiter would own what is made, and pay for it. The larder's team has to agree because more people could ask their program.

## Who can agree

```text
the system, as larder-team: refused: the system proposed it, so it can't agree to it as well
Ana, as head-waiter:        recorded, and still waiting for larder-team
Ana, as larder-team:        refused: Ana has already agreed, and somebody else has to as well
Kim, as larder-team:        recorded, and pkg:catalogue/kitchen change 9 adds pkg:recipe/larder-over-rest@1.0

the head waiter asks again, and accepts known:
not running, but pkg:recipe/larder-over-rest@1.0 is approved, and you may start it
    it needs 128 MB of memory and 0.35 of a processor
    it may take up to 3 minutes to start
```

Now the recipe is in [the catalogue](../catalogue/README.md), and nobody has to work it out again.

- **If the terms change, everybody is asked again.** An approval is for what was shown. If the larder gets another owner, it is tested and proposed afresh.
- **If somebody says no, it isn't proposed again.** Whoever asks later is told who turned it down, and why.
- **One team may have both reasons.** If the larder's own team asks, one person answers for it.

## What it doesn't do yet

Nothing is started. The command for that is the next step of [the plan](../../docs/parts-plan.md). It also takes people at their word: nothing here checks that Kim is Kim.

## Where to look

| | |
|---|---|
| `Making` | Asking, agreeing, taking it back and turning it down |
| `Reply` | What a caller can be told |
| `Tests`, `FrontTests` | What says whether it passed, kept apart from what proposes it |
| `Listing` | All of it in words, as above |
| `Accept`, in [`concierge`](../concierge/README.md) | The four words |
| [`ReadmeTest`](src/test/java/dev/amorphic/making/ReadmeTest.java) | The examples above, checked each time the tests run |

- **The rules in full:** [spec 09, sections 4 and 6](../../docs/specs/09-answers-made-of-parts.md)
- **Next:** [approval](../approval/README.md), which keeps who agreed and what they saw

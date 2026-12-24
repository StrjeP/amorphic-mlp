# making: from a no to something that runs

A restaurant has a small program that knows what is in the larder. It can only be asked from inside the program that plans the menus. The head waiter would like to ask it from a tablet, which uses REST, a common way for programs to talk across a network.

[The Concierge](../concierge/README.md) finds what is already running, so it has to say no. But the kitchen has a recipe for exactly this: a REST layer that can be put in front of any small program like the larder's. This part finds the recipe, has it tried, and asks the people it concerns. Once they agree, it can be started, and replaced when it is out of date.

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
    it would be asked with GET /larder?shelf=...
    it needs 128 MB of memory and 0.35 of a processor
    it may take up to 3 minutes to start
    waiting for head-waiter
        would own what is made from it, and pay for it
    waiting for larder-team
        owns pkg:kitchen/larder@1.0?lang=java, which anybody who can reach this could ask over REST. Nothing checks who is asking
```

- **It was tried before anybody was asked.** The larder's owner keeps questions for it. They were put to the larder itself, and through [the REST layer](../front/README.md). If one answer had differed, nothing would have been proposed.
- **Two people are asked, for two reasons.** The head waiter would own what is made, and pay for it. The larder's team has to agree because more people could ask their program.

## Who can agree

Each of the two answers with a command, `making approve` or `making decline`. `making waiting` shows them what is proposed, as above.

```text
the system, as larder-team: refused: the system proposed it, so it can't agree to it as well
Ana, as head-waiter:        recorded, and still waiting for larder-team
Ana, as larder-team:        refused: Ana has already agreed, and somebody else has to as well
Kim, as larder-team:        recorded, and pkg:catalogue/kitchen change 9 adds pkg:recipe/larder-over-rest@1.0

the head waiter asks again, and accepts known:
not running, but pkg:recipe/larder-over-rest@1.0 is approved, and head-waiter may start it
    it needs 128 MB of memory and 0.35 of a processor
    it may take up to 3 minutes to start
```

Now the recipe is in [the catalogue](../catalogue/README.md), and nobody has to work it out again.

If the terms change before both have agreed, everybody is asked again. If somebody says no, it isn't proposed again, and whoever asks later is told why.

## Started, and found

**The system never starts anything.** Ana does, with a command, and says where today's stock list is. Then anybody who asks for the larder over REST is sent there:

```text
started: pkg:instance/larder-over-rest-1.0-1
    made from pkg:recipe/larder-over-rest@1.0, for head-waiter
    at http://localhost:8091

the chef asks for the larder over REST:
use pkg:kitchen/larder@1.0?lang=java: GET http://localhost:8091/larder
    it is the one serving now, inside what was made from pkg:recipe/larder-over-rest@1.0

GET http://localhost:8091/larder?shelf=top
{"shelf":"top","has":["honey"]}
```

It is a program of its own, with the larder inside it. The command starts only what was approved, only for whoever asked for it, and only one of each.

## Made again

Later, a fault is corrected in the REST layer, and its owner publishes a new version of the recipe. The command `making propose` finds what was made from the old one, tries the larder with the new one, and proposes it to the same two people. Once both have agreed, Ana starts it:

```text
out of date: pkg:instance/larder-over-rest-1.0-1
    made from pkg:recipe/larder-over-rest@1.0, for head-waiter
    at http://localhost:8091
    it was made from pkg:recipe/over-rest@1.0, and there is a pkg:recipe/over-rest@1.1

started: pkg:instance/larder-over-rest-1.1-1
    made from pkg:recipe/larder-over-rest@1.1, for head-waiter
    at http://localhost:8092
stopped: pkg:instance/larder-over-rest-1.0-1, since pkg:instance/larder-over-rest-1.1-1 takes its place
```

The old one is stopped only when the new one answers, so there is always one to ask. A new version of the larder is handled in the same way, once it is in use.

## Good to know

- **It can only be reached from the same computer.** A real tablet would need it to be opened to the network, which isn't built.
- **Asking has no command yet.** The head waiter's first question comes from a program. Everything after it can be done with commands.
- **Everybody is trusted.** That is a decision for this first version, and the full one will need people to identify themselves. Nothing checks that Kim is Kim, so anybody who can run the commands could give both names.
- **The amounts aren't enforced.** Java is told to keep its data within half of the memory, and nothing stops the program from going over the whole.

## Where to look

| | |
|---|---|
| `Making` | Asking, agreeing, turning it down, and finding what is newer |
| `Running` | Starting, stopping, and replacing |
| `Programs` | How each one is run, whether to use it or only to try it |
| `Main` | The command. `./gradlew :making:installDist` builds it, and `framework/making/build/install/making/bin/making help` says what it can do |
| `Reply` | What a caller can be told |
| `Tests`, `FrontTests` | What says whether it passed, kept apart from what proposes it |
| [`ReadmeTest`](src/test/java/dev/amorphic/making/ReadmeTest.java) | The examples above, checked each time the tests run |

- **The rules in full:** [spec 09, sections 4, 6 and 8](../../docs/specs/09-answers-made-of-parts.md)
- **Next:** [approval](../approval/README.md), which keeps who agreed and what they saw

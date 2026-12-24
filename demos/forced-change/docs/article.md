# Patched by Friday: What the Forced Change Demo Shows

![Five demos, each building on the others](../../../docs/articles/images/series/series-patched.svg)

On Monday a notice arrives. A library, a ready-made piece of software that your services are built from, has a security hole, and everything that contains it must be patched by Friday. The fix renamed some of the ways the library is called, so the code of each service has to change as well. An AI could make those changes for you. A year later an auditor asks what it changed, who approved it, and on what evidence. Can you say?

This demo is about being able to. What you will see:

- **The change is written once.** An AI writes it as a short set of rules, and ordinary software applies those rules to each service. The same rules on the same code always give the same result.
- **That makes the change an asset.** It can be read before it is used, corrected in one place, and run again later to check what was done.
- **An asset can be governed.** A named person approves each version before it is used, and the record keeps that name, the evidence behind each patched service, and the reason if a version was withdrawn. In a heavily regulated environment, that is much of what an auditor asks for.
- **The change is still not trusted.** Every patched service is compared with the old one on the same requests before it takes over, however close the date is.
- **One catch protects every service.** A wrong answer caught in one service leads to the same fault in another, which had passed its checks and been in use for a day.

It did not save the AI any work. Writing the rules took more of it than changing four small services one at a time would have.

To watch it happen, run `./forced-change-demo tour` from the top of the repository, and then `tour caught`, `tour friday` and `tour show`. Each takes about two minutes, and they need Java 21, curl and jq. The shop, the library and the notice are made up, though the hole is really in the library's code and can be tried. The AI's work is real and was recorded beforehand, so running the demo asks no AI and costs nothing.

In the other demos, waiting is safe: when the evidence is not there, the old version carries on. Here the old version is the danger, and every day of waiting has a cost.

## You have just taken charge

A shop runs on six small services. They all work, and nobody wants to touch them. On Monday a notice arrives: `tidy-dates` 1.4, a library that reads dates, can be kept busy by a very long one: 30 digits take it half a minute, and each digit more takes about twice as long. Everything that contains it must be patched by Friday.

You want three things: every service patched in time, or a person knowingly accepting the one that is not; nobody given a wrong answer by the patch; and to be able to show afterwards exactly what was changed, and why.

## Finding it

A build is a service made ready to run. Every build here carries a record of what is inside it, so the question is answered from what is running. Five of the six services contain the library. One of those, `labels`, has it inside a supplier's library, where a list of what your own code uses would not show it.

## The change, written once

The usual choices are to change each service by hand, or to ask an AI to change each one. Either way there are four separate changes to read, and asking the AI again may give a different answer.

Here the AI is given the library's release notes and one service, and it writes a **rewrite**: rules for [OpenRewrite](https://docs.openrewrite.org/), an open source tool that changes Java code.

![The AI writes the change once, and plain software applies it](images/written-once.svg)

This is the part of the demo I find most useful. The AI does what it is good at, working out what has to change, and its answer is written down in a form that no longer needs it. The rules are short enough to read, and they contain no program, since the demo refuses a rewrite that does. Before use they are tried on examples, including code that must be left alone, which the demo calls proving the rewrite.

Passing those checks is not permission. A person reads the rules and approves them by name, and until then the demo refuses to use them anywhere. The approval covers one version only.

`delivery` was written by somebody else and calls the library in another way. The same rules patched it correctly.

## A close date does not lower the bar

A rewrite that has been proved still says nothing about whether `checkout` gives the right answers. So there are two proofs, and neither stands in for the other:

| | What it shows | How often |
|---|---|---|
| **The rewrite** | It makes the intended change to code | Once for each version |
| **The patched build** | This service still gives the right answers | Every time, for every build |

Each patched build runs beside the old one, is sent the same requests, and takes over only after 100 comparisons with no difference. `gift-cards` is asked about six things a day, so that would take nearly three weeks. The answer is to gather the evidence faster, by sending it earlier requests again, and the bar stays where it is.

## Caught on Thursday

`returns` decides at the till whether something may be brought back. Its patched build passed every test it was given, and then disagreed with the old one on 12 of Thursday's 30 requests.

![One receipt, read two ways](images/two-ways.svg)

The old library reads `02/03/2027` with the day first. The fixed library tries the month first, and its release notes do not say so. (The library was made that way on purpose, for this story.) No customer was refused, because the old build was still the one answering.

The **governor**, the part of the system that weighs the evidence and proposes what to do, holds the build back. It puts the two costs beside each other: one more day with the hole open, or a different answer to about 12 in every 30 requests. A person then says which answer is right.

## One catch, every service

The fault was in the rules, so every service they had patched is in doubt. The rewrite is withdrawn, with the reason kept. The AI is told what its rules missed, and writes the next version, which reads a person's date with the day first. It needs an approval of its own, since the first one does not carry over. Then it goes back over all four services, starting from their original code.

![One correction, run over every service again](images/one-catch.svg)

Two services come out exactly as they were, to the last byte, so there is nothing to test again. `gift-cards` does not. It had the same fault and had been in use since Wednesday, having passed its 100 comparisons. Nobody had yet shown it a card that could reveal the fault, and sooner or later somebody would have.

Tools already exist that propose a new version of a library and run your tests against it. Here the tests passed. What found the second fault was knowing where the same change had been used.

## The one that cannot be patched

By Friday only `labels` is left. Its supplier has no fix yet, so there are three ways out, and a person chooses:

| Way out | The hole | What it costs |
|---|---|---|
| Go back to an older version, from before the supplier's library | closed | 9 of the day's 80 labels are written by hand |
| Turn it off | closed | all 80 are written by hand |
| Accept the risk until a date | **still open** | nothing by hand |

The older version has to earn its place like any other build. An accepted risk has a name and an end date, and covers only the build that was looked at. When the date passes, the governor asks again, so nobody has to remember.

## Showing what was done

Some time later, somebody asks what the AI changed. Asking it to make the change again would prove little, because it might answer differently. The rewrite can be run again.

`./forced-change-demo audit` takes each rewrite as it was logged, applies it to the original code, and compares the build with the one written down at the time. All eight uses give the same build, byte for byte. Trying the hole again is simpler still: the old builds never answer, and every one now running refuses the long date at once. The audit also checks that everything now running is either a version of our own code, or that code changed by a rewrite that anyone can read. If somebody alters one word in a recorded rewrite, it names the services that no longer match. If somebody edits a patched service by hand, the demo refuses to start.

This matters most where changes are regulated. An auditor wants to know what changed, who approved it, and on what evidence. There are two approvals to show: one for the rules, before they were used, and one for each build, before it took over. Here those answers are recorded as the work is done, and the change itself can be run again to confirm them.

## What it cost

An AI's work is measured, and charged for, in tokens, which are pieces of the text it reads and writes.

| | Tokens |
|---|---|
| Writing the rewrite, both versions | 19,162 |
| Using it, eight times | 0 |
| Changing the four services one at a time | about 5,340 |

The last figure is partly an estimate: the AI's change was recorded for two of the four services, and the other two are taken as their average. With many more services the balance would tip the other way, but that is not shown here.

The cheaper way also has a problem. The AI made the change to `returns` by itself as well, with the same fault, and correcting it there would have said nothing about `gift-cards`.

## What carries over, and what is new

| | The other demos | Patched by Friday |
|---|---|---|
| What starts a change | Something we want, or see coming | Somebody else's notice, with a date |
| What waiting costs | Little: the old version is fine | Another day with the hole open |
| What the AI makes | An answer, or a piece of code | A change that can be applied again without it |
| What earns trust | A version | Each build, even when its version has not changed |

The planner, the part of the system that works out how to get something done, plays its usual part with a different kind of goal. It is given a fact about the whole system, that nothing running contains the old library, and works out the steps to make it true.

## What it does not show yet

- **The records are not signed.** The audit holds the rewrites, the builds and the code to each other, but it takes their word for who approved what. Change a name in the record, and nothing notices.
- **Anyone can approve.** The demo records the name it is given, and does not check who that is or whether they are allowed to. A regulated team would need both, and perhaps different people for the rewrite and for the builds.
- **Live comparison only catches what live requests contain.** `gift-cards` met the bar with a fault inside it. The demo now asks for a case that tells the old build from the new, as advice and not as a rule.
- **The services are tiny,** and the library was made for the story. A real upgrade would need more rules, and perhaps some that rules alone cannot express.
- **One model, recorded once.** Another might write a better rewrite, or a worse one.
- **The order ignores business value.** Services that customers use are patched first, then those for staff and the warehouse. It could instead be prioritised by what each one contributes to the business.
- **The supplier never sends its fix,** so the story ends with the choice about `labels`.

## Where it leads

Much of the worry about AI writing code is that nobody can say afterwards what it did. Keeping the AI's work as something that can be read, versioned, withdrawn and run again answers part of that, and it suits any change that has to be made the same way in many places. Signing the records would be a natural next step.

To do each step yourself, follow [the guide](guide.md). [The demo in detail](details.md) has every command and file.

This is the last of the five demos. [The map](../../../docs/README.md) says what else there is to read, and the wider argument is in [The Governor: Letting Evidence Reshape a System](../../../docs/articles/the-governor.md).

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the first draft of this article. I find it a welcome way to accelerate things.

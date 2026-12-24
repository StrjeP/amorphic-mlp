# Deep dive: why each step works

[The demo's page](../README.md) tells the first story in short, and `./forced-change-demo tour` shows it happening. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

It covers the first story, Monday to Wednesday. The rest of the week is in [the article](article.md).

## The hole

The library, `tidy-dates` 1.4, reads dates. A very long one keeps it busy: each digit more takes about twice as long. A date of 60 digits would take hundreds of years, and the service could do nothing else meanwhile.

The library was made for this demo, but the hole is really there. `./forced-change-demo hole checkout` tries it on copies of the service, so the one in use isn't touched. The old one is stopped after three seconds with no answer. A patched one says at once that the date is too long.

## Knowing what is inside

A service made ready to run is called a **build**. When a build is made, what went into it is written inside it: its own code, the libraries, and who supplied each one. So the notice can be compared with what is running.

That is how the library was found in `labels`. The shop's own code there never mentions it. It came inside a library bought from a supplier, and somebody searching the shop's code would have missed it.

The shop can't change a supplier's code, so `labels` can't be patched this way. It waits for Friday.

## The plan for the week

The part of the system called the **planner** was given the goal, that nothing running contains the old library. It looked for the way that needs least work from the AI. It chose to have one set of rules written, and to use it four times. Nobody told it to. The services that customers use come first.

## Why rules, and not new code

The set of rules is called a **rewrite**. It is written for [OpenRewrite](https://docs.openrewrite.org/), an open source tool that changes Java code.

![The AI writes the change once, and plain software applies it](images/written-once.svg)

The AI does the part that it is good at, which is working out what has to change. After that it isn't needed. This gives you three things:

- **You can read it.** The rules hold no program, and the demo refuses any that do.
- **It can be corrected in one place.** A fault in the rules is put right once, for every service.
- **It can be checked later.** Run it again on the same code, and it gives exactly the same build.

## Why you approve twice

You approve the rules, and later you approve each patched service. These are different questions:

| | What it shows | How often |
|---|---|---|
| **The rules** | They change the code as they should | Once for each version |
| **The patched service** | It still gives the right answers | Every time, for every service |

**The rules are tried before you see them.** Two examples come out as they should. Two others, which must be left alone, are left alone. Running the rules a second time finds nothing more to do. The demo calls this **proving** them.

That isn't permission. Try to use them before you have approved them, and the demo refuses:

```text
demo: pkg:rewrite/tidy-dates-upgrade@1.0 is proved, and a person must approve it before it is used
```

**The patched service is on trial.** It is sent the same requests as the old one, and only compared. Try to use it before it has been compared, and the demo refuses again:

```text
demo: The patched build of checkout hasn't earned it: 0 of 100 requests compared
```

## Why the date doesn't lower the bar

`delivery` gets 40 requests a day, and 100 are needed. Lowering the number would be quicker, but it would mean knowing less on the very day when there is no time to put a mistake right.

So the evidence is gathered faster. Requests that were sent earlier are sent again to both, which is called a **replay**. Each one is counted once.

This has a limit. A replay can only show what those requests happen to ask. In the rest of the week, one service passes its 100 comparisons with a fault inside it.

## What it cost

An AI's work is measured, and charged for, in **tokens**, which are pieces of the text it reads and writes. Writing these rules took 4,207. They are corrected on Thursday, which takes 14,955 more.

Changing the four services one at a time would have taken about 5,340. So this way was the dearer one in a shop this small, and the demo doesn't claim otherwise. What you get for it is one change that can be read, corrected once, and checked by anyone. (That figure is partly an estimate: two of the four changes were recorded, and the other two are taken as their average.)

## Where next

- [The article](article.md): the larger ideas, the rest of the week, and what the demo doesn't show yet
- [The guide](guide.md): do each step yourself
- [The details](details.md): every command and file

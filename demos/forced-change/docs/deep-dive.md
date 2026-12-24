# Deep dive: why each step works

[The demo's page](../README.md) tells the four stories in short, and [the stories in full](stories.md) has every step. This page explains why each step is there, and what it is called in the code and the other documents. There is nothing to run.

The larger ideas are in [the article](article.md).

## The hole

The library, `tidy-dates` 1.4, reads dates. A very long one keeps it busy: each digit more takes about twice as long. A date of 60 digits would take hundreds of years, and the service could do nothing else meanwhile.

The library was made for this demo, but the hole is really there. `./forced-change-demo hole checkout` tries it on copies of the service, so the one in use isn't touched. The old one is stopped after three seconds with no answer. A patched one says at once that the date is too long.

## Knowing what is inside

A service made ready to run is called a **build**. When a build is made, what went into it is written inside it: its own code, the libraries, and who supplied each one. So the notice can be compared with what is running.

That is how the library was found in `labels`. The shop's own code there never mentions it. It came inside a library bought from a supplier, and somebody searching the shop's code would have missed it.

The shop can't change a supplier's code, so `labels` can't be patched this way. It waits for Friday, and for a person to choose.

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

This has a limit. A replay can only show what those requests happen to ask. As you will see below, one service passed its 100 comparisons with a fault inside it.

## Holding one back with a day to go

On Thursday the patched `returns` answers 12 of 30 requests differently. The part of the system that weighs the evidence and proposes what to do is called the **governor**. It holds the service back, and puts the two costs beside each other:

- **Waiting:** the hole stays open one more day, on a service that gets 30 requests a day.
- **Letting it go:** a different answer to about 12 in every 30 requests.

It can say that the two differ, but not which is right. A new version is sometimes different because it is better. So a person decides.

![One receipt, read two ways](images/two-ways.svg)

The library was made this way on purpose, for this story.

## What becomes of the old rules

They are **withdrawn**, and nothing can use them again. The record keeps the reason: the receipt, the two answers, and which one was right.

The requests that caught the fault become tests. Every later version of `returns` must get them right.

The AI is told what its rules missed, and writes the next version. That one is tried on examples too, and it needs an approval of its own. You said yes to the old rules, and these are different.

## Finding the fault nobody had met

`gift-cards` had been compared on 120 requests, and none was answered differently. Comparing more of the same requests would never have found the fault. Every card ran out on the last day of a month, and there is no month 28, 30 or 31 to mistake it for.

What found it was knowing where the same rules had been used. So the corrected rules are run over every service again, starting from its original code:

![One correction, run over every service again](images/one-catch.svg)

In the picture, a **rewrite** is the set of rules.

`checkout` and `delivery` come out the same as before, to the last byte. They only read dates written by computers, which always put the year first, so the corrected rule doesn't touch them. What was shown about them still holds, and there is nothing to test again.

`gift-cards` comes out different. Nothing yet shows why that matters, so one more request is added: a card good until 01/04/2027, shown on 4 March. The one in use says that it has expired. The corrected one accepts it.

You would have to think of that request, or know to look. The demo advises it, and doesn't insist on it.

## Three ways out, and no advice

The governor lays out the ways out for `labels`, and says what each would cost. It doesn't pick one. It can count the labels that somebody would write by hand. It can't say how much an open hole matters to you, or whether the warehouse has anybody to spare.

The count is taken from the day's requests, so it changes. Going back to the older version leaves 9 labels to write on Friday, and 20 on the Monday after.

## Trusting the older version

The older version of `labels` is from before the supplier's part was added. It has no hole, but it isn't trusted just because it was once in use. It has to earn its place like a patched one.

So it is sent the same requests all week, and compared. By Friday that is 325 of the requests that it can do, and none was answered differently. When it can't print a label, it says that somebody must write it by hand. That counts neither for it nor against it.

## Accepting a risk

The hole stays open, so accepting it is made hard to do carelessly:

- **It has a name.** The record says who accepted it.
- **It covers one version.** If `labels` changes, what was accepted no longer applies.
- **It has a date, and soon.** The most is 14 days, a number chosen for this demo and kept in [a settings file](../run/gate.yaml). Ask for longer, and the demo refuses:

```text
demo: A risk is accepted for 14 days at most, so until 2027-03-19 at the latest
```

When the date passes, `labels` isn't turned off. It goes on working, and the governor asks again every day until somebody chooses.

In this story the supplier never sends its fix, so it ends with your choice.

## What the check can and can't tell

Making every change again and comparing is called the **audit**. It works because the rules need no AI. The same rules on the same code give the same build, to the last byte, whoever runs them and whenever.

It takes the rules as they were recorded, and each service's original code. It compares each build with the one written down that week. Then it looks at what is in use now. Everything must be your own code, or your own code changed by rules in the record.

This is what it does if somebody tampers with a run:

| What is altered | What happens |
|---|---|
| A word in the recorded rules | The audit names every service that no longer matches |
| A patched service's code, by hand | The demo refuses to start, and says which service has changed |
| Who approved the rules | **Nothing notices.** The new name is shown as if it were true |

The last one is a real gap. The records aren't signed, so the audit can prove what was changed, but it has to take the record's word for who allowed it. Nor does the demo check that the person is who they say.

The hole itself needs no records. Asking the services in use for the very long date shows that it is closed, whatever anybody wrote down.

## What it cost

An AI's work is measured, and charged for, in **tokens**, which are pieces of the text it reads and writes. Writing these rules took 4,207. They are corrected on Thursday, which takes 14,955 more.

Changing the four services one at a time would have taken about 5,340. So this way was the dearer one in a shop this small, and the demo doesn't claim otherwise. What you get for it is one change that can be read, corrected once, and checked by anyone. (That figure is partly an estimate: two of the four changes were recorded, and the other two are taken as their average.)

## Where next

- [The article](article.md): the larger ideas, and what the demo doesn't show yet
- [The guide](guide.md): do each step yourself
- [The details](details.md): every command and file

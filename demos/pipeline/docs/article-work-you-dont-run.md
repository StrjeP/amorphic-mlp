# Work You Don't Run: The Data Pipeline Demo's Second Story

You order books from a wholesaler. They say 160 copies are on their way, and send a bill for 160. The box holds 159. Did the order arrive?

Most of what is expected of us depends on somebody else. A supplier sends a file, a wholesaler delivers, an accountant returns a figure. You cannot see inside their work or do it again for them, and you are still the one expected to deliver. This story is about following work like that, for as long as it takes.

In the first story, [Reshaping the pipeline](article.md), every step of the nightly job was ours. It ran in our app, that night, and it reported what it did. Much of the work a business depends on is nothing like that.

What you will see:

- **What is expected stays on record until it is met:** what was asked, of whom, by when, and what has been heard since. That can take weeks, through every nightly run and restart.
- **Trouble shows while there is still time to act.** The dates are worked back from the day something is due, so on Monday you know that Friday cannot be met.
- **Being told is not the same as knowing.** The wholesaler said 160 copies, and we counted 159. Both are recorded, and only the count can settle it.
- **How the work is going is kept apart from whether it will be done in time.** Work can be going well and still be too late, and it can fail while there is time to do it again.
- **What an expert returns can be checked without being the expert.** The accountant's figures went back once, because they were worked from a number that we had not sent.
- **A new request does not need a new pipeline.** A monthly report was made in one step, from data that was already kept.

To see it, run `./pipeline-demo tour partners` from the top of the repository. It takes about eight minutes (`./pipeline-demo tour order` tells just the wholesaler's part, in about two), and needs Java 21, curl, jq, python3 and [uv](https://docs.astral.sh/uv/). The [step-by-step guide](guide-work-you-dont-run.md) goes through the same story by hand. The shops, the books and the people outside are made up, the days are simulated, and everything that goes wrong was planted. Everyone outside is played by a program of its own, which sees only what is posted to it, so our app can know nothing beyond what it is sent.

## You have just taken charge

You look after a service for six shops, and the shops now sell books. Two publishers, Quillmark and Tern and Thistle, send lists of new and withdrawn titles. A wholesaler takes a week to deliver. An accountant works out the VAT, the tax on what each shop sells.

You want four things: to know what is expected and of whom, to hear of trouble while something can still be done, to believe what you are told only once it has been checked, and to answer a new request from data you already have.

## An outcome, and what done properly means

Two words carry this story. An **outcome** is what you want to be true: there are enough copies of a popular book in every shop. An **expectation** says what done properly means, by when, and what to do otherwise. Both hold whoever does the work. What changes is how closely the work can be followed:

| Who does the work | What we can see |
|---|---|
| Our own steps | Every step and every check |
| The wholesaler | Confirmed, sent, delivered: what they choose to tell us, and then our own count |
| The accountant | Taken, then returned, with nothing in between |
| The publishers | That a file came |

In the first story an expectation lasted for one night. Here it stays open for days or weeks. Each one is a record of what was asked, when, and every message since, and where it stands is read back from that record.

## An order that outlives the night

By the first Friday in February *The Long Letter* is running low in four shops. The **governor**, the part of the system that proposes what to do next, proposes buying 240 copies. It spends money, and the shops will expect the books, so a person approves it.

The shops expect only one date, which is Friday the 12th. The others are worked back from it: counted in by Friday, so sent by Wednesday, so confirmed by Monday. Silence on Monday is then something the system can notice.

This will take a week, and anything can happen in a week. So the tour stops the app dead and starts it again. The order is still being followed, and the wholesaler has been asked only once, because the order was written down, with a number of its own, before it was sent.

## In danger before it is late

On Monday the wholesaler confirms 160 copies for Friday, and the other 80 two weeks from now. Nothing is late and nothing has failed. Friday can no longer be met, though, and the system says so that morning, with two ways out:

| Way out | What it costs |
|---|---|
| Give the shops a new date for the last 80 | Ten more days, and no more money |
| Buy the 80 from another wholesaler | £96.00 more, and Friday stands |

![One expectation becomes two orders, before anything is late](images/work-you-dont-run/two-orders.svg)

The system can lay out the choice, and it has no way of knowing which matters more to you. You choose, and the tour follows your answer.

Either way, one expectation becomes two orders. The outcome has not changed, since the shops still need the books. The expectation has been revised, and the record keeps what it was, why it changed and who agreed.

## Noticing what did not happen

On the same Monday, Quillmark's list does not arrive. No step failed, because no step of ours makes that list. There is no error to find anywhere.

What notices is the expectation. On Tuesday morning the system says which list is missing, from whom and since when, and asks for it again. The night's work goes on with last week's list, and anything made from that list says how old it is. The new one arrives on Thursday.

## Told, and known

Later that week the wholesaler says that 160 copies have been sent, and invoices for all 160. On Friday the box is opened, and 159 are counted.

![Told, and known: only the count meets the expectation](images/work-you-dont-run/told-and-known.svg)

It would be easy to let "sent" close the order, and many systems do. Here what an outsider says moves an expectation along and can never meet it. Only something we have checked can do that. One copy short is near enough by the rule we set, so the expectation is met, and the record holds both numbers. That turns out to matter.

## Checking the work of an expert

After February ends, the month's sales and purchases go to the accountant. What comes back is something we could not have made. Printed books carry no VAT, greetings cards do, and what each shop paid on its own costs comes off.

We cannot check the accountant's judgement. We can check what it was worked from, and whether it adds up. For Leeds the purchases came back as £191.60, where we had sent £186.81. The accountant had used the wholesaler's invoice, and the copy that was never in the box was one of Leeds'. The figures go back with that single line, and return correct two working days later.

They are published with two names behind them: ours for the totals, and the accountant's for the VAT. The demo never works out the VAT itself, not even to compare, and a person sends each return.

I think this carries over to any work that is handed to an expert, whether that is a person, another company or a model. You may not be able to judge the answer, and you can still insist that it was worked from what you sent.

## Two questions, kept apart

By now there have been several kinds of trouble, and one list of states could not describe them all. The system asks two questions of everything it follows, and each answer has states of its own:

| The question | Its states |
|---|---|
| How far has the **work** got? | New, started, running, complete, and then success or failed |
| Will the **expectation** be met? | On track, in danger, late, and then met, not met or called off |

![Two questions: how far has the work got, and will the expectation be met?](images/work-you-dont-run/two-questions.svg)

They move separately. On that Monday the wholesaler was getting on with our order, and the expectation it served was in danger. When the VAT came back wrong the work had failed, and the expectation was still on track, because there was time to do it again. Work can also succeed too late to meet its expectation.

Complete and success are different states for the same reason that told and known are. Complete is the other side's word, or the thing itself arriving, and success is what our own check then found. Nobody outside can tell us that their work succeeded.

How many of the states we see depends on who does the work. Our own steps show every one. A publisher's list goes from started to complete, and we never see it running, because nobody tells us. The system shows that gap as a gap, and does not guess what happened in it.

`./pipeline-demo progress` shows every expectation this way, and with a name after it, such as `progress BK-017-1`, it tells the story of one, day by day.

## A new request, and no new pipeline

A site that ranks books asks how many copies of each were sold in the month. The usual answer is another pipeline that reads a month of files again, cleans them and adds them up.

Here the **planner**, the part of the system that works out how to get something made, is told what is kept already. The sales by book for each night are there, because the shelves needed them, and the record shows that every night was checked. Its plan has one step and reads none of the shops' files. The report covers 46,511 copies of 360 books.

This is also our data going to somebody outside, so what may leave is part of what done properly means: the month, the book and the number of copies, and never a shop or a customer. A person agrees before anything goes, and it is checked again at the door. One shop has not agreed, so its sales are not in the count.

## Asking about now

The last capability is a question that nobody could have answered from any one screen. Quillmark withdraws *A Second Orchard* three days after we ordered 240 copies of it. What does that touch?

The system works out a map of the present from its records: every expectation, order, shelf and figure, and what each one rests on. The answer names six shops' shelves, one open order, the expectation that order serves, and the month's figures. Only the order needs anything doing, and the governor proposes cancelling it while the wholesaler still can.

The same map answers a harder question: **if the wholesaler went away now, which expectations could not be met?** It names the ones that are open today, and those that could not be made again.

## What carries over, and what is new

| | Reshaping the pipeline | Work you don't run |
|---|---|---|
| Who does the work | Our four teams | Us, and several people outside |
| What is followed | One report, and how it is made | Every expectation, and what each one waits for |
| How long an expectation lasts | One night | Days or weeks |
| What meets it | Our own steps' checks | Facts we have checked, kept apart from what we were told |
| How progress is shown | Whether the report came in time, and right | The work's states, beside the expectation's |
| When it is in danger | Wait, or go back to the old pipeline | Ask again, change the date, split the order, or call it off |
| A new request | A new version of the report | A new outcome, from data already kept |

The governor plays the part it has in every demo. It proposes from the evidence, a person approves whatever spends money or changes an expectation, and each decision is recorded with what it rested on.

## What it does not show yet

- **The people outside are played by a program,** and their files are simple. Real partners bring passwords, message formats and far stranger replies.
- **Silence is noticed only by the dates we set.** If the accountant went quiet after saying that they had our totals, we would not ask again until the end of the month.
- **Part of a delivery counts as failed.** A box with too few books shows as failed work until the rest arrives.
- **Some of the map is written by hand.** What each outcome is worked out from is listed in a file, where it could be read from the recipes.
- **Not every order has a way out.** If nothing at all could come in time, the system would say so and offer no choice.
- **Each expectation is followed on its own.** Choosing between two when only one can be met is a different problem.
- **None of it is tax advice,** and nothing is filed or paid.

## Where it leads

A nightly pipeline that is entirely yours is the easy case, and it is where most monitoring stops: it watches steps, and work done elsewhere has no steps to watch. Following the expectation covers both. The same record holds whether the work is done by our code, by a wholesaler, or by an agent that takes a week.

It also gives a different first question for the morning. A dashboard can say that everything is running. This says what is expected, of whom, and what has been checked.

The plan is [docs/history/pipeline-partners-plan.md](../../../docs/history/pipeline-partners-plan.md). The third story, [One late file](article-one-late-file.md), follows what happens when several of our own pipelines rest on each other and one file is late.

## A note on LLM assistance

These are my own ideas, realised through discussion and improvements suggested by Claude, who also wrote the first draft of this article. I find it a welcome way to accelerate things.

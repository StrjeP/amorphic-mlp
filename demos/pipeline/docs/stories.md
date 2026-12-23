# The stories in full

[The demo's page](../README.md) tells each story in a few lines. Here are the second to the sixth in full: what each one shows, the set-up, and what happens. The first is short enough to be on the page already.

For why each step works, read [the deep dive](deep-dive.md).

## 2. Four teams

### What it shows

- **Waste builds up between teams.** Four of the nine steps check what an earlier step has already made sure of.
- **Work can be combined across teams.** Three teams' steps become one, and nobody drew the plan.
- **Going back stays easy.** The old way is kept until every kind of night has gone well without it.

### The set-up

The job has grown. There are far more orders, and the board now wants its sales by region, so two more teams have joined.

| Team | Its job | Also |
|---|---|---|
| Intake | collects the orders and checks them | keeps a copy |
| Cleaning | takes out orders that were sent twice | checks first, keeps a copy |
| Enrichment | adds each customer's region | checks first, keeps a copy |
| Reporting | adds up each region's sales | checks twice first |

Each team is being careful. Together, they read the night's orders eight times and copy them three times.

### What happens

1. **The system finds four checks that add nothing,** in the same way as before.
2. **It goes further.** Cleaning, Enrichment and Reporting each work on one order at a time, so their work can be done together, in one step. The orders would be read twice and copied once.
3. **The new way earns its place.** The reports match for seven nights, all four teams agree, and one more night goes well.
4. **The old way stays ready.** A good week isn't proof: a Sunday, a month end or a quarter end could each be different.
5. **The old way is switched off.** By the end of December, each kind of night has gone well without it. Two of the copies go too.

```bash
./pipeline-demo tour
```

It takes about two minutes. Press Enter to approve each change.

## 3. A change on purpose

### What it shows

- **"The same as before" isn't always right.** Sometimes the old answer is the wrong one.
- **A fix says beforehand what it will change.** Then it is held to that.
- **A person checks what the fix can't explain.** Nothing unexpected slips through.
- **The past can be corrected too.** Each old report is made again, and compared before it is replaced.

### The set-up

In January the shops start sending refunds in the same files as sales. Every check passes, because a refund looks like any other order. So each refund is added to the sales, when it should be taken off.

After a week, Reporting notices. The board has been told that sales were about £6,000 a night higher than they were, roughly 5% too much.

Until now, a new way had to give the same report as the old one. This time it mustn't.

### What happens

1. **Reporting writes a fix, and says what it will change:** the sales figures, wherever an order is marked as a refund.
2. **Both ways run side by side for three nights.** Fifteen figures differ, and the fix explains fourteen of them.
3. **One figure needs a person.** An old till wrote "yes" where the others write "true". The fix handled it correctly, but its rule didn't mention it. Reporting checks the figure and approves it.
4. **The fix takes over.** All four teams agree, and one more night goes well.
5. **The past is corrected.** Ten nights had gone out wrong, with sales £61,606 too high in all. Each is made again with the fix.

```bash
./pipeline-demo tour refunds
```

It takes about two minutes, with three things to approve.

## 4. An order in danger

*The same six shops now sell books, and you depend on somebody else to deliver them.*

### What it shows

- **You can't fix work you don't run.** You can say what you expect, and by when.
- **You hear of trouble while there is time to act.** Not on the day it was due.
- **Being told is not the same as knowing.** Only what you have counted yourself is believed.

### The set-up

Until now, every step ran in your own app. If one went wrong, you could look inside it, or run it again.

A wholesaler is different. It takes a week to deliver, and all you see is what it tells you. The shops still expect the books to be there.

### What happens

1. **A popular book is running low.** The system proposes buying 240 copies, to be in the shops by Friday. It costs £1,149.60, so it waits for you to agree.
2. **The system works back from Friday.** The order should be confirmed by Monday and sent by Wednesday. If the wholesaler says nothing, you find out on Monday.
3. **On Monday, the order is in danger.** The wholesaler can send only 160 by Friday. Nothing is late yet, and nothing has failed.
4. **You choose what to do.** Wait ten more days for the other 80, or buy them elsewhere for £96 more and keep Friday.
5. **On Friday, the boxes are counted.** The wholesaler said it sent 160, but there are 159. Both numbers are kept, and only the count is believed. One short is near enough, by a rule set beforehand.

```bash
./pipeline-demo tour order
```

It takes about two minutes, and needs [uv](https://docs.astral.sh/uv/), which runs the program that plays the wholesaler.

## 5. Sent out, and checked on return

*The month is over, and an expert has to work out the tax.*

### What it shows

- **You can check an expert's work without being the expert.** Check that they used the numbers you sent.
- **A mistake found in time is not a missed date.** There is still time to do it again.
- **Every figure has a name behind it.** You stand behind yours, and the accountant behind theirs.

### The set-up

Each shop pays VAT, a tax on what it sells. You know what each shop sold and bought. Only the accountant knows what is taxed, and what comes off.

So your totals go out, and tax figures come back. You couldn't have worked them out yourself, so how do you know they are right?

### What happens

1. **February's totals go to the accountant.** The answer is due by the end of March, and they expect to be done by Friday.
2. **On Friday the figures come back, and one doesn't match.** You sent £186.81 for what Leeds bought. They used £191.60.
3. **It's the missing book.** The wholesaler charged for 160 copies, and you counted 159. The accountant had worked from the wholesaler's bill.
4. **The figures go straight back,** with that one line. The work has failed the check, but there are weeks to spare.
5. **On Tuesday they come back right.** They are kept with both names: yours for the totals, the accountant's for the tax. A person sends each shop's return.

```bash
./pipeline-demo tour accountant
```

It takes about two minutes, and needs uv too. Nothing needs your approval, because the check was set beforehand.

## 6. One late file

*Several jobs now wait on each other, and one shop's file doesn't arrive.*

### What it shows

- **The same lateness means different things.** One job is in danger, and another has weeks to spare.
- **Each job says only what it waits for, and how long it needs.** Nobody has to draw the whole chain.
- **An answer can be enough.** Hearing when the file will come can end the danger before the file is here.

### The set-up

The nightly report needs a file from every shop. Two monthly jobs need the nights that the report covers:

| Job | Due | Time it needs |
|---|---|---|
| The month's popular books, for a site that ranks them | 3 March | six hours |
| The month's totals, for the accountant to work out the tax | 31 March | a week |

When a file is late, many systems raise the alarm about everything, or say nothing until each job fails in turn. You want each job to hear early, and to work out what it means for itself.

### What happens

1. **On Monday 1 March, one file is missing.** It's from Leeds, for the last night of February. The system asks Leeds for it, and holds that night's report. A late report is better than one with a shop left out.
2. **Each job works out what that means.** With no word from Leeds, the file might not come before Thursday. That's too late for the popular books, so they are in danger. The tax can wait until 24 March.
3. **On Tuesday, Leeds answers.** The file will come on Wednesday morning. That's soon enough, so the danger is over, a day before the file is here.
4. **On Wednesday, the file comes.** The held report is made, and the popular books go out on time, with no night missing.

```bash
./pipeline-demo tour network
```

It takes under two minutes, and nothing needs your approval.

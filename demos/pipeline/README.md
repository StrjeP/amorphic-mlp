# Pipeline demo: doing less work

The pricing demo moved a job without changing it. This one changes the steps themselves: it finds the work nobody needs, and removes it safely.

It is told in short stories about the same six shops. Each adds an idea or two to the one before, so take them in order.

## 1. One check too many

Two teams turn the day's orders into a sales report for the board. **Intake** collects the orders, and checks that nothing is missing. **Reporting** checks that again, then adds up each shop's sales.

The system spots that the second check adds nothing, and plans the same report without it. Both ways run side by side for a week. The reports match, both teams agree, and the new way takes over.

```bash
./pipeline-demo tour simple
```

You need Java 21, curl, jq and python3. The tour takes about a minute, and a minute or two more the first time, while it builds. When you have finished, `./pipeline-demo down` clears up.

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

It takes about two minutes, and also needs [uv](https://docs.astral.sh/uv/), which runs the program that plays the wholesaler.

## Later stories

- **5. Work you don't run** (`./pipeline-demo tour partners`, about eight minutes; it needs uv too). The same order, with everybody else the shops depend on: publishers whose lists come late, and an accountant whose figures have to be checked.
- **6. One late file** (`./pipeline-demo tour network`, about four minutes). One shop's file doesn't arrive, and several jobs wait on it. Each works out what that means for itself.

## Go further

- [The deep dive](docs/deep-dive.md): why each step of these four stories works, and what each part is called
- **The larger ideas:** the articles on [reshaping the pipeline](docs/article.md) (stories 2 and 3), [work you don't run](docs/article-work-you-dont-run.md) and [one late file](docs/article-one-late-file.md)
- **Do each step yourself:** the guides to [reshaping the pipeline](docs/guide.md), [work you don't run](docs/guide-work-you-dont-run.md) and [one late file](docs/guide-one-late-file.md)
- [The details](docs/details.md): every command, setting and record
- [The next demo](../agent/README.md): the steps are done by an AI, and no two good answers are quite the same

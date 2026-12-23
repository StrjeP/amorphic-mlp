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

## Later stories

- **3. A change on purpose** (`./pipeline-demo tour refunds`, about two minutes). Refunds are being counted as sales, so the report has to change. The fix says beforehand what will differ, and anything else waits for a person to check.
- **4. Work you don't run** (`./pipeline-demo tour partners`, about eight minutes; it also needs [uv](https://docs.astral.sh/uv/)). The shops now sell books, and you depend on suppliers, a wholesaler and an accountant. You can't see inside their work, so the system tracks what is expected of each, and warns you while there is time to act.
- **5. One late file** (`./pipeline-demo tour network`, about four minutes). One shop's file doesn't arrive, and several jobs wait on it. Each works out what that means for itself.

## Go further

- [The deep dive](docs/deep-dive.md): why each step of the first two stories works, and what each part is called
- **The larger ideas:** the articles on [reshaping the pipeline](docs/article.md) (stories 2 and 3), [work you don't run](docs/article-work-you-dont-run.md) and [one late file](docs/article-one-late-file.md)
- **Do each step yourself:** the guides to [reshaping the pipeline](docs/guide.md), [work you don't run](docs/guide-work-you-dont-run.md) and [one late file](docs/guide-one-late-file.md)
- [The details](docs/details.md): every command, setting and record
- [The next demo](../agent/README.md): the steps are done by an AI, and no two good answers are quite the same

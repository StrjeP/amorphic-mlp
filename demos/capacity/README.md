# Capacity demo: making room

In the demos so far, a change begins because something better has come along. This one begins with a system that works, and is slowly running out of room.

The usual answer is an alarm when the disk is nearly full, and then a bigger disk. You want to hear sooner, lose nothing that somebody needs, and pay for no more than you must.

The shops and prices are invented. The files are real, on a disk kept small on purpose.

## 1. Full by Christmas

*A shortage is easier to fix three weeks early.*

### What it shows

- **You hear what will fail, and when.** "The disk is 78% full" tells you neither.
- **The data says what may happen to it.** Each kind has an owner, who has written down how long it must be kept.
- **A deletion can't be undone, so it is checked first.** Nothing goes while anyone is known to be using it.

### The set-up

Every night the shops' orders arrive, and every morning there is a sales report. Each night also leaves a little more on the disk: the orders, and the copies made while working on them. The report has never been late, so nobody is looking.

### What happens

1. **On 3 December, the system speaks up.** The disk will be full in three weeks, on Christmas Eve, and there will be no report the next morning.
2. **It looks at what the owners have said.** Orders must be kept for seven years. The working copies are needed for only a week, and can be made again. They fill more than half of what is used.
3. **It proposes deleting the old copies.** You're still checking one night by hand, so you reserve it, and it is left alone.
4. **You approve, and say yes to the same again.** From now on, old copies go whenever room is needed. The checks are still made every time, and you can take it back.
5. **Christmas Eve is an ordinary night.** The report arrives.

```bash
./capacity-demo tour
```

You need Java 21, curl and jq. The tour takes about two minutes, and a minute or two more the first time, while it builds. When you have finished, `./capacity-demo down` clears up.

## 2. Ask before you buy

*The dearest answer comes last, after everything the data allows.*

### What it shows

- **Keeping something isn't the same as keeping it to hand.** What must be kept can often be kept somewhere cheaper.
- **When nobody has said, the system asks.** It doesn't guess about data it can't explain.
- **More storage is bought last.** And then only as much as is needed.

### The set-up

It's the new year, and old copies are now cleared out whenever room is needed. Then twelve more shops open. Three times as many orders arrive each night, and orders must be kept for seven years.

### What happens

1. **In February, the system speaks up again.** The disk will be full on 19 March, even with the old copies cleared.
2. **Old orders move to cheaper storage.** They must be kept, but after 90 days they needn't be quick to read. Ask for one by the same name as before, and it still comes. It only takes a little longer.
3. **In March, there is nothing left to delete or move.** But one old folder has never been described. The system could propose more storage now. Instead, it asks you what the folder is.
4. **You find out, and answer.** The files belong to finance, who must keep them for a year. Must they be quick to read? If not, they move too, for 5 pence a month, and nothing is bought. If so, the system proposes a bigger disk, for £1 more a month.
5. **The year ends with every report delivered,** all 365 of them. Keeping everything on the disk would have taken one nine times the size it began with.

```bash
./capacity-demo tour ask
```

It takes about two minutes, and follows your answer.

## Running short of memory

```bash
./capacity-demo tour memory
```

This tour also takes about five minutes. A program needs a little more memory every night, and memory can't be added while it runs. So another version of the program, which needs far less, runs beside it for seven nights. It takes over only once its report has been exactly the same every time.

## Worth knowing

| Command | What it does |
|---|---|
| `./capacity-demo tour`, `tour ask`, `tour memory` | The three tours |
| `./capacity-demo forecast` | How the disk has filled, week by week, and where it is heading |
| `./capacity-demo data` | Each kind of data, what it needs, and who owns it |
| `./capacity-demo decisions` | Every decision so far, and what came of it |
| `./capacity-demo help` | Every command |

Look at the decisions before you run `down`, which clears the records.

## Where next

- **Why each step of the first two stories works:** [the deep dive](docs/deep-dive.md)
- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 20 minutes for the year of storage
- **Every command and file:** [the demo in detail](docs/details.md)
- **The next demo:** [Patched by Friday](../forced-change/README.md), where the change is forced on you, with a date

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

## The rest of the year

```bash
./capacity-demo tour storage
```

This longer tour takes about five minutes. It starts from the beginning, and then goes on:

- **Ask before you buy.** More shops open, and the disk fills faster. Old orders must be kept, but needn't be quick to read, so they move to cheaper storage. One folder has never been described, so the system asks you about it. It buys more storage only when nothing else is allowed.

By the end of the year the report has arrived 365 times out of 365, and you have been asked four times. The disk holds 50 MB. Keeping everything on it would have taken 360.5 MB.

## Running short of memory

```bash
./capacity-demo tour memory
```

This tour also takes about five minutes. A program needs a little more memory every night, and memory can't be added while it runs. So another version of the program, which needs far less, runs beside it for seven nights. It takes over only once its report has been exactly the same every time.

## Worth knowing

| Command | What it does |
|---|---|
| `./capacity-demo tour` | The first story. Add `storage` for the whole year, or `memory` for the program |
| `./capacity-demo forecast` | How the disk has filled, week by week, and where it is heading |
| `./capacity-demo data` | Each kind of data, what it needs, and who owns it |
| `./capacity-demo decisions` | Every decision so far, and what came of it |
| `./capacity-demo help` | Every command |

Look at the decisions before you run `down`, which clears the records.

## Where next

- **Why each step of the first story works:** [the deep dive](docs/deep-dive.md)
- **The larger ideas:** [the article](docs/article.md)
- **Do each step yourself:** [the guide](docs/guide.md), about 20 minutes for the year of storage
- **Every command and file:** [the demo in detail](docs/details.md)
- **The next demo:** [Patched by Friday](../forced-change/README.md), where the change is forced on you, with a date

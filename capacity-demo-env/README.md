# Making room: the capacity demo

You have just taken charge of a system that works. Every night the shops' orders arrive, and every morning there is a sales report. Nobody has any complaints.

The disk it runs on is slowly filling, and nobody is looking. The usual answer is an alarm when it is nearly full, and then a bigger disk. You want to hear earlier than that, to lose nothing that somebody needs, and to pay for no more than you must.

## Run it

You need Java 21, curl and jq. From the top of the repository:

```bash
./capacity-demo tour
```

It takes about five minutes, and a minute or two more the first time, while it builds. A year of nights goes by in about a minute. You approve each change with Enter, and it asks you one question.

The shops and the prices are invented. The files are real, on a disk kept small on purpose (40 MB).

To stop it and clear up:

```bash
./capacity-demo down
```

## What you will see

1. **All is well, for now.** The report arrives every morning, and each night leaves a little more behind.
2. **Seen three weeks ahead.** The system names the night the disk will be full: Christmas Eve.
3. **What may go, goes.** Old working copies are deleted, because their owner has said they needn't be kept. One night you are still checking is left alone.
4. **Did it work?** Christmas Eve is an ordinary night.
5. **The business grows.** Twelve more shops open. Old orders must be kept for years but needn't be quick to read, so they move to cheaper storage.
6. **Nobody has said.** There is a folder that nobody has ever described. The system doesn't guess. It asks you.
7. **Buying, last and least.** Only when nothing else is allowed does it propose more storage. Your answer in step 6 decides whether it has to.

## The moment that matters

This is step 2, from a real run:

```text
  The governor: the disk will be full on the night of 24 December 2026, 21 nights from now. There
    will be no report the next morning.
  It drew a straight line through the last 14 nights. You could check it with a ruler:
    2026-10-14  |##########  10.6 MB
    2026-10-28  |################  16.5 MB
    2026-11-11  |######################  22.2 MB
    2026-11-25  |############################  28.0 MB
    2026-12-03  |###############################  31.4 MB
    2026-12-10  |----------------------------------  34.3 MB, forecast
    2026-12-17  |-------------------------------------  37.3 MB, forecast
    2026-12-24  |----------------------------------------  full
```

The sum is simple on purpose. What makes it useful is what comes next: each kind of data has an owner, who has written down how long it must be kept and how quickly it must be read. So the system knows what it may do, and starts with what costs least.

## Who decides

You do, and so does the owner of the data. The system proposes each change, with the room it makes, what it costs, and whether it can be undone. The part that does this is called the **governor**. You can say yes once, or yes to that kind of change from now on, and take it back later. In the tour's year you are asked four times, and every decision is recorded.

## A second story: running short of memory

`./capacity-demo tour memory` takes about five minutes, and starts afresh. A program needs a little more memory every night, and memory can't be added while it runs. So another version of the program, which needs far less, runs beside it for seven nights. It takes over only once its report has been exactly the same every time.

## Worth knowing

| Command | What it does |
|---|---|
| `./capacity-demo tour` | The first story. Add `memory` for the second |
| `./capacity-demo forecast` | How the disk has filled, week by week, and where it is heading |
| `./capacity-demo data` | Each kind of data, what it needs, and who owns it |
| `./capacity-demo decisions` | Every decision so far, and what came of it |
| `./capacity-demo help` | Every command |

Look at the decisions before you run `down`, which clears the records.

## Where next

- **Why it works this way:** [the article](../docs/articles/making-room.md)
- **Do each step yourself:** [the guide](../docs/capacity-guide.md), about 20 minutes for the first story
- **Every command and file:** [the demo in detail](DETAILS.md)
- **The next demo:** [Patched by Friday](../docs/articles/patched-by-friday.md), where the change is forced on you, with a date

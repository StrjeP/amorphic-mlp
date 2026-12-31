# The stories in full

[The demo's page](../README.md) tells each story in a few lines. Here they are in full: what each one shows, the set-up, and what happens.

For why each step works, read [the deep dive](deep-dive.md).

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

It takes about two minutes, and a minute or two more the first time, while it builds.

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

## 3. A leaner program

*A shortage of memory is sometimes a program doing its work the hard way.*

### What it shows

- **Needing more isn't always the answer.** Doing the work another way can cost nothing.
- **A claim has to be proved.** A new program must make the same report before anyone is given it.
- **Acting early leaves time for proof.** Once the old program has failed, there is nothing left to compare with.

### The set-up

Marketing now gets a report each morning of what every customer has spent in the last 90 days. The program that makes it reads all 90 days into memory at once. It may use 160 MB, and it works.

But twelve more shops have opened. Each night a small old day drops out, and a day three times the size comes in. A disk can be made bigger where it stands. Memory can't be added to a program while it runs, so the program has to be replaced.

### What happens

1. **On 8 March, or a night later, the system speaks up.** In three weeks, too little memory will be left to be safe. Soon after that, the report will stop.
2. **It proposes a leaner program.** This one reads one order at a time, and keeps only each customer's total. It should make the same report in far less memory.
3. **The two run side by side for a week.** Marketing still gets the report from the program they know. All seven pairs are exactly the same. One program needed about 125 MB, and the other 4.
4. **You approve, and the leaner one takes over.** It costs nothing more.
5. **The night that would have failed is an ordinary night.** Left alone, the first program would have run out on 12 April.

```bash
./capacity-demo tour memory
```

It takes about two minutes.

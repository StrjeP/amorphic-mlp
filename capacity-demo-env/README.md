# Making room

**Being built.** The plan is [docs/capacity-demo-plan.md](../docs/capacity-demo-plan.md).

Every night the shops' orders arrive, and a sales report is made by morning. Nobody is looking at the disk, which is
slowly filling. So far the demo shows the problem. The part that sees it coming, and makes room, is next.

It needs Java 21, curl and jq. There is no Docker and no cloud account.

## See the disk fill up

From the top of the repository:

```bash
./capacity-demo until 2026-12-23
```

84 nights run in a few seconds, and the report arrives every morning. The last part says how full the disk is:

```
84 nights run: Thu 01 Oct 2026 to Wed 23 Dec 2026
The report arrived every morning.

The disk: 39.7 MB of 40.0 MB used, 0.3 MB free
  [#################################################.]

  working-copies  26.4 MB  252 files
  orders          8.5 MB   588 files
  exports-old     4.8 MB   8 files
  reports         0.0 MB   84 files
```

Then run one more night, Christmas Eve:

```bash
./capacity-demo run
```

```
The night of Thu 24 Dec 2026
No report in the morning.
Why: step 'remove-duplicates': the disk is full: working-copies/2026-12-24/without-duplicates.csv needs 99 KB and 67 KB is free
```

From the next night there isn't room even to keep the shops' orders.

To stop it, and start again from the first night next time:

```bash
./capacity-demo down
```

## What is real

| Real | Made up |
|---|---|
| The files, and every read and write | The shops, their customers and their orders |
| The limit: a write that doesn't fit fails | The size of the disk, 40 MB, small on purpose |
| The report, and whether it arrived | The dates: months of nights run in seconds |

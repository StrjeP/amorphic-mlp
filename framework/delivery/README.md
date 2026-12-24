# delivery: which data went where

When data is made every night, "today's report" is a different file each day, and sometimes a file is made again. This part records each one: what it is, where it was put, when, and what made it.

## A shelf in a bakery

A baker puts loaves on the shop's shelf each morning. On Tuesday a new baker makes the same order beside them, on trial. Later that day, Monday's loaves turn out to be one short, and Monday is put right:

```text
on Monday the shelf shows:       pkg:dataset/loaves?id=2027-03-01.1
on Tuesday it shows:             pkg:dataset/loaves?id=2027-03-02.1
the new baker's are the same:    yes
Monday's put right, it shows:    pkg:dataset/loaves?id=2027-03-02.1
deliveries recorded:             4
```

- **The shelf is a name that points to something.** Changing what it shows means pointing it elsewhere, and nothing has to be made again. That is how a new way of making a report can take over in a moment.
- **Each batch has a fingerprint,** worked out from what is in it. Two batches with the same fingerprint are the same, which is how the new baker is compared with the old one.
- **Correcting the past doesn't disturb the present.** Monday was put right, and the shelf still shows Tuesday's.
- **Nothing is written over.** Every delivery is still in the record, even the wrong one.

It also reads what the [catalogue](../catalogue/README.md) says about storing data: how long each kind must be kept, how quickly it must be to hand, and what each place to keep it costs. From those it says whether something must stay where it is, may move, or may be deleted.

## Where to look

| | |
|---|---|
| `Dataset` | One batch of data, with its fingerprint |
| `Delivery`, `DeliveryLog` | One arrival, and the record of them all |
| `Retention`, `Storage` | How long data must be kept, and where it can be |
| [`ReadmeTest`](src/test/java/dev/amorphic/delivery/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pipeline-demo tour` for reports taking over from each other, and `./capacity-demo tour storage` for what may be moved or deleted
- **Next:** [measure](../measure/README.md), which sees when room will run out

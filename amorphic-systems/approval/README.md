# approval and records: who agreed, and what they saw

A system that finds better ways of working can't be allowed to change itself whenever it likes. It **proposes**, and people decide. These two parts look after that decision, and keep it.

- **`approval`** knows who must agree to a proposal, and where each one stands.
- **`records`** writes things to a file, one line each, only ever adding to the end. It is very small, and other parts and demos use it too.

## A new menu

A kitchen would like to put a new menu into use. It changes the mains and the puddings, so both the chef and the pastry cook must agree. Three people answer:

```text
Sam, as chef:      recorded, and still waiting for pastry
Lee, as waiter:    refused: menu-2.0 is approved by the owners it concerns, chef and pastry; waiter isn't one of them
Kim, as pastry:    recorded, and everybody needed has agreed

read back from the file:
    Sam (chef) approved menu-2.0, shown: 12 of 12 tastings liked
    Kim (pastry) approved menu-2.0, shown: 12 of 12 tastings liked
```

- **Everyone whose work it touches has a say.** A proposal can also be for one named person, or for anybody.
- **An answer from somebody it isn't for doesn't count,** and isn't recorded as one.
- **The evidence is kept with the decision.** Months later you can see what each person was shown when they agreed, and not only that they did.

An approval can be taken back, and a proposal can be turned down. If something goes wrong while a change is waiting to happen, the approvals so far no longer count, and people are asked again.

## Why the file only grows

Where a proposal stands is never stored. It is read from the list of decisions each time, so the two can't disagree, and nothing is lost when a program restarts. If a line in the file can't be read, opening it stops and names the line: a gap in the record is never passed over in silence.

## Where to look

| | |
|---|---|
| `Proposal`, `Approvers` | What is proposed, and who must agree |
| `Approvals` | Approving, taking back, turning down |
| `Decision`, `FileDecisions` | One decision, and the file of them |
| `JsonLines` (in [`records`](../records)) | The file itself |
| [`ReadmeTest`](src/test/java/dev/amorphic/approval/ReadmeTest.java) | The example above, checked each time the tests run |

- **See it working:** `./pipeline-demo tour`, where four teams must each agree to a change
- **Next:** [the governor](../governor-core/README.md), which works out what to propose

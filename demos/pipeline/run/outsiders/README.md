# The people outside

What each outsider of act 2 has on their desk. The pipeline's app never reads this folder: a program of its own
(`demos/pipeline/outsiders`) plays them, and it and the app see only what is posted between them
(`.run/records/post/<who>/to` and `from`).

Each supplier has its weekly lists of new and withdrawn books, and `sends.csv`, which says when it sends each: on a day,
or some days after it is chased.

A shop chased for a night's file sends it some days after (`the-shops/late-files.csv`), and some say the next day when it will come; the file is the one in `data/shops`.

The two wholesalers answer whatever they are asked: each confirms on the next working day, says it is sent some days later,
and the books come some days after that (`pace.csv`). `answers.csv` names the orders that go otherwise: how many copies are
missing from the box, how many can come at first, and how many days after confirming the rest can be here. Asked to cancel an order, they send no more of it than they have by that day.

The accountant has what we aren't told: `rates.csv`, how much VAT each kind of thing carries, and `other-costs.csv`, the
VAT each shop paid on what it bought elsewhere. `pace.csv` says how many working days it takes, and how many to put right
what is sent back. At first it works from what was invoiced, and once told, from what was counted. Every name here is made up.

#!/usr/bin/env python3
"""Makes the demo's sample data: the customers, and one night's order files from the shops.

Deterministic: the same night always gives the same files, so runs can be compared and the files are committed.
Only the standard library. Run from anywhere:

    python3 -I pipeline-demo-env/scripts/make-sample-data.py 2026-12-10

Each night every shop sends one file of its orders. One shop also re-sends part of its file, as happens when an
upload is retried: those orders arrive twice, which is what the duplicate checks and Cleaning's dedupe are for.

With --till-fault before a night, one shop's till leaves the amount off a few orders that night, so Intake's
field check fails and the run stops:

    python3 -I pipeline-demo-env/scripts/make-sample-data.py --till-fault 2026-12-11

From 2027 the tills send refunds in the same files: every row has a `refund` column, `true` for a refund (its amount
is what was paid back) and `false` otherwise. With --till-yes before a night, one shop's till writes `yes` and `no`
instead, as an old till might:

    python3 -I pipeline-demo-env/scripts/make-sample-data.py --till-yes 2027-01-12
"""
import random
import sys
from datetime import date
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
SHOPS = ["leeds", "york", "bristol", "cardiff", "glasgow", "norwich"]
REGIONS = ["North", "South West", "Wales", "Scotland", "East"]
CUSTOMERS = 400
ORDERS_PER_SHOP = (300, 380)
RESENT = 60
FAULTY_ROWS = 3
REFUNDS_FROM = date(2027, 1, 1)
REFUND_ONE_IN = 40


def customers() -> list[tuple[str, str]]:
    rng = random.Random(1968)
    return [(f"C{n:04d}", REGIONS[rng.randrange(len(REGIONS))]) for n in range(1, CUSTOMERS + 1)]


def write_customers() -> None:
    lines = ["customer_id,region"] + [f"{c},{r}" for c, r in customers()]
    (DATA / "customers.csv").write_text("\n".join(lines) + "\n")


def write_night(night: date, till_fault: bool = False, till_yes: bool = False) -> None:
    rng = random.Random(night.toordinal())
    folder = DATA / "shops" / night.isoformat()
    folder.mkdir(parents=True, exist_ok=True)
    refunds = night >= REFUNDS_FROM
    header = "order_id,shop,customer_id,ordered_on,amount" + (",refund" if refunds else "")
    resender = SHOPS[rng.randrange(len(SHOPS))]
    faulty = SHOPS[rng.randrange(len(SHOPS))] if till_fault else None
    refunding = random.Random(night.toordinal() * 7)
    old_till = SHOPS[refunding.randrange(len(SHOPS))] if till_yes else None
    for shop in SHOPS:
        rows = []
        for n in range(1, rng.randint(*ORDERS_PER_SHOP) + 1):
            customer = f"C{rng.randint(1, CUSTOMERS):04d}"
            pence = rng.randint(250, 12000)
            row = (f"{shop[:3].upper()}-{night:%Y%m%d}-{n:04d},{shop},{customer},{night.isoformat()},"
                   f"{pence // 100}.{pence % 100:02d}")
            if refunds:
                refund = refunding.randrange(REFUND_ONE_IN) == 0
                row += "," + ({True: "yes", False: "no"} if shop == old_till else {True: "true", False: "false"})[refund]
            rows.append(row)
        if shop == faulty:
            for i in sorted(rng.sample(range(len(rows)), FAULTY_ROWS)):
                rows[i] = rows[i][:rows[i].rindex(",") + 1]
        (folder / f"{shop}.csv").write_text("\n".join([header] + rows) + "\n")
        if shop == resender:
            start = rng.randrange(len(rows) - RESENT)
            (folder / f"{shop}-resent.csv").write_text("\n".join([header] + rows[start:start + RESENT]) + "\n")


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit("usage: make-sample-data.py [--till-fault] [--till-yes] <night as YYYY-MM-DD>...")
    DATA.mkdir(exist_ok=True)
    write_customers()
    till_fault = till_yes = False
    for arg in sys.argv[1:]:
        if arg == "--till-fault":
            till_fault = True
            continue
        if arg == "--till-yes":
            till_yes = True
            continue
        write_night(date.fromisoformat(arg), till_fault, till_yes)
        till_fault = till_yes = False


if __name__ == "__main__":
    main()

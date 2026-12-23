#!/usr/bin/env python3
"""Makes the demo's sample data: the customers, and one night's order files from the shops.

Deterministic: the same night always gives the same files, so runs can be compared and the files are committed.
Only the standard library. Run from anywhere:

    python3 -I demos/pipeline/run/scripts/make-sample-data.py 2026-12-10

Each night every shop sends one file of its orders. One shop also re-sends part of its file, as happens when an
upload is retried: those orders arrive twice, which is what the duplicate checks and Cleaning's dedupe are for.

With --till-fault before a night, one shop's till leaves the amount off a few orders that night, so Intake's
field check fails and the run stops:

    python3 -I demos/pipeline/run/scripts/make-sample-data.py --till-fault 2026-12-11

From 2027 the tills send refunds in the same files: every row has a `refund` column, `true` for a refund (its amount
is what was paid back) and `false` otherwise. With --till-yes before a night, one shop's till writes `yes` and `no`
instead, as an old till might:

    python3 -I demos/pipeline/run/scripts/make-sample-data.py --till-yes 2027-01-12

From February 2027 (act 2) every row also says what was sold, `item`, and how many, `quantity`; the amount is the
item's price times that. --february makes the month: its nights, the list of what the shops sell (books.csv) and
what was counted on each shop's shelves before it began (shelves.csv):

    python3 -I demos/pipeline/run/scripts/make-sample-data.py --february

--simple makes the simple pipeline's nights, in simple/data/: fewer orders, and none of them sent twice, since it has no
team to take repeats out:

    python3 -I demos/pipeline/run/scripts/make-sample-data.py --simple

Every item and supplier is made up. The shelves hold enough of everything for the month but for one popular book
(POPULAR): low in most shops by Friday 5 February, and gone by about RUNS_OUT unless more are bought.
"""
import random
import sys
from collections import Counter
from datetime import date, timedelta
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
ITEMS_FROM = date(2027, 2, 1)
ITEMS_TO = date(2027, 2, 28)
COUNTED_ON = date(2027, 1, 31)
BOOKS, CARDS = 360, 40
SUPPLIERS = ["Tern and Thistle", "Quillmark"]
POPULAR = "BK-017"
# Withdrawn by its supplier on 22 February: the shops want ENOUGH of it, so that it is on order by then.
WITHDRAWN = "BK-040"
ENOUGH = 20
RUNS_OUT = date(2027, 2, 12)
SIMPLE_FROM = date(2026, 11, 2)
SIMPLE_TO = date(2026, 11, 10)
SIMPLE_ORDERS_PER_SHOP = (30, 50)


def customers() -> list[tuple[str, str]]:
    rng = random.Random(1968)
    return [(f"C{n:04d}", REGIONS[rng.randrange(len(REGIONS))]) for n in range(1, CUSTOMERS + 1)]


def write_customers() -> None:
    lines = ["customer_id,region"] + [f"{c},{r}" for c, r in customers()]
    (DATA / "customers.csv").write_text("\n".join(lines) + "\n")


FIRST = ["The Winter", "The Quiet", "A Borrowed", "The Last", "The Paper", "An Early", "The Salt", "The Hidden",
         "A Distant", "The Copper", "The Long", "The Amber", "A Second", "The Silent", "The Northern", "The Glass",
         "The Painted", "An Uncertain", "The Harbour", "The Small"]
SECOND = ["Orchard", "Lighthouse", "Letter", "Garden", "Clockmaker", "Tide", "Atlas", "Almanac", "Railway",
          "Inheritance", "Migration", "Library", "Causeway", "Apprentice", "Map", "Field", "Voyage", "Harvest"]
CARD = ["Birthday", "Thank You", "New Home", "Congratulations", "Get Well", "Anniversary", "Good Luck", "New Baby"]
PICTURE = ["Robin", "Lighthouse", "Wildflowers", "Teapot", "Fox"]


def items() -> list[tuple[str, str, str, str, int]]:
    """What the shops sell: item, title, kind, supplier and price in pence."""
    rng = random.Random(451)
    titles = [f"{a} {b}" for a in FIRST for b in SECOND]
    rng.shuffle(titles)
    out = [(f"BK-{n:03d}", titles[n - 1], "book", SUPPLIERS[rng.randrange(2)], rng.choice([799, 899, 999, 1099, 1499, 1899]))
           for n in range(1, BOOKS + 1)]
    cards = [f"{c} Card: {p}" for c in CARD for p in PICTURE]
    out += [(f"CD-{n:03d}", cards[n - 1], "card", SUPPLIERS[0], rng.choice([225, 275, 325])) for n in range(1, CARDS + 1)]
    return out


def write_books() -> None:
    lines = ["item,title,kind,supplier,price"]
    lines += [f"{i},{t},{k},{s},{p // 100}.{p % 100:02d}" for i, t, k, s, p in items()]
    (DATA / "books.csv").write_text("\n".join(lines) + "\n")


def write_shelves() -> None:
    """What was counted on each shop's shelves before February, worked back from what February sells."""
    month, early = Counter(), Counter()
    night = ITEMS_FROM
    while night <= ITEMS_TO:
        for shop in SHOPS:
            for line in (DATA / "shops" / night.isoformat() / f"{shop}.csv").read_text().splitlines()[1:]:
                *_, refund, item, quantity = line.split(",")
                n = -int(quantity) if refund == "true" else int(quantity)
                month[shop, item] += n
                if night <= RUNS_OUT:
                    early[shop, item] += n
        night += timedelta(days=1)
    rng = random.Random(1984)
    lines = ["shop,item,counted_on,counted,keep_at_least"]
    for shop in SHOPS:
        for item, *_ in items():
            keep = 16 if item == POPULAR else 3
            counted = early[shop, item] + rng.randint(0, 2) if item == POPULAR else \
                max(month[shop, item], 0) + keep + rng.randint(2, 12)
            keep = ENOUGH if item == WITHDRAWN else keep
            lines.append(f"{shop},{item},{COUNTED_ON.isoformat()},{counted},{keep}")
    (DATA / "shelves.csv").write_text("\n".join(lines) + "\n")


def write_night(night: date, till_fault: bool = False, till_yes: bool = False) -> None:
    rng = random.Random(night.toordinal())
    folder = DATA / "shops" / night.isoformat()
    folder.mkdir(parents=True, exist_ok=True)
    refunds = night >= REFUNDS_FROM
    named = night >= ITEMS_FROM
    header = "order_id,shop,customer_id,ordered_on,amount" + (",refund" if refunds else "") \
        + (",item,quantity" if named else "")
    # Sales of items are drawn apart from the rest, so nights before February stay as they were.
    selling = random.Random(night.toordinal() * 11)
    sold = items() if named else []
    popularity = [2.0 if i[0] == POPULAR else 0.4 + 1.2 * (n * 7919 % 100) / 100 for n, i in enumerate(sold)]
    resender = SHOPS[rng.randrange(len(SHOPS))]
    faulty = SHOPS[rng.randrange(len(SHOPS))] if till_fault else None
    refunding = random.Random(night.toordinal() * 7)
    old_till = SHOPS[refunding.randrange(len(SHOPS))] if till_yes else None
    for shop in SHOPS:
        rows = []
        for n in range(1, rng.randint(*ORDERS_PER_SHOP) + 1):
            customer = f"C{rng.randint(1, CUSTOMERS):04d}"
            pence = rng.randint(250, 12000)
            if named:
                item = selling.choices(sold, popularity)[0]
                quantity = selling.choices([1, 2, 3], [90, 8, 2])[0]
                pence = item[4] * quantity
            row = (f"{shop[:3].upper()}-{night:%Y%m%d}-{n:04d},{shop},{customer},{night.isoformat()},"
                   f"{pence // 100}.{pence % 100:02d}")
            if refunds:
                refund = refunding.randrange(REFUND_ONE_IN) == 0
                row += "," + ({True: "yes", False: "no"} if shop == old_till else {True: "true", False: "false"})[refund]
            if named:
                row += f",{item[0]},{quantity}"
            rows.append(row)
        if shop == faulty:
            for i in sorted(rng.sample(range(len(rows)), FAULTY_ROWS)):
                rows[i] = rows[i][:rows[i].rindex(",") + 1]
        (folder / f"{shop}.csv").write_text("\n".join([header] + rows) + "\n")
        if shop == resender:
            start = rng.randrange(len(rows) - RESENT)
            (folder / f"{shop}-resent.csv").write_text("\n".join([header] + rows[start:start + RESENT]) + "\n")


def write_simple() -> None:
    night = SIMPLE_FROM
    while night <= SIMPLE_TO:
        rng = random.Random(night.toordinal())
        folder = DATA.parent / "simple" / "data" / "shops" / night.isoformat()
        folder.mkdir(parents=True, exist_ok=True)
        for shop in SHOPS:
            lines = ["order_id,shop,customer_id,ordered_on,amount"]
            for n in range(1, rng.randint(*SIMPLE_ORDERS_PER_SHOP) + 1):
                pence = rng.randint(250, 12000)
                lines.append(f"{shop[:3].upper()}-{night:%Y%m%d}-{n:04d},{shop},C{rng.randint(1, CUSTOMERS):04d},"
                             f"{night.isoformat()},{pence // 100}.{pence % 100:02d}")
            (folder / f"{shop}.csv").write_text("\n".join(lines) + "\n")
        night += timedelta(days=1)


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit("usage: make-sample-data.py [--till-fault] [--till-yes] <night as YYYY-MM-DD>... | --february | --simple")
    if sys.argv[1:] == ["--simple"]:
        write_simple()
        return
    DATA.mkdir(exist_ok=True)
    write_customers()
    if sys.argv[1:] == ["--february"]:
        write_books()
        for day in range((ITEMS_TO - ITEMS_FROM).days + 1):
            write_night(ITEMS_FROM + timedelta(days=day))
        write_shelves()
        return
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

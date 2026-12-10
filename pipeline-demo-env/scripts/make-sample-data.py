#!/usr/bin/env python3
"""Makes the demo's sample data: the customers, and one night's order files from the shops.

Deterministic: the same night always gives the same files, so runs can be compared and the files are committed.
Only the standard library. Run from anywhere:

    python3 -I pipeline-demo-env/scripts/make-sample-data.py 2026-12-10

Each night every shop sends one file of its orders. One shop also re-sends part of its file, as happens when an
upload is retried: those orders arrive twice, which is what the duplicate checks and Cleaning's dedupe are for.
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


def customers() -> list[tuple[str, str]]:
    rng = random.Random(1968)
    return [(f"C{n:04d}", REGIONS[rng.randrange(len(REGIONS))]) for n in range(1, CUSTOMERS + 1)]


def write_customers() -> None:
    lines = ["customer_id,region"] + [f"{c},{r}" for c, r in customers()]
    (DATA / "customers.csv").write_text("\n".join(lines) + "\n")


def write_night(night: date) -> None:
    rng = random.Random(night.toordinal())
    folder = DATA / "shops" / night.isoformat()
    folder.mkdir(parents=True, exist_ok=True)
    header = "order_id,shop,customer_id,ordered_on,amount"
    resender = SHOPS[rng.randrange(len(SHOPS))]
    for shop in SHOPS:
        rows = []
        for n in range(1, rng.randint(*ORDERS_PER_SHOP) + 1):
            customer = f"C{rng.randint(1, CUSTOMERS):04d}"
            pence = rng.randint(250, 12000)
            rows.append(f"{shop[:3].upper()}-{night:%Y%m%d}-{n:04d},{shop},{customer},{night.isoformat()},"
                        f"{pence // 100}.{pence % 100:02d}")
        (folder / f"{shop}.csv").write_text("\n".join([header] + rows) + "\n")
        if shop == resender:
            start = rng.randrange(len(rows) - RESENT)
            (folder / f"{shop}-resent.csv").write_text("\n".join([header] + rows[start:start + RESENT]) + "\n")


def main() -> None:
    if len(sys.argv) < 2:
        sys.exit("usage: make-sample-data.py <night as YYYY-MM-DD>...")
    DATA.mkdir(exist_ok=True)
    write_customers()
    for arg in sys.argv[1:]:
        write_night(date.fromisoformat(arg))


if __name__ == "__main__":
    main()

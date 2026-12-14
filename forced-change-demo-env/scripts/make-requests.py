#!/usr/bin/env python3
"""Makes a day's requests for each service, with the right answer to each, worked out here and not by the services.

    python3 forced-change-demo-env/scripts/make-requests.py

The same every time. The files are kept in the repository; run this again only to change them.
"""
import random
from datetime import date, timedelta
from pathlib import Path

ENV = Path(__file__).resolve().parent.parent
TODAY = date(2027, 3, 1)  # the Monday the notice arrives


def written(day):
    """As a person writes it, and as receipts and cards print it: day first."""
    return day.strftime("%d/%m/%Y")


def ago(random_, most):
    return TODAY - timedelta(days=random_.randint(0, most))


def end_of_month(months_from_now):
    month = TODAY.month - 1 + months_from_now
    first_after = date(TODAY.year + (month + 1) // 12, (month + 1) % 12 + 1, 1)
    return first_after - timedelta(days=1)


def checkout(r):
    ordered = ago(r, 3)
    day = ordered + timedelta(days=2)
    while day.weekday() > 4:
        day += timedelta(days=1)
    return [ordered.isoformat(), day.isoformat()]


def delivery(r):
    orders = [ago(r, 9) for _ in range(r.randint(1, 5))]
    return [" ".join(d.isoformat() for d in orders), min(orders).isoformat()]


def gift_cards(r):
    expires = end_of_month(r.randint(-2, 10))  # a card runs to the end of a month
    return [written(expires), TODAY.isoformat(), "accepted" if TODAY <= expires else "expired"]


def returns(r):
    bought = ago(r, 45)
    return [written(bought), TODAY.isoformat(), "allowed" if (TODAY - bought).days <= 28 else "refused"]


def labels(r):
    packed, keeps = ago(r, 2), r.choice([2, 3, 5, 7, 14])
    return [packed.isoformat(), str(keeps), f"USE BY {(packed + timedelta(days=keeps)).isoformat()}"]


def stock_count(r):
    expected = r.randint(4, 60)
    counted = expected + r.choice([0, 0, 0, 0, -1, -2, 1])
    difference = counted - expected
    said = "right" if not difference else f"short by {-difference}" if difference < 0 else f"over by {difference}"
    return [str(counted), str(expected), said]


DAY = {"checkout": (checkout, 120), "delivery": (delivery, 40), "gift-cards": (gift_cards, 6),
       "returns": (returns, 30), "labels": (labels, 80), "stock-count": (stock_count, 20)}

if __name__ == "__main__":
    folder = ENV / "requests" / TODAY.isoformat()
    folder.mkdir(parents=True, exist_ok=True)
    for service, (make, how_many) in DAY.items():
        r = random.Random(service)
        (folder / f"{service}.tsv").write_text("".join("\t".join(make(r)) + "\n" for _ in range(how_many)))
        print(f"{service}: {how_many} requests")

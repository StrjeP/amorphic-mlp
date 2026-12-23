#!/usr/bin/env python3
"""Makes each day's requests for each service, with the right answer to each, worked out here and not by the services.

    python3 demos/forced-change/run/scripts/make-requests.py

The same every time. The files are kept in the repository; run this again only to change them. requests/history holds
what a quiet service was sent before the notice arrived, to be sent again.
"""
import random
from datetime import date, timedelta
from pathlib import Path

ENV = Path(__file__).resolve().parent.parent
MONDAY = date(2027, 3, 1)  # the day the notice arrives


def written(day):
    """As a person writes it, and as receipts and cards print it: day first."""
    return day.strftime("%d/%m/%Y")


def ago(today, random_, most):
    return today - timedelta(days=random_.randint(0, most))


def end_of_month(today, months_from_now):
    month = today.month - 1 + months_from_now
    first_after = date(today.year + (month + 1) // 12, (month + 1) % 12 + 1, 1)
    return first_after - timedelta(days=1)


def checkout(r, today):
    ordered = ago(today, r, 3)
    day = ordered + timedelta(days=2)
    while day.weekday() > 4:
        day += timedelta(days=1)
    return [ordered.isoformat(), day.isoformat()]


def delivery(r, today):
    orders = [ago(today, r, 9) for _ in range(r.randint(1, 5))]
    return [" ".join(d.isoformat() for d in orders), min(orders).isoformat()]


def gift_cards(r, today):
    expires = end_of_month(today, r.randint(-2, 10))  # a card runs to the end of a month
    return [written(expires), today.isoformat(), "accepted" if today <= expires else "expired"]


def returns(r, today):
    bought = ago(today, r, 45)
    return [written(bought), today.isoformat(), "allowed" if (today - bought).days <= 28 else "refused"]


def labels(r, today):
    packed, keeps = ago(today, r, 2), r.choice([2, 3, 5, 7, 14])
    return [packed.isoformat(), str(keeps), f"USE BY {(packed + timedelta(days=keeps)).isoformat()}"]


def stock_count(r, today):
    expected = r.randint(4, 60)
    counted = expected + r.choice([0, 0, 0, 0, -1, -2, 1])
    difference = counted - expected
    said = "right" if not difference else f"short by {-difference}" if difference < 0 else f"over by {difference}"
    return [str(counted), str(expected), said]


DAY = {"checkout": (checkout, 120), "delivery": (delivery, 40), "gift-cards": (gift_cards, 6),
       "returns": (returns, 30), "labels": (labels, 80), "stock-count": (stock_count, 20)}

# Asked for by the story: on Thursday somebody brings back what they bought on Tuesday, two days before.
STORY = {("returns", date(2027, 3, 4)): ["02/03/2027\t2027-03-04\tallowed\n"]}


def lines(make, how_many, r, today):
    return "".join("\t".join(make(r, today)) + "\n" for _ in range(how_many))


if __name__ == "__main__":
    # Monday to Friday, when everything must be patched, and the next two Mondays.
    for day in (MONDAY + timedelta(days=n) for n in (0, 1, 2, 3, 4, 7, 14)):
        folder = ENV / "requests" / day.isoformat()
        folder.mkdir(parents=True, exist_ok=True)
        for service, (make, how_many) in DAY.items():
            r = random.Random(service if day == MONDAY else f"{service} {day}")
            made = lines(make, how_many, r, day).splitlines(keepends=True)
            asked = STORY.get((service, day), [])
            (folder / f"{service}.tsv").write_text("".join(asked + made[len(asked):]))
            print(f"{day} {service}: {how_many} requests")
    # gift-cards gets six a day: what it was sent over the 17 days before the notice.
    make, how_many = DAY["gift-cards"]
    r = random.Random("gift-cards history")
    (ENV / "requests" / "history").mkdir(parents=True, exist_ok=True)
    (ENV / "requests" / "history" / "gift-cards.tsv").write_text(
        "".join(lines(make, how_many, r, MONDAY - timedelta(days=ago_)) for ago_ in range(17, 0, -1)))
    print(f"history gift-cards: {17 * how_many} requests")

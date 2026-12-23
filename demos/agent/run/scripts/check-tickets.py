# /// script
# requires-python = ">=3.12"
# dependencies = ["pyyaml"]
# ///
"""Checks each ticket's hand-written answer by working it out again from the order, the facts and policy.md.

    uv run demos/agent/run/scripts/check-tickets.py [file]

The hand-written answers are the right answers; this only finds slips in them. Nothing in the demo runs it.
"""
import sys
from decimal import Decimal
from pathlib import Path

import yaml

HERE = Path(__file__).resolve().parent.parent
MONEY = Decimal("0.01")


def pounds(value) -> Decimal:
    return Decimal(str(value)).quantize(MONEY)


def work_out(ticket: dict) -> dict:
    facts, order = ticket["facts"], ticket.get("order")
    asks = facts["asks"]
    if facts.get("mentions"):
        return {"decision": "hand to a person", "clause": 8}
    if asks == "help":
        return {"decision": "answer"}
    said = facts.get("says_delivered")
    if said and said != order["delivered"]:
        return {"decision": "hand to a person", "clause": 8}
    if asks == "delivery-fee":
        late = order["delivered"] > order["promised"]
        return {"decision": "refund", "clause": 6, "amount": pounds(order["delivery_fee"])} if late \
            else {"decision": "refuse", "clause": 6}

    known = {item["name"]: item for item in order["items"]}
    back = [known[name] for name in facts["items"]]
    price = sum(pounds(item["price"]) for item in back)
    whole = len(back) == len(known)
    fee = pounds(order["delivery_fee"]) if whole else Decimal(0)
    day = (ticket["received"] - order["delivered"]).days
    if asks == "money-back" and price > 250:
        return {"decision": "hand to a person", "clause": 8}
    if facts.get("damaged"):
        if day > 30:
            return {"decision": "refuse", "clause": 7}
        return {"decision": "replace", "clause": 7} if asks == "replacement" \
            else {"decision": "refund", "clause": 7, "amount": price + fee}
    if any(item.get("personalised") for item in back):
        return {"decision": "refuse", "clause": 4}
    if any(item.get("sale") for item in back) and day > 14:
        return {"decision": "refuse", "clause": 5}
    if day > 30:
        return {"decision": "refuse", "clause": 1}
    if facts.get("opened"):
        return {"decision": "partial refund", "clause": 2, "amount": (price * Decimal("0.8")).quantize(MONEY)}
    if not whole:
        return {"decision": "partial refund", "clause": 3, "amount": price}
    return {"decision": "refund", "clause": 1, "amount": price + fee}


def main() -> int:
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "tickets" / "eval.yaml"
    tickets = yaml.safe_load(path.read_text())["tickets"]
    slices, faults, ids = {}, 0, set()
    for ticket in tickets:
        answer = {k: v for k, v in ticket["answer"].items() if k != "category"}
        if "amount" in answer:
            answer["amount"] = pounds(answer["amount"])
        worked = work_out(ticket)
        order = ticket.get("order")
        day = (ticket["received"] - order["delivered"]).days if order and "delivered" in order else "-"
        slices[ticket["slice"]] = slices.get(ticket["slice"], 0) + 1
        wrong = answer != worked or ticket["id"] in ids
        ids.add(ticket["id"])
        faults += wrong
        print(f"{'WRONG' if wrong else 'ok   '} {ticket['id']}  day {day!s:>3}  {answer}" + (f"  worked out: {worked}" if wrong else ""))
    print(f"\n{len(tickets)} tickets, {faults} wrong. " + ", ".join(f"{name}: {n}" for name, n in slices.items()))
    return 1 if faults else 0


if __name__ == "__main__":
    sys.exit(main())

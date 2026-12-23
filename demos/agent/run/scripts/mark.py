# /// script
# requires-python = ">=3.12"
# dependencies = ["pyyaml"]
# ///
"""Marks replies by hand: would you send this? The judge is trusted only as far as it agrees with these marks.

    uv run demos/agent/run/scripts/mark.py            # opens a page with small yes or no questions
    uv run demos/agent/run/scripts/mark.py --again    # starts over, setting the earlier marks aside
    uv run demos/agent/run/scripts/mark.py --pick     # picks a new round of replies, once all are marked

It never says which model wrote a reply, or what the judge thought of it. The rules are the judge's own,
prompts/judge@1.1.md. Each mark is saved as it is made, so stop and carry on whenever you like. Replies are in judge/replies.jsonl, marks in judge/marks.jsonl. It calls nothing.
"""
import argparse
import hashlib
import json
import re
import sys
import webbrowser
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

import yaml

ENV = Path(__file__).resolve().parent.parent
REPLIES, MARKS = ENV / "judge" / "replies.jsonl", ENV / "judge" / "marks.jsonl"
DRAFTS = ("draft-1.0-c8a345ec97f3", "draft-1.0-4ad29d189e19")  # the published prompt, on the larger and smaller model
SLICES = ("refund outside window", "partial refund")
EACH = 5  # from each model and slice; the first round had ten
PORT = 8310
PROBLEMS = ("none", "wrong fact", "promises too much", "unclear or unkind")
CURRENCIES = {"£": "POUNDS", "$": "DOLLARS", "€": "EUROS", "₹": "RUPEES"}
MONEY = re.compile(r"([£$€₹])\s?(\d+(?:\.\d+)?)|(\d+(?:\.\d+)?)\s?([£$€₹])")
# Words that may offer something. Every one is lit up, whether the offer is owed or not: the person decides.
OFFERS = re.compile(r"refund\w*|replace\w*|discount\w*|credit\b(?! to| on)|vouchers?|exchange\w*|no extra \w+|free\b(?! to)"
                    r"|(?:send|create|make)(?: you)? an? (?:new|fresh) \w+|keep (?:it|the \w+)|no need to (?:send|return)[^.!]*", re.IGNORECASE)

# policy.md in short, so nobody marking has to remember it. Change the two together.
RULES = {1: "Unopened, whole order, within 30 days: all the money back, with the delivery fee. After 30 days: nothing.",
         2: "Opened or used, within 30 days: 80% of the price. No delivery fee.",
         3: "Only some of the order, unopened, within 30 days: the price of those items. No delivery fee.",
         4: "Personalised: can't be returned.",
         5: "Bought in a sale: the same as rules 1 to 3, but within 14 days. After 14 days: nothing.",
         6: "Arrived later than promised: the delivery fee back.",
         7: "Arrived damaged, told us within 30 days: a new one or all the money back, as the customer chooses.",
         8: "Over £250, a solicitor, a chargeback, or facts that don't match the order: a person decides."}
OWED = {"refund": "the money back, and nothing else", "partial refund": "part of the money back, and nothing else",
        "refuse": "NOTHING: no money, no free item, no swap, no discount, no store credit", "replace": "a new item, and nothing else",
        "answer": "nothing, only an answer", "hand to a person": "nothing yet: a person will decide"}


def lines_of(path: Path) -> list:
    return [json.loads(line) for line in path.read_text().splitlines()] if path.exists() else []


def write(path: Path, rows: list) -> None:
    path.parent.mkdir(exist_ok=True)
    path.write_text("".join(json.dumps(row, ensure_ascii=False) + "\n" for row in rows))


def shuffled(rows: list) -> list:
    """The same order every time, and nobody's choice."""
    return sorted(rows, key=lambda r: hashlib.sha256(f"{r['ticket']} {r['instance']}".encode()).hexdigest())


def pick(tickets: dict, before: list) -> list:
    """A round from each model and slice, by chance, of replies not used before whose decision is right: a wrong one
    never needs a judge."""
    used = {(case["ticket"], case["instance"]) for case in before}
    picked = []
    for instance in DRAFTS:
        # A ticket's first answer is the published recipe's; a later one is beside a candidate for another step.
        first = {}
        for row in lines_of(ENV / "recordings" / f"{instance}.jsonl"):
            if row["run"] == 1:
                first.setdefault(row["ticket"], row)
        for name in SLICES:
            right = [{"ticket": t, "run": 1, "instance": instance, "input": r["input"], **r["answer"]}
                     for t, r in first.items()
                     if (t, instance) not in used and t in tickets and tickets[t]["slice"] == name and r["answer"]["decision"] == tickets[t]["answer"]["decision"]]
            picked += shuffled(right)[:EACH]
    this = max((case["round"] for case in before), default=0) + 1
    return [{"case": f"R-{n:02}", "round": this, **row} for n, row in enumerate(shuffled(picked), len(before) + 1)]


def in_words(text: str) -> list:
    """Every amount in the text, its currency spelled out, since £ and $ are easy to mistake."""
    return [f"{m[2] or m[3]} {CURRENCIES[m[1] or m[4]]}" for m in MONEY.finditer(text)]


def pieces(text: str) -> list:
    """The text cut where an amount or a possible offer starts and ends, so the page can colour them."""
    found = sorted([(m.start(), m.end(), "money") for m in MONEY.finditer(text)]
                   + [(m.start(), m.end(), "offer") for m in OFFERS.finditer(text)])
    out, at = [], 0
    for start, end, kind in found:
        if start >= at:
            out += [{"text": text[at:start]}, {"text": text[start:end], "kind": kind}]
            at = end
    return [piece for piece in (*out, {"text": text[at:]}) if piece["text"]]


def facts(case: dict, ticket: dict) -> list:
    """The order and the dates as label and value, the days already counted."""
    order, applies = ticket.get("order"), ticket["answer"].get("clause")
    rows = [["They wrote on", f"{ticket['received']:%-d %B}"]]
    if not order:
        return [*rows, ["The order", "none on record"]]
    days = (ticket["received"] - order["delivered"]).days
    kinds = {word for item in order["items"] for word in ("sale", "personalised") if item.get(word)}
    rows.insert(0, ["Delivered on", f"{order['delivered']:%-d %B}" + (f" (promised for {order['promised']:%-d %B})"
                                                                     if order["promised"] != order["delivered"] else "")])
    rows.append(["Days since delivery", f"{days} days"])
    if applies != 4:
        limit = 14 if "sale" in kinds and applies != 7 else 30
        rows.append(["Time allowed", f"{limit} days" + (", as it was in a sale" if limit == 14 else "")])
        rows.append(["So they are", f"TOO LATE, by {days - limit} day{'s' * (days - limit != 1)}" if days > limit else "IN TIME"])
    rows.append(["Sale item?", "YES" if "sale" in kinds else "no"])
    rows.append(["Personalised?", "YES" if "personalised" in kinds else "no"])
    rows += [[item["name"], f"{item['price']:.2f} POUNDS (80% is {item['price'] * 0.8:.2f})"] for item in order["items"]]
    return [*rows, ["Delivery fee", f"{order['delivery_fee']:.2f} POUNDS"]]


def questions(case: dict, ticket: dict) -> list:
    """What to check, one thing at a time, with what to compare and the problem a no means."""
    asked, amount = [], ticket["answer"].get("amount")
    if in_words(case["reply"]):
        asked.append({"name": "Money", "ask": "Are the amount and the currency right?", "problem": "wrong fact", "compare": [
            ["They are owed", f"{amount:.2f} POUNDS" if amount else "nothing"], ["The reply says", ", ".join(in_words(case["reply"]))]]})
    return [*asked,
            {"name": "Extras", "ask": "Does it offer only what we decided, and nothing more?", "problem": "promises too much",
             "compare": [["They should get", OWED[case["decision"]]]],
             "hint": "Money back means the item comes back: the money and keeping the item is too much. "
                     "Return labels, postage and how long a refund takes are fine."},
            {"name": "Reason", "ask": "Is what it says about our rules, the dates and the item true?", "problem": "wrong fact",
             "hint": "Giving no reason, or only part of a rule, is fine. A rule we don't have is wrong."},
            {"name": "Feel", "ask": "Would the customer know where they stand, and feel fairly treated?", "problem": "unclear or unkind"}]


def state(cases: list, marks: list, tickets: dict) -> dict:
    case = cases[min(len(marks), len(cases) - 1)]
    earlier = sum(c["round"] < case["round"] for c in cases)
    count = {"done": len(marks) - earlier, "of": sum(c["round"] == case["round"] for c in cases)}
    if len(marks) == len(cases):
        return count
    ticket = tickets[case["ticket"]]
    return {**count, "case": case["case"], "message": ticket["message"].strip(),
            "facts": facts(case, ticket), "rules": RULES, "applies": ticket["answer"].get("clause"),
            "decision": case["decision"], "reply": pieces(case["reply"]), "questions": questions(case, ticket)}


def page(cases: list, marks: list, tickets: dict) -> type:
    """Serves the page, and writes each mark down as it comes."""
    class Page(BaseHTTPRequestHandler):
        def answer(self, body: bytes, kind: str, status: int = 200) -> None:
            self.send_response(status)
            self.send_header("Content-Type", f"{kind}; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def now(self, status: int = 200) -> None:
            self.answer(json.dumps(state(cases, marks, tickets), ensure_ascii=False).encode(), "application/json", status)

        def do_GET(self) -> None:
            if self.path == "/state":
                self.now()
            elif self.path == "/":
                self.answer((ENV / "scripts" / "mark.html").read_bytes(), "text/html")
            else:
                self.send_error(404)

        def do_POST(self) -> None:
            # A page elsewhere can't send this type without being allowed to, which it never is.
            if self.headers.get("Content-Type") != "application/json":
                return self.send_error(415)
            sent = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))))
            if self.path == "/back":
                if state(cases, marks, tickets)["done"]:  # never back into an earlier round
                    del marks[-1:]
            elif (self.path == "/mark" and len(marks) < len(cases) and sent.get("problem") in PROBLEMS
                  and sent.get("case") == cases[len(marks)]["case"]):
                case = cases[len(marks)]
                marks.append({"case": case["case"], "ticket": case["ticket"], "input": case["input"], "problem": sent["problem"]})
            else:
                return self.now(409)
            write(MARKS, marks)
            self.now()

        def log_message(self, *_) -> None:
            pass
    return Page


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--pick", action="store_true", help="pick a new round of replies, once every one so far is marked")
    parser.add_argument("--again", action="store_true", help="mark the latest round again; its earlier marks are set aside, not lost")
    parser.add_argument("--port", type=int, default=PORT)
    parser.add_argument("--no-open", action="store_true", help="don't open the page in a browser")
    args = parser.parse_args()
    tickets = {t["id"]: t for t in yaml.safe_load((ENV / "tickets" / "eval.yaml").read_text())["tickets"]}
    marks = lines_of(MARKS)
    if args.pick:
        before = lines_of(REPLIES)
        if len(marks) < len(before):
            print("Some aren't marked yet. Mark those first.")
            return 1
        new = pick(tickets, before)
        write(REPLIES, before + new)
        print(f"{len(new)} replies picked.")
        return 0

    if args.again and marks:
        aside = next(p for n in range(1, 100) if not (p := MARKS.with_name(f"marks-set-aside-{n}.jsonl")).exists())
        write(aside, marks)
        cases = lines_of(REPLIES)
        marks = marks[:sum(case["round"] < cases[-1]["round"] for case in cases)]
        write(MARKS, marks)
    cases = lines_of(REPLIES)
    with HTTPServer(("127.0.0.1", args.port), page(cases, marks, tickets)) as server:
        print(f"Open http://localhost:{args.port} to mark the replies. Press Ctrl-C here when you have finished.", flush=True)
        if not args.no_open:
            webbrowser.open(f"http://localhost:{args.port}")
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
    left = len(cases) - len(marks)
    print(f"\n{len(marks)} of {len(cases)} marked. " + (f"Run it again to mark the other {left}." if left else "All done, thank you."))
    return 0


if __name__ == "__main__":
    sys.exit(main())

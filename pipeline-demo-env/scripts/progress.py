"""Shows how far work has got, beside whether what is expected of it will be met: ./demo progress [day | name].

Reads what the app answers from standard input (/expectations, or /expectations/stories with --story) and works nothing out: the
states are the app's. A dot is a state somebody saw; a line running through one says that it was passed, and that nobody
told us."""
import datetime
import json
import sys
import textwrap

STATES = ("new", "started", "running", "complete", "success")
AT = (0, 5, 14, 23, 33)
WIDTH = 34
STANDS = {"waiting": "on track", "in_danger": "IN DANGER", "chasing": "LATE", "met": "met", "breached": "not met",
           "called_off": "called off", "not known": "not known"}
OVER = ("met", "breached", "called_off")
RECENT = 7


def day(text, short=False):
    d = datetime.date.fromisoformat(text[:10])
    return f"{d:%a} {d.day} {d:%b}" if short else f"{d:%A} {d.day} {d:%B}"


def bar(work):
    """The states reached, as dots on a line; the last is a cross where the work failed."""
    seen = [r["state"].lower() for r in work["reached"]]
    failed = seen[-1] == "failed"
    last = AT[-1] if failed else AT[STATES.index(seen[-1])]
    line = ["─"] * last + [" "] * (WIDTH - last)
    for s in seen:
        if s != "failed":
            line[AT[STATES.index(s)]] = "●"
    line[last] = "✗" if failed else "●"
    return "".join(line)


HEAD = "".join(s.ljust((AT[i + 1] if i < 4 else AT[i] + 9) - AT[i]) for i, s in enumerate(STATES))


def standing(p):
    """Where the expectation stands, in words."""
    word = STANDS[p["state"]]
    return word if p["state"] in OVER or "on" not in p else f"{word}, due {day(p['on'], True)}"


def row(name, work, words, width):
    return f"{name:<{width}}  {bar(work)}     {words}".rstrip()


def settled(p, today):
    """The day something over was over, if that was in the last week; None if it was before."""
    since = datetime.date.fromisoformat(p["since"][:10])
    return (today - since).days < RECENT


def view(out):
    if out["day"] is None:
        return ["Nothing is expected yet."]
    today = datetime.date.fromisoformat(out["day"])
    shown = [p for p in out["asked"] if p["state"] not in OVER or settled(p, today)]
    rows = [(o["what"], o["work"], STANDS[o["state"]]) for o in out["ours"]]
    groups = [("Made here, last night", rows)] if rows else []
    rows = []
    for p in shown:
        if p["parts"]:
            rows.append((f"{p['what']}", None, standing(p)))
            rows += [("  " + q["what"], q["work"], STANDS[q["state"]]) for q in p["parts"]]
        else:
            rows.append((p["what"], p["work"], standing(p)))
    if rows:
        groups.append(("Resting on other people, or on a day to come", rows))
    width = max((len(r[0]) for _, g in groups for r in g), default=0)
    lines = [" " * (width + 2) + HEAD + " the expectation"]
    for title, rows in groups:
        lines += [title + ":"]
        for name, work, words in rows:
            lines.append(row(name, work, words, width) if work else f"{name:<{width}}  {'':<{WIDTH}}     {words}")
    older = len(out["asked"]) - len(shown)
    if older:
        lines += ["", f"Left out: {older} that {'was' if older == 1 else 'were'} over more than a week before."]
    return lines


def story(stories):
    lines = []
    for s in stories:
        if lines:
            lines.append("")
        lines.append(f"{s['what']}, for {day(s['on'])}" + (f": asked of {s['of']}" if s.get("of") else ": expected of us"))
        lines.append(" " * 14 + HEAD + " the expectation")
        for then in s["days"]:
            tries = then["work"]["tries"]
            words = STANDS[then["state"]] + (f" (try {tries})" if tries > 1 else "")
            lines.append(row(f"  {day(then['day'], True)}", then["work"], words, 12))
            if then.get("said"):
                lines += textwrap.wrap(then["said"], 94, initial_indent=" " * 14, subsequent_indent=" " * 14)
    return lines


if __name__ == "__main__":
    answer = json.load(sys.stdin)
    print("\n".join(story(answer) if "--story" in sys.argv else view(answer)))

"""Shows how the pipelines rest on one another: ./demo network [day].

Reads what the app answers from standard input (/network) and works nothing out: where each stands, and by when it needs
what it rests on, are the app's. Each is drawn under what it rests on; one that rests on several is under the last."""
import datetime
import json
import sys

from progress import PROMISE


def when(text):
    if text is None:
        return "-"
    at = datetime.datetime.fromisoformat(text.replace("Z", "+00:00"))
    return f"{at:%a} {at.day} {at:%b %H:%M}"


def here(link):
    """How much of what it rests on is there."""
    if link["cycles"] > 1:
        return f"{link['here']} of {link['cycles']} nights here"
    return "here" if link["here"] else "not here"


def view(out):
    nodes = out["nodes"]
    needed = {n["name"]: [o for o in n["on"] if o["goesOn"] is None] for n in nodes}
    rows = []

    def draw(node, depth):
        under = needed[node["name"]]
        rows.append(("  " * depth + node["what"], PROMISE[node["state"]], when(node["giveUp"]),
                     when(node["by"]) if under else "", ", ".join(here(o) for o in under)))
        for other in nodes:
            if needed[other["name"]] and needed[other["name"]][-1]["name"] == node["name"]:
                draw(other, depth + 1)

    for node in nodes:
        if not needed[node["name"]]:
            draw(node, 0)
    rows.insert(0, ("", "the promise", "no later than", "needs it by", "what it rests on"))
    widths = [max(len(r[i]) for r in rows) for i in range(5)]
    lines = ["  ".join(c.ljust(w) for c, w in zip(r, widths)).rstrip() for r in rows]
    without = [f"{n['what']} can go on without “{o['what']}”, {o['goesOn']}." for n in nodes for o in n["on"] if o["goesOn"]]
    return lines + ([""] + without if without else [])


if __name__ == "__main__":
    print("\n".join(view(json.load(sys.stdin))))

"""Draws how the pipelines rest on one another, morning by morning: ./demo picture [from] [to].

Reads what the app answers for each morning from standard input (a list of /network answers), and writes one page to
standard output. It works nothing out about where anything stands: the states, the dates and what is late are the app's.
Unless it is told which mornings to draw (--all), it picks the latest trouble: from the morning before it to the one when
it was over. A morning that is the same as the one before isn't drawn again. The page needs no network."""
import json
import sys
import textwrap
from html import escape

from network import when
from progress import STANDS, day

BOX, GAP, HIGH, ROW, TOP = 200, 124, 92, 122, 24
COLOURS = {"waiting": "track", "in_danger": "danger", "chasing": "late", "met": "met", "breached": "missed"}


def troubled(m):
    return bool(m["causes"]) or any(n["state"] in ("in_danger", "chasing") for n in m["nodes"])


def latest_trouble(mornings):
    """The latest stretch of mornings with trouble, with one before it and one after; or the last morning, if none has."""
    bad = [i for i, m in enumerate(mornings) if troubled(m)]
    if not bad:
        return mornings[-1:]
    first = last = bad[-1]
    while first - 1 in bad:
        first -= 1
    return mornings[max(0, first - 1):last + 2]


def looks(m):
    """What makes a morning worth a picture of its own: not that one more night has gone as it should."""
    return m["month"], m["causes"], [(n["name"], n["state"], [(o["name"], o["late"], o["until"]) for o in n["on"]])
                                     for n in m["nodes"]]


def together(mornings):
    """Each morning that looks different from the one before, with the days that then looked the same."""
    out = []
    for m in mornings:
        if out and looks(out[-1][0]) == looks(m):
            out[-1][1].append(m["day"])
        else:
            out.append((m, []))
    return out


def needed(node):
    return [o for o in node["on"] if o["goesOn"] is None]


def places(nodes):
    """Where each box goes: one column further on than all it rests on, and each column centred."""
    column = {}
    for n in nodes:  # each comes after all it rests on
        column[n["name"]] = max((column[o["name"]] + 1 for o in needed(n)), default=0)
    columns = [[n["name"] for n in nodes if column[n["name"]] == c] for c in range(max(column.values(), default=0) + 1)]
    most = max(map(len, columns))
    return {name: (c * (BOX + GAP), TOP + (most - len(names)) * ROW / 2 + i * ROW)
            for c, names in enumerate(columns) for i, name in enumerate(names)}, most


def detail(node, nodes):
    """The line under where it stands: what that means today."""
    late = any(o["late"] for o in needed(node))
    if node["state"] == "in_danger" and node["by"]:
        return f"can't wait past {when(node['by'])}"
    if node["state"] == "waiting" and late:
        return f"can wait until {when(node['by'])}"
    if node["state"] == "breached":
        came = [o for n in nodes for o in n["on"] if o["name"] == node["name"] and o["cycles"] and o["here"] == o["cycles"]]
        return "here now, too late" if came else f"was due {when(node['giveUp'])}"
    if node["state"] == "met":
        return "done"
    if node["state"] == "chasing":
        return f"no later than {when(node['giveUp'])}"
    return f"due {when(node['giveUp'])}" if node["giveUp"] else ""


def arrow(link, start, end, passed):
    x1, y1, x2, y2 = start[0] + BOX, start[1] + HIGH / 2, end[0], end[1] + HIGH / 2
    kind = "ok" if not link["late"] else "passed" if passed else "stopped"
    x2 -= 14 if kind == "stopped" else 7
    middle = (x1 + x2) / 2
    out = [f'<path class="{kind}" d="M{x1} {y1}C{middle} {y1} {middle} {y2} {x2} {y2}"'
           + ("/>" if kind == "stopped" else f' marker-end="url(#{kind})"/>')]
    if kind == "stopped":
        out.append(f'<path class="bar" d="M{x2 + 2} {y2 - 13}V{y2 + 13}"/>')
    words = [f"{link['here']} of {link['cycles']} nights"] if link["cycles"] > 1 else []
    if link["late"]:
        words += ["late until", when(link["until"])] if link["until"] else ["late, and nobody", "can say until when"]
    # Above a level line; beside one that slopes, on the side away from the others.
    x, y = (x1 + end[0]) / 2, (y1 + y2) / 2
    first = y2 + 32 if y2 > y1 else y2 - (6 if y1 == y2 else 22) - 14 * (len(words) - 1)
    if y1 != y2:
        x = end[0] - 52
    for i, w in enumerate(words):
        out.append(f'<text class="on{" bad" if link["late"] and i >= len(words) - 2 else ""}" x="{x}" y="{first + 14 * i}">{escape(w)}</text>')
    return "".join(out)


def svg(m):
    at, most = places(m["nodes"])
    wide = max(x for x, _ in at.values()) + BOX
    parts = []
    for n in m["nodes"]:
        passed = n["state"] not in ("waiting", "met")
        parts += [arrow(o, at[o["name"]], at[n["name"]], passed) for o in needed(n)]
    for n in m["nodes"]:
        x, y = at[n["name"]]
        name = textwrap.wrap(n["what"], 25)[:2]
        middle, first = x + BOX / 2, y + (30 if len(name) == 1 else 22)
        parts.append(f'<rect class="{COLOURS.get(n["state"], "unknown")}" x="{x + 1}" y="{y}" width="{BOX - 2}" height="{HIGH}" rx="9"/>')
        parts += [f'<text class="name" x="{middle}" y="{first + 16 * i}">{escape(w)}</text>' for i, w in enumerate(name)]
        parts.append(f'<text class="stands" x="{middle}" y="{y + 60}">{escape(STANDS[n["state"]])}</text>')
        parts.append(f'<text class="detail" x="{middle}" y="{y + 78}">{escape(detail(n, m["nodes"]))}</text>')
    said = "; ".join(f"{n['what']}: {STANDS[n['state']]}" for n in m["nodes"])
    return (f'<div class="wide"><svg viewBox="0 0 {wide} {TOP + most * ROW - (ROW - HIGH) + 34}" role="img" '
            f'aria-label="{escape(said, quote=True)}">{"".join(parts)}</svg></div>')


def changed(before, m):
    """What is new since the morning drawn before it, in words."""
    if before is None:
        return []
    out = [f"It starts here: {c}" for c in m["causes"] if c not in before["causes"]]
    if before["causes"] and not m["causes"]:
        out.append("What was late is here now.")
    was = {n["name"]: n["state"] for n in before["nodes"]}
    for n in m["nodes"]:
        old = was.get(n["name"])
        if old and old != n["state"]:
            out.append(f"{n['what']}: {STANDS[n['state']]}, where it was {STANDS[old]}.")
    return out


PAGE = """<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>How the pipelines rest on one another</title><style>
:root { --ink: #1f2328; --sub: #57606a; --paper: #fff; --page: #f6f8fa; --edge: #8c959f; --line: #d0d7de;
  --met: #1a7f37; --met-bg: #dafbe1; --track: #0969da; --track-bg: #ddf4ff; --danger: #9a6700; --danger-bg: #fff3b0; --late: #cf222e; --late-bg: #ffebe9; }
@media (prefers-color-scheme: dark) { :root { --ink: #e6edf3; --sub: #9da7b1; --paper: #161b22; --page: #0d1117; --edge: #7d8590; --line: #30363d;
  --met: #3fb950; --met-bg: #12341d; --track: #58a6ff; --track-bg: #0d2a4a; --danger: #d9a520; --danger-bg: #3a2c05; --late: #ff7b72; --late-bg: #42181a; } }
body { font: 16px/1.5 -apple-system, "Segoe UI", Helvetica, Arial, sans-serif; color: var(--ink); background: var(--page); margin: 0 auto; max-width: 1240px; padding: 32px 20px; }
h1 { font-size: 26px; margin: 0 0 4px; } h2 { font-size: 18px; margin: 0; } p { margin: 0 0 8px; max-width: 75ch; } .sub { color: var(--sub); font-size: 14px; }
section { background: var(--paper); border: 1px solid var(--line); border-radius: 10px; padding: 16px 20px; margin: 18px 0; }
ul { margin: 6px 0 10px; padding-left: 20px; } .wide { overflow-x: auto; } svg { display: block; width: 100%; min-width: 860px; height: auto; margin-top: 12px; }
text { text-anchor: middle; fill: var(--ink); font-size: 12px; } .name { font-size: 14px; font-weight: 600; } .stands { font-size: 14px; font-weight: 700; }
.detail, .on { fill: var(--sub); } .on.bad { fill: var(--late); } rect { stroke-width: 1.5; }
rect.met { fill: var(--met-bg); stroke: var(--met); } rect.track { fill: var(--track-bg); stroke: var(--track); } rect.unknown { fill: none; stroke: var(--edge); }
rect.danger { fill: var(--danger-bg); stroke: var(--danger); stroke-width: 2.5; } rect.late { fill: var(--late-bg); stroke: var(--late); stroke-width: 2.5; }
rect.missed { fill: var(--paper); stroke: var(--late); stroke-dasharray: 6 4; } path { fill: none; stroke-width: 2; }
path.ok { stroke: var(--edge); } path.passed { stroke: var(--late); stroke-width: 2.5; } path.stopped { stroke: var(--late); stroke-dasharray: 5 4; } path.bar { stroke: var(--track); stroke-width: 4; }
marker path { stroke: none; } #ok path { fill: var(--edge); } #passed path { fill: var(--late); }
</style></head><body>
<svg style="position:absolute;width:0;height:0;min-width:0" aria-hidden="true"><defs>
<marker id="ok" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="5" markerHeight="5" orient="auto"><path d="M0 0L10 5L0 10z"/></marker>
<marker id="passed" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="5" markerHeight="5" orient="auto"><path d="M0 0L10 5L0 10z"/></marker></defs></svg>
<h1>How the pipelines rest on one another</h1>
<p>MORNINGS</p>
<p class="sub">Each pipeline rests on the one its arrow comes from. A solid red arrow is lateness that reaches it. A dashed one, ended by
a bar, is lateness it has time for, so it goes no further.</p>
SECTIONS
</body></html>"""


def page(mornings, every=False):
    chosen = together(mornings if every else latest_trouble(mornings))
    sections, before = [], None
    for m, same in chosen:
        news = "".join(f"<li>{escape(c)}</li>" for c in changed(before, m))
        same = (f'<p class="sub">The same {"until" if len(same) > 1 else "on"} {day(same[-1])}.</p>' if same else "")
        sections.append(f'<section><h2>{day(m["day"])}, 06:00</h2><p class="sub">For the night of {day(m["night"])}, and '
                        f'the month it is in.</p>{same}{f"<ul>{news}</ul>" if news else ""}{svg(m)}</section>')
        before = m
    words = ("Nothing is late: this is how things stand." if not any(troubled(m) for m, _ in chosen)
             else "One picture for each morning on which something changed, from the app's own records.")
    return PAGE.replace("MORNINGS", words).replace("SECTIONS", "\n".join(sections))


if __name__ == "__main__":
    print(page(json.load(sys.stdin), "--all" in sys.argv))

#!/usr/bin/env python3
"""Draws the shapes a run of the pricing demo really had, from what it recorded while it ran.

    python3 amorphic-demo-env/scripts/picture.py                  # a page from your own run (./demo picture)
    python3 amorphic-demo-env/scripts/picture.py --list           # every shape a quote ran on, in order
    python3 amorphic-demo-env/scripts/picture.py --keep FILE      # keep a small copy of the run, to draw again later
    python3 amorphic-demo-env/scripts/picture.py --from FILE      # a page from a copy kept before

It only reads .run/records (topology.jsonl and decisions.jsonl) and writes one page. A run is cut into periods, one for
each decision that changed the routing, and each period is drawn with who answered, what share of the requests each
answered, and who decided. Nothing to install, and the page needs no network (docs/topology-picture-plan.md).
"""
import argparse
import json
import re
import sys
from bisect import bisect_right
from datetime import datetime, timezone
from html import escape
from pathlib import Path

ENV = Path(__file__).resolve().parent.parent
LANGUAGES = {"python": "Python", "java": "Java"}
OUTCOME = "quote"


def when(text):
    return datetime.fromisoformat(text.replace("Z", "+00:00"))


def title(logical):
    """What a box is called on the page, from the address it realises: Java 1.1."""
    m = re.fullmatch(r"pkg:[^/]+/([^@?]+)(?:@([^?]+))?(?:\?(.*))?", logical)
    if not m:
        raise ValueError(f"can't read the address {logical}")
    language = dict(q.split("=", 1) for q in (m.group(3) or "").split("&") if q).get("lang", "")
    return f"{LANGUAGES.get(language, language or m.group(1))} {m.group(2) or ''}".strip()


def boxes(topology):
    """Who took part in one shape: [(box, used)]. The names are read here and nowhere else (the plan, "Parked: one way
    to name things"). A box is the pair of names, since two versions can share a physical name."""
    steps = {}
    for role in topology["roles"]:
        steps.setdefault(role["step"], []).append(role)
    out = []
    for roles in steps.values():
        # Where a canary took part it gave the answer, and the serving version was compared with it.
        answers = "canary" if any(r["role"] == "canary" for r in roles) else "serve"
        for r in roles:
            # Nothing said who answered: show where it was asked, never a made-up name.
            who = r["instance"] or {"identity": f"unknown, at {r['handle']}", "realises": r["resolved"]}
            out.append(({"logical": who["realises"], "identity": who["identity"], "inside": r["binding"] == "local",
                         "unexpected": who["realises"] != r["resolved"]}, r["role"] == answers))
    return out


def decided(decision):
    """Who decided, and why, in words."""
    how = decision["how"]
    step = re.fullmatch(r"stage-(.+)\.yaml", decision.get("why") or "")
    if how.startswith("by hand"):
        what = f"step {step.group(1)}, set by hand" if step else "set by hand"
        return f"{decision['by']}: {what}" + (", with the app deployed" if "deploying" in how else "") + "."
    return f"Approved by {decision['by']}. The governor said: {decision['why']}"


def read(records):
    """The run, cut into periods between the decisions that changed the routing: a small dict that can be kept."""
    shapes, calls = {}, []
    for number, line in enumerate((records / "topology.jsonl").read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip():
            continue
        entry = json.loads(line)
        if "topology" in entry:
            shapes[entry["topology"]["address"]] = entry["topology"]
        elif "call" in entry:
            calls.append(entry["call"])
        else:
            raise ValueError(f"topology.jsonl:{number} is neither a topology nor a call")
    ours = [c for c in calls if shapes[c["topology"]]["name"] == OUTCOME]
    if not ours:
        raise ValueError("no quote has run yet")
    envelopes = {c["envelope"] for c in ours}
    # One request writes a line for itself and one for each call it led to. Only the request counts.
    requests = sorted(((when(c["at"]), c["topology"], c["generation"]) for c in ours
                       if not envelopes.intersection(c["causedBy"])))

    decisions_file = records / "decisions.jsonl"
    decisions = [json.loads(line) for line in decisions_file.read_text(encoding="utf-8").splitlines() if line.strip()] \
        if decisions_file.exists() else []
    # Only routing changes cut the run. An approval that needs the app rebuilt takes effect when it is redeployed, so
    # the redeploy carries the approval's words.
    approvals = {d["proposal"]: d for d in decisions if d.get("proposal") and d["how"].startswith("approved")}
    cuts = []
    for d in decisions:
        if d["change"] != "table" or d["how"] == "approved, needs the app redeployed":
            continue
        source = approvals.get(d.get("proposal"), d) if d["how"] == "redeployed for an approval" else d
        cuts.append((when(d["at"]), decided(source), d["how"] == "redeployed for an approval" or "deploying" in d["how"],
                     d.get("generation")))
    cuts.sort(key=lambda cut: cut[0])
    if not cuts or cuts[0][0] > requests[0][0]:
        cuts.insert(0, (requests[0][0], "Before any decision was recorded.", False, None))

    starts = [cut[0] for cut in cuts]
    periods = [{"from": at.isoformat(), "decided": words, "rebuilt": rebuilt, "requests": 0, "boxes": {}, "shapes": set()}
               for at, words, rebuilt, _ in cuts]
    for at, address, generation in requests:
        # A request belongs to the routing it ran on. One that set out just before a change can finish just after it,
        # so it goes to the latest cut of its own table generation (numbers start again when the app is redeployed).
        index = bisect_right(starts, at) - 1
        for back in range(index, max(index - 3, -1), -1):
            if cuts[back][3] == generation:
                index = back
                break
        period = periods[index]
        period["requests"] += 1
        period["shapes"].add(address)
        for box, used in boxes(shapes[address]):
            key = f"{box['logical']} {box['identity']}"
            held = period["boxes"].setdefault(key, dict(box, answered=0, compared=0, unexpected=0))
            held["answered" if used else "compared"] += 1
            held["unexpected"] += box["unexpected"]
    for period, nxt in zip(periods, starts[1:] + [requests[-1][0]]):
        period["to"] = nxt.isoformat()
        period["boxes"] = list(period["boxes"].values())
        period["shapes"] = len(period["shapes"])
    return {"outcome": OUTCOME, "ran": requests[0][0].date().isoformat(), "shapes": len({a for _, a, _ in requests}),
            "requests": len(requests), "periods": periods}


def share(n, of):
    """A share in words: all, none, or a percentage, never a misleading 100% or 0%."""
    if n == of:
        return "all"
    p = 100 * n / of
    return "under 1%" if p < 1 else "over 99%" if p > 99 else f"{p:.0f}%"


def changed(before, after):
    """What is different from the period before, in words."""
    if before is None:
        return ["The start."]
    if after["requests"] == 0:
        return []

    def state(period):
        # A box that only took part by surprise isn't part of the shape that was meant; the picture shows it anyway.
        return {(b["logical"], b["identity"], b["inside"]): b for b in period["boxes"]
                if b["unexpected"] < b["answered"] + b["compared"]}
    was, now = state(before), state(after)
    out = []
    for key, box in now.items():
        name, place = title(box["logical"]), "inside the app" if box["inside"] else "as a service"
        old = was.get(key)
        if old is None:
            out.append(f"{name} joins {place}" + (", and answers." if box["answered"] else ". Its answer is only compared."))
        elif box["answered"] and not old["answered"]:
            out.append(f"{name} answers now" + ("." if box["answered"] == after["requests"] else ", for some requests."))
        elif old["answered"] and not box["answered"]:
            out.append(f"{name}'s answer is only compared now.")
        elif box["answered"] != after["requests"] and old["answered"] != before["requests"]:
            out.append(f"{name}'s share changes, from {share(old['answered'], before['requests'])} "
                       f"to {share(box['answered'], after['requests'])}.")
        elif box["answered"] == after["requests"] and old["answered"] != before["requests"]:
            out.append(f"{name} answers every request now.")
    for key, box in was.items():
        if key not in now:
            out.append(f"{title(box['logical'])}, {'inside the app' if box['inside'] else 'the service'}, is gone.")
    if after["rebuilt"] and before["requests"]:
        out.append("The app was rebuilt.")
    return out or ["Nothing that answers changed."]


W, H = 330, 210


def svg(period):
    """The app on the left with what runs inside it, and the separate services on the right."""
    total = period["requests"]

    def order(b):
        return (not b["answered"], b["unexpected"] > 0)
    inside = sorted((b for b in period["boxes"] if b["inside"]), key=order)
    outside = sorted((b for b in period["boxes"] if not b["inside"]), key=order)
    out = []

    def box(b, x, y, w):
        used = b["answered"] > 0
        if used:
            note = "answers" if b["answered"] == total else f"answers {share(b['answered'], total)}"
        else:
            note = "only compared"
        if b["unexpected"]:
            note = f"unexpected, {b['unexpected']:,} quote" + ("" if b["unexpected"] == 1 else "s")
        out.append(f'<rect class="{"used" if used else "compared"}" x="{x}" y="{y}" width="{w}" height="56" rx="7"/>'
                   f'<text x="{x + w / 2}" y="{y + 25}" class="name">{escape(title(b["logical"]))}</text>'
                   f'<text x="{x + w / 2}" y="{y + 42}" class="small">{escape(note)}</text>')

    app_w = 130 if outside else 180
    app_x = 12 if outside else (W - app_w) / 2
    height = max(H, 70 + 68 * len(inside), 40 + 66 * len(outside))
    out.append(f'<rect class="app" x="{app_x}" y="14" width="{app_w}" height="{height - 28}" rx="10"/>'
               f'<text x="{app_x + app_w / 2}" y="38" class="name">the app</text>')
    for n, b in enumerate(inside):
        box(b, app_x + 12, 56 + n * 68, app_w - 24)
    gap = height / (len(outside) + 1)
    for n, b in enumerate(outside):
        y = gap * (n + 1)
        box(b, 206, y - 28, 112)
        used = b["answered"] > 0
        out.append(f'<path class="{"used" if used else "compared"}" d="M{app_x + app_w} {y}H200" '
                   f'marker-end="url(#{"a" if used else "b"})"/>')
    label = escape(words(period))
    return f'<svg viewBox="0 0 {W} {height}" role="img" aria-label="{label}"><title>{label}</title>{"".join(out)}</svg>'


def words(period):
    """One period in a sentence, for --list and for people who can't see the picture."""
    if not period["requests"]:
        return "No quotes ran."
    total = period["requests"]
    parts = []
    for b in sorted(period["boxes"], key=lambda b: -b["answered"]):
        where = "inside the app" if b["inside"] else "a service"
        odd = f", not the version asked for, {b['unexpected']:,} quotes" if b["unexpected"] else ""
        role = f"answers {share(b['answered'], total)}" if b["answered"] else "is only compared"
        parts.append(f"{title(b['logical'])} ({where}{odd}) {role}")
    return "; ".join(parts)


PAGE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>The shapes a quote ran on</title><style>
:root {{ --ink: #1f2328; --sub: #57606a; --paper: #fff; --page: #f6f8fa; --edge: #8c959f; --used: #1a7f37; --used-bg: #dafbe1; --odd: #9a6700; }}
@media (prefers-color-scheme: dark) {{ :root {{ --ink: #e6edf3; --sub: #9da7b1; --paper: #161b22; --page: #0d1117; --edge: #7d8590; --used: #3fb950; --used-bg: #12341d; --odd: #d29922; }} }}
body {{ font: 16px/1.5 -apple-system, "Segoe UI", Helvetica, Arial, sans-serif; color: var(--ink); background: var(--page); margin: 0 auto; max-width: 1120px; padding: 32px 20px; }}
h1 {{ font-size: 26px; margin: 0 0 4px; }} h2 {{ font-size: 17px; margin: 0 0 4px; }}
p {{ margin: 0 0 8px; max-width: 70ch; }} .sub, .names {{ color: var(--sub); font-size: 14px; }}
.shapes {{ display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 18px; margin: 24px 0; }}
.shape {{ background: var(--paper); border: 1px solid var(--edge); border-radius: 10px; padding: 16px; min-width: 0; }}
.empty {{ background: none; border-style: dashed; }}
svg {{ width: 100%; height: auto; display: block; margin: 10px 0; }} ul {{ margin: 10px 0; padding-left: 20px; }}
.decided {{ font-size: 14px; border-left: 3px solid var(--edge); padding-left: 10px; color: var(--sub); }}
.names {{ overflow-wrap: anywhere; }} .names code {{ font-size: 12px; }} summary {{ cursor: pointer; }}
text {{ text-anchor: middle; fill: var(--ink); }} .name {{ font-size: 15px; font-weight: 600; }} .small {{ font-size: 12px; fill: var(--sub); }}
rect.app {{ fill: none; stroke: var(--ink); stroke-width: 1.5; }} rect.used {{ fill: var(--used-bg); stroke: var(--used); stroke-width: 2; }}
rect.compared {{ fill: none; stroke: var(--edge); stroke-width: 1.5; stroke-dasharray: 5 4; }}
path.used {{ stroke: var(--used); stroke-width: 2.5; }} path.compared {{ stroke: var(--edge); stroke-width: 1.8; stroke-dasharray: 5 4; }}
</style></head><body>
<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>
<marker id="a" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="5" markerHeight="5" orient="auto"><path d="M0 0L10 5L0 10z" style="fill:var(--used)"/></marker>
<marker id="b" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L10 5L0 10z" style="fill:var(--edge)"/></marker></defs></svg>
<h1>How the system that prices a quote changed shape</h1>
<p>Drawn from what the demo recorded while it ran on {day}, not from what was planned: {requests} quotes, cut where a
person changed the routing. {source}</p>
<p class="sub">Solid green: the answer the customer was given. Dashed: asked the same thing, and only compared. A box
inside the app runs in the app. A box outside is a separate service.</p>
<div class="shapes">{periods}</div>
</body></html>
"""


def page(run, source):
    parts, before = [], None
    for number, period in enumerate(run["periods"], 1):
        start, end = when(period["from"]).astimezone(), when(period["to"]).astimezone()
        seconds = max(1, round((end - start).total_seconds()))
        heading = f"{number}. {start:%H:%M:%S}"
        decided_by = f'<p class="decided">{escape(period["decided"])}</p>'
        if not period["requests"]:
            parts.append(f'<section class="shape empty"><h2>{heading}</h2>{decided_by}'
                         f'<p class="sub">No quotes ran for {seconds} seconds' +
                         (", while the app was rebuilt." if run["periods"][number]["rebuilt"] else ".") + "</p></section>"
                         if number < len(run["periods"]) else "")
            continue
        names = "".join(f"<li><code>{escape(b['identity'])}</code><br>is a <code>{escape(b['logical'])}</code></li>"
                        for b in period["boxes"])
        what = "".join(f"<li>{escape(one)}</li>" for one in changed(before, period))
        what += "".join(f"<li>For {b['unexpected']:,} of them, {title(b['logical'])} answered where something else was "
                        "asked for, while it was being swapped in.</li>" for b in period["boxes"] if b["unexpected"])
        shapes = "" if period["shapes"] == 1 else f" It had {period['shapes']} shapes, drawn together."
        parts.append(f'<section class="shape"><h2>{heading}</h2>{decided_by}{svg(period)}<ul>{what}</ul>'
                     f'<p class="sub">{period["requests"]:,} quotes in {seconds} seconds.{shapes}</p>'
                     f'<details class="names"><summary>What each box is</summary><ul>{names}</ul></details></section>')
        before = period
    day = datetime.fromisoformat(run["ran"])
    return PAGE.format(day=f"{day.day} {day:%B %Y}", requests=f"{run['requests']:,}", source=escape(source),
                       periods="".join(parts))


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--records", type=Path, default=ENV / ".run/records", help="the run's records folder")
    parser.add_argument("--from", dest="kept", type=Path, help="draw from a copy kept with --keep instead")
    parser.add_argument("--keep", type=Path, help="keep a small copy of the run in this file, and draw nothing")
    parser.add_argument("--out", type=Path, default=ENV / ".run/picture.html")
    parser.add_argument("--list", action="store_true", help="list the periods in words, and draw nothing")
    args = parser.parse_args()
    try:
        if args.kept:
            run, source = json.loads(args.kept.read_text(encoding="utf-8")), f"This is a copy kept in {args.kept.name}."
        elif (args.records / "topology.jsonl").exists():
            run, source = read(args.records), "This is your own run."
        else:
            sys.exit(f"picture: nothing recorded in {args.records}. Run ./demo tour first, or draw a kept copy with --from")
    except (ValueError, KeyError) as e:
        sys.exit(f"picture: {e}")
    if args.keep:
        args.keep.write_text(json.dumps(run, indent=1) + "\n", encoding="utf-8")
        print(f"Kept {run['requests']:,} quotes in {len(run['periods'])} periods: {args.keep}")
    elif args.list:
        for number, period in enumerate(run["periods"], 1):
            print(f"{number:>3}  {when(period['from']).astimezone():%H:%M:%S}  {period['requests']:>6,} quotes  {words(period)}")
            print(f"     {period['decided']}")
    else:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(page(run, source), encoding="utf-8")
        print(args.out)


if __name__ == "__main__":
    main()

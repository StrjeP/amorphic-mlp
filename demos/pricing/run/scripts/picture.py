#!/usr/bin/env python3
"""Draws the shapes a run of the pricing demo really had, from what it recorded while it ran.

    python3 demos/pricing/run/scripts/picture.py                  # a page from your own run (./demo picture)
    python3 demos/pricing/run/scripts/picture.py --list           # the same in words
    python3 demos/pricing/run/scripts/picture.py --keep FILE      # keep a small copy of the run, to draw again later
    python3 demos/pricing/run/scripts/picture.py --from FILE      # a page from a copy kept before

It only reads .run/records (topology.jsonl, decisions.jsonl, and the recipes in catalogue.yaml and workshop.yaml) and
writes one page. Quotes are cut into periods, one for each decision that changed the routing, and each period is drawn
with who answered, what share of the requests each answered, and who decided. Account reports are cut where a recipe was
put beside the published one or published, and each period is drawn as the steps of each recipe that ran, with the calls
a report took. Under each box: what would stop if it went away then, quotes and account reports alike. Nothing to
install, and the page needs no network (docs/history/topology-picture-plan.md).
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
REPORT = "account-value"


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
            out.append(({"step": r["step"], "logical": who["realises"], "identity": name(who),
                         "inside": r["binding"] == "local",
                         "unexpected": who["realises"] != r["resolved"]}, r["role"] == answers))
    return out


def name(instance):
    """An instance's name as recorded: its address (pkg:schema/instance@1.1), or its identity, as written before."""
    return instance.get("address") or instance["identity"]


def decided(decision):
    """Who decided, and why, in words."""
    how = decision["how"]
    step = re.fullmatch(r"stage-(.+)\.yaml", decision.get("why") or "")
    if how.startswith("by hand"):
        what = f"step {step.group(1)}, set by hand" if step else "set by hand"
        return f"{decision['by']}: {what}" + (", with the app deployed" if "deploying" in how else "") + "."
    if how == "as approved in advance":
        return f"Made by the system, as {decision['by']} approved in advance. The governor said: {decision['why']}"
    return f"Approved by {decision['by']}. The governor said: {decision['why']}"


def decision(line):
    """A decision as the pricing governor made it. From pkg:schema/decision@1.0 on, each line is in the shape every
    governor shares, with the pricing governor's own record kept whole in its details; lines from before are that
    record itself. An approval of a whole move, given or ended, moves nothing: the steps made under it do."""
    if line.get("how") == "in-advance":
        return {"at": line["at"], "by": line.get("by"), "how": line["how"], "change": "move", "why": line.get("why")}
    return line["details"] if line.get("schema") == "pkg:schema/decision@1.0" else line


def lines(path):
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()] \
        if path.exists() else []


def read(records):
    """The run: quotes cut into periods between the decisions that changed the routing, and account reports cut where a
    recipe moved. A small dict that can be kept."""
    shapes, calls = {}, []
    for number, entry in enumerate(lines(records / "topology.jsonl"), 1):
        if "topology" in entry:
            shapes[entry["topology"]["address"]] = entry["topology"]
        elif "call" in entry:
            calls.append(entry["call"])
        else:
            raise ValueError(f"topology.jsonl:{number} is neither a topology nor a call")
    decisions = [decision(line) for line in lines(records / "decisions.jsonl")]
    run = quotes(shapes, calls, decisions)
    run["reports"] = reports(shapes, calls, decisions, recipes(records))
    stops(run, shapes, calls)
    return run


def quotes(shapes, calls, decisions):
    ours = [c for c in calls if shapes[c["topology"]]["name"] == OUTCOME]
    if not ours:
        raise ValueError("no quote has run yet")
    envelopes = {c["envelope"] for c in ours}
    # One request writes a line for itself and one for each call it led to. Only the request counts.
    requests = sorted(((when(c["at"]), c["topology"], c["generation"]) for c in ours
                       if not envelopes.intersection(c["causedBy"])))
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


def recipes(records):
    """Which steps of each recipe of the report send one call per item: {plan address or None: {step: True}}. Only the
    lines that name an entry, a plan, a step and its `each` are read, so no YAML library is needed. A recipe the planner
    made carries its plan's address, and a run of it names that plan; a hand-written recipe has none."""
    found = {}
    for name in ("catalogue.yaml", "workshop.yaml"):
        path = records / name
        if not path.exists():
            continue
        entry = plan = step = None
        fans = set()
        for line in path.read_text(encoding="utf-8").splitlines() + ["  - entry: end"]:
            text = line.strip()
            if text.startswith("- entry:"):
                if entry and entry.startswith(f"pkg:outcome/{REPORT}@") and (fans or step):
                    found.setdefault(plan, set()).update(fans)
                entry, plan, step, fans = text.split(":", 1)[1].strip(), None, None, set()
            elif text.startswith("- name:"):
                step = text.split(":", 1)[1].strip()
            elif text.startswith("each:") and step:
                fans.add(step)
            elif text.startswith("address: pkg:plan/"):
                plan = text.split(":", 1)[1].strip()
    return found


def reports(shapes, calls, decisions, fans):
    """Account reports, cut where the governor put a recipe beside the published one or published it. Each period has a
    lane for the recipe that answered and one for any recipe run beside it, with the calls a report took."""
    ours = [c for c in calls if shapes[c["topology"]]["name"] == REPORT]
    if not ours:
        return None
    by = {c["envelope"]: c for c in ours}
    led = {}
    for c in ours:
        for cause in c["causedBy"]:
            if cause in by:
                led.setdefault(cause, []).append(c)
    # A report is a request nothing else in the file caused. A recipe run beside it is a request of its own, caused by
    # the report, on another topology, and its own calls hang from it.
    roots = sorted((c for c in ours if not any(cause in by for cause in c["causedBy"])), key=lambda c: c["at"])
    cuts = [(when(d["at"]), decided(d)) for d in decisions
            if d["change"] == "catalogue" and REPORT in (d.get("proposal") or "")]
    cuts.sort(key=lambda cut: cut[0])
    first = when(roots[0]["at"])
    if not cuts or cuts[0][0] > first:
        cuts.insert(0, (first, "No decision yet: the recipe published from the start."))
    starts = [at for at, _ in cuts]
    periods = [{"from": at.isoformat(), "decided": words, "lanes": {}} for at, words in cuts]

    def lane(period, kind, request, made):
        shape = shapes[request["topology"]]
        plan = request.get("plan")
        held = period["lanes"].setdefault(kind, {"recipe": plan, "reports": 0, "calls": [], "shapes": {}})
        held["reports"] += 1
        held["calls"].append(made)
        seen = held["shapes"][request["topology"]] = held["shapes"].get(request["topology"], 0) + 1
        # Draw the shape most reports ran on: the steps in the recipe's order, each by what answered it.
        if seen == max(held["shapes"].values()):
            held["drawn"] = seen
            held["steps"] = [dict(box, each=box["step"] in fans.get(plan, set())) for box, used in boxes(shape) if used]

    for root in roots:
        period = periods[bisect_right(starts, when(root["at"])) - 1]
        children = led.get(root["envelope"], [])
        beside = [c for c in children if c["topology"] != root["topology"]]
        lane(period, "answered", root, len(children) - len(beside))
        for other in beside:
            lane(period, "beside", other, len(led.get(other["envelope"], [])))
    for period, nxt in zip(periods, starts[1:] + [when(roots[-1]["at"])]):
        period["to"] = nxt.isoformat()
        for held in period["lanes"].values():
            made = held.pop("calls")
            held.update(calls=sum(made), fewest=min(made), most=max(made), shapes=len(held["shapes"]))
    return {"outcome": REPORT, "reports": len(roots), "periods": periods}


def answered_by(shapes, calls, outcome):
    """Each request for an outcome, by time, with the instances whose answer it used: [(at, {name})]. A recipe run beside
    a request is caused by it, so it isn't a request of its own, and an answer that was only compared isn't used."""
    ours = [c for c in calls if shapes[c["topology"]]["name"] == outcome]
    envelopes = {c["envelope"] for c in ours}
    return sorted((when(c["at"]), {box["identity"] for box, used in boxes(shapes[c["topology"]]) if used})
                  for c in ours if not envelopes.intersection(c["causedBy"]))


def stops(run, shapes, calls):
    """If an instance went away during a period, which requests would stop: those that used its answer. The walk is
    request, then the steps it took, then who answered each, across both outcomes, since one instance can answer both.
    Each box gets {"quotes": [stopped, of], "reports": [stopped, of]}, its own outcome first."""
    asked = {"quotes": answered_by(shapes, calls, OUTCOME), "reports": answered_by(shapes, calls, REPORT)}

    def within(periods, what):
        starts = [when(p["from"]) for p in periods]
        held = [[] for _ in periods]
        for at, used in asked[what]:
            index = bisect_right(starts, at) - 1
            if index >= 0:
                held[index].append(used)
        return held

    def stopped(name, held):
        return [sum(name in used for used in held), len(held)]
    reports_by = within(run["periods"], "reports")
    for period, held in zip(run["periods"], reports_by):
        for box in period["boxes"]:
            # Quotes are counted as the period counted them, each by the routing it ran on.
            box["stops"] = {"quotes": [box["answered"], period["requests"]]}
            if asked["reports"]:
                box["stops"]["reports"] = stopped(box["identity"], held)
    if run.get("reports"):
        periods = run["reports"]["periods"]
        for period, mine, theirs in zip(periods, within(periods, "reports"), within(periods, "quotes")):
            for lane in period["lanes"].values():
                for step in lane["steps"]:
                    step["stops"] = {"reports": stopped(step["identity"], mine), "quotes": stopped(step["identity"], theirs)}


LONG = {"quotes": "quotes", "reports": "account reports"}


def gone(stopping):
    """What would stop, a line each, in a few words to fit under a box."""
    return [what if n == of else f"some {what}" for what, (n, of) in stopping.items() if n] or ["nothing"]


def gone_words(stopping):
    """What would stop, in a sentence."""
    parts = [f"{share(n, of)} of the {LONG[what]}" for what, (n, of) in stopping.items() if n]
    if not parts:
        return "If it went away, nothing would stop: no answer that was used came from it."
    return "If it went away, " + " and ".join(parts) + " would stop."


def counted(n, word):
    """3 reports, 1 report."""
    return f"{n:,} {word}" + ("" if n == 1 else "s")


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
            note = f"unexpected, {counted(b['unexpected'], 'quote')}"
        out.append(f'<rect class="{"used" if used else "compared"}" x="{x}" y="{y}" width="{w}" height="56" rx="7"/>'
                   f'<text x="{x + w / 2}" y="{y + 25}" class="name">{escape(title(b["logical"]))}</text>'
                   f'<text x="{x + w / 2}" y="{y + 42}" class="small">{escape(note)}</text>')
        if "stops" in b:
            out.append(under(b["stops"], x + w / 2, y + 56))

    # A copy kept before the question was asked has no answers, and is drawn as it was.
    asked = any("stops" in b for b in period["boxes"])
    step = 108 if asked else 68
    app_w = 130 if outside else 180
    app_x = 12 if outside else (W - app_w) / 2
    height = max(H, 70 + step * len(inside), step * (len(outside) + 1) if asked else 40 + 66 * len(outside))
    out.append(f'<rect class="app" x="{app_x}" y="14" width="{app_w}" height="{height - 28}" rx="10"/>'
               f'<text x="{app_x + app_w / 2}" y="38" class="name">the app</text>')
    for n, b in enumerate(inside):
        box(b, app_x + 12, 56 + n * step, app_w - 24)
    gap = height / (len(outside) + 1)
    for n, b in enumerate(outside):
        y = gap * (n + 1)
        box(b, 206, y - 28, 112)
        used = b["answered"] > 0
        out.append(f'<path class="{"used" if used else "compared"}" d="M{app_x + app_w} {y}H200" '
                   f'marker-end="url(#{"a" if used else "b"})"/>')
    label = escape(words(period))
    return f'<svg viewBox="0 0 {W} {height}" role="img" aria-label="{label}"><title>{label}</title>{"".join(out)}</svg>'


def under(stopping, x, y):
    """The question's answer under a box."""
    return f'<text x="{x}" y="{y + 14}" class="gone">if gone, stops:</text>' + "".join(
        f'<text x="{x}" y="{y + 27 + 13 * n}" class="gone what">{escape(line)}</text>' for n, line in enumerate(gone(stopping)))


def recipe_name(lane):
    return "the planner's recipe" if lane["recipe"] else "the hand-written recipe"


def per_report(lane):
    average = lane["calls"] / lane["reports"]
    spread = "" if lane["fewest"] == lane["most"] else f", from {lane['fewest']} to {lane['most']}"
    return f"{average:.1f}".removesuffix(".0") + f" call{'' if average == 1 else 's'} a report{spread}"


def report_svg(period):
    """Each recipe that ran as a row of its steps, the one that answered on top and any run beside it below."""
    out, y = [], 0
    for kind in ("answered", "beside"):
        lane = period["lanes"].get(kind)
        if not lane:
            continue
        used = kind == "answered"
        head = f"{'Answered' if used else 'Run beside, only compared'}: {recipe_name(lane)}"
        out.append(f'<text x="4" y="{y + 16}" class="lane">{escape(head)}</text>')
        width = (W - 8 - 14 * (len(lane["steps"]) - 1)) / len(lane["steps"])
        for n, step in enumerate(lane["steps"]):
            x = 4 + n * (width + 14)
            if step["each"]:
                for back in (8, 4):
                    out.append(f'<rect class="{"used" if used else "compared"} behind" x="{x + back}" y="{y + 28 - back}" '
                               f'width="{width}" height="66" rx="7"/>')
            out.append(f'<rect class="{"used" if used else "compared"}" x="{x}" y="{y + 28}" width="{width}" height="66" rx="7"/>'
                       f'<text x="{x + width / 2}" y="{y + 50}" class="name{" long" if len(step["step"]) > 10 else ""}">'
                       f'{escape(step["step"])}</text>'
                       f'<text x="{x + width / 2}" y="{y + 67}" class="small">{escape(title(step["logical"]))}'
                       f'{"" if step["inside"] else ", a service"}</text>' +
                       (f'<text x="{x + width / 2}" y="{y + 83}" class="small">per holding</text>' if step["each"] else "") +
                       (under(step["stops"], x + width / 2, y + 94) if "stops" in step else ""))
            if n:
                out.append(f'<path class="{"used" if used else "compared"}" d="M{x - 13} {y + 61}H{x - 4}" '
                           f'marker-end="url(#{"a" if used else "b"})"/>')
        extra = 13 * (1 + max(len(gone(step["stops"])) for step in lane["steps"])) + 6 \
            if any("stops" in step for step in lane["steps"]) else 0
        out.append(f'<text x="4" y="{y + 116 + extra}" class="calls">{escape(per_report(lane))}</text>')
        y += 132 + extra
    label = escape(report_words(period))
    return f'<svg viewBox="0 0 {W} {y}" role="img" aria-label="{label}"><title>{label}</title>{"".join(out)}</svg>'


def report_words(period):
    """One period of account reports in a sentence."""
    parts = []
    for kind, lane in period["lanes"].items():
        steps = ", ".join(step["step"] + (" (one call a holding)" if step["each"] else "") for step in lane["steps"])
        role = "answered" if kind == "answered" else "was run beside, and only compared, on"
        parts.append(f"{recipe_name(lane)} {role} {counted(lane['reports'], 'report')} ({steps}): {per_report(lane)}")
    return "; ".join(parts).capitalize() or "No account reports ran."


def words(period):
    """One period in a sentence, for --list and for people who can't see the picture."""
    if not period["requests"]:
        return "No quotes ran."
    total = period["requests"]
    parts = []
    for b in sorted(period["boxes"], key=lambda b: -b["answered"]):
        where = "inside the app" if b["inside"] else "a service"
        odd = f", not the version asked for, {counted(b['unexpected'], 'quote')}" if b["unexpected"] else ""
        role = f"answers {share(b['answered'], total)}" if b["answered"] else "is only compared"
        parts.append(f"{title(b['logical'])} ({where}{odd}) {role}")
    return "; ".join(parts)


REPORTS = """<h2 class="part">The account report</h2>
<p>An account's value is a recipe of steps. Here, each change is the governor moving a recipe, approved by a person: the
steps of each recipe that ran, and how many calls a report took. A box drawn as a stack sends one call for each holding
in the account. A version under each step's name is what answered it. Under each step: what would have stopped if what
answered it had gone away then, quotes included.</p>
<div class="shapes">{periods}</div>
"""

PAGE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>The shapes the system had</title><style>
:root {{ --ink: #1f2328; --sub: #57606a; --paper: #fff; --page: #f6f8fa; --edge: #8c959f; --used: #1a7f37; --used-bg: #dafbe1; --odd: #9a6700; }}
@media (prefers-color-scheme: dark) {{ :root {{ --ink: #e6edf3; --sub: #9da7b1; --paper: #161b22; --page: #0d1117; --edge: #7d8590; --used: #3fb950; --used-bg: #12341d; --odd: #d29922; }} }}
body {{ font: 16px/1.5 -apple-system, "Segoe UI", Helvetica, Arial, sans-serif; color: var(--ink); background: var(--page); margin: 0 auto; max-width: 1120px; padding: 32px 20px; }}
h1 {{ font-size: 26px; margin: 0 0 4px; }} h3 {{ font-size: 17px; margin: 0 0 4px; }} h2.part {{ font-size: 21px; margin: 32px 0 4px; }}
p {{ margin: 0 0 8px; max-width: 70ch; }} .sub, .names {{ color: var(--sub); font-size: 14px; }}
.shapes {{ display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 18px; margin: 24px 0; }}
.shape {{ background: var(--paper); border: 1px solid var(--edge); border-radius: 10px; padding: 16px; min-width: 0; }}
.empty {{ background: none; border-style: dashed; }}
svg {{ width: 100%; height: auto; display: block; margin: 10px 0; }} ul {{ margin: 10px 0; padding-left: 20px; }}
.decided {{ font-size: 14px; border-left: 3px solid var(--edge); padding-left: 10px; color: var(--sub); }}
.names {{ overflow-wrap: anywhere; }} .names code {{ font-size: 12px; }} summary {{ cursor: pointer; }}
text {{ text-anchor: middle; fill: var(--ink); }} .name {{ font-size: 15px; font-weight: 600; }} .small {{ font-size: 12px; fill: var(--sub); }}
text.lane, text.calls {{ text-anchor: start; font-size: 13px; }} text.calls {{ font-weight: 600; }} rect.behind {{ fill: var(--paper); }} .name.long {{ font-size: 13px; }}
text.gone {{ font-size: 11px; fill: var(--sub); }} text.gone.what {{ font-weight: 600; }}
rect.app {{ fill: none; stroke: var(--ink); stroke-width: 1.5; }} rect.used {{ fill: var(--used-bg); stroke: var(--used); stroke-width: 2; }}
rect.compared {{ fill: none; stroke: var(--edge); stroke-width: 1.5; stroke-dasharray: 5 4; }}
path.used {{ stroke: var(--used); stroke-width: 2.5; }} path.compared {{ stroke: var(--edge); stroke-width: 1.8; stroke-dasharray: 5 4; }}
</style></head><body>
<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>
<marker id="a" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="5" markerHeight="5" orient="auto"><path d="M0 0L10 5L0 10z" style="fill:var(--used)"/></marker>
<marker id="b" viewBox="0 0 10 10" refX="5" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L10 5L0 10z" style="fill:var(--edge)"/></marker></defs></svg>
<h1>How the system changed shape</h1>
<p>Drawn from what the demo recorded while it ran on {day}, not from what was planned. {source}</p>
<h2 class="part">Quotes</h2>
<p>{requests} quotes, cut where a person changed the routing.</p>
<p class="sub">Solid green: the answer the customer was given. Dashed: asked the same thing, and only compared. A box
inside the app runs in the app. A box outside is a separate service. Under each box: what would have stopped if it had
gone away then, because a request used its answer.</p>
<div class="shapes">{periods}</div>
{reports}</body></html>
"""


def page(run, source):
    parts, before = [], None
    for number, period in enumerate(run["periods"], 1):
        start, end = when(period["from"]).astimezone(), when(period["to"]).astimezone()
        seconds = max(1, round((end - start).total_seconds()))
        heading = f"{number}. {start:%H:%M:%S}"
        decided_by = f'<p class="decided">{escape(period["decided"])}</p>'
        if not period["requests"]:
            parts.append(f'<section class="shape empty"><h3>{heading}</h3>{decided_by}'
                         f'<p class="sub">No quotes ran for {counted(seconds, "second")}' +
                         (", while the app was rebuilt." if run["periods"][number]["rebuilt"] else ".") + "</p></section>"
                         if number < len(run["periods"]) else "")
            continue
        names = "".join(f"<li><code>{escape(b['identity'])}</code><br>is a <code>{escape(b['logical'])}</code>"
                        + (f"<br>{escape(gone_words(b['stops']))}" if "stops" in b else "") + "</li>"
                        for b in period["boxes"])
        what = "".join(f"<li>{escape(one)}</li>" for one in changed(before, period))
        what += "".join(f"<li>For {b['unexpected']:,} of them, {title(b['logical'])} answered where something else was "
                        "asked for, while it was being swapped in.</li>" for b in period["boxes"] if b["unexpected"])
        shapes = "" if period["shapes"] == 1 else f" It had {period['shapes']} shapes, drawn together."
        parts.append(f'<section class="shape"><h3>{heading}</h3>{decided_by}{svg(period)}<ul>{what}</ul>'
                     f'<p class="sub">{counted(period["requests"], "quote")} in {counted(seconds, "second")}.{shapes}</p>'
                     f'<details class="names"><summary>What each box is</summary><ul>{names}</ul></details></section>')
        before = period
    day = datetime.fromisoformat(run["ran"])
    return PAGE.format(day=f"{day.day} {day:%B %Y}", requests=f"{run['requests']:,}", source=escape(source),
                       periods="".join(parts), reports=report_page(run.get("reports")))


def report_page(reports):
    if not reports:
        return ""
    parts, before = [], None
    for number, period in enumerate(reports["periods"], 1):
        start, end = when(period["from"]).astimezone(), when(period["to"]).astimezone()
        seconds = max(1, round((end - start).total_seconds()))
        what = []
        answered, beside = period["lanes"].get("answered"), period["lanes"].get("beside")
        if before and answered and before["lanes"].get("answered", {}).get("recipe") != answered["recipe"]:
            what.append(f"{recipe_name(answered).capitalize()} answers now.")
        if beside:
            what.append(f"{recipe_name(beside).capitalize()} runs beside {recipe_name(answered)}, on the same "
                        f"{counted(beside['reports'], 'report')}, and its result is only compared.")
        for lane in period["lanes"].values():
            if lane["drawn"] < lane["reports"]:
                what.append(f"{lane['reports'] - lane['drawn']:,} of the reports by {recipe_name(lane)} ran on another "
                            "shape, from before the routing moved, which isn't drawn.")
        count = answered["reports"] if answered else 0
        parts.append(f'<section class="shape"><h3>{number}. {start:%H:%M:%S}</h3>'
                     f'<p class="decided">{escape(period["decided"])}</p>{report_svg(period)}'
                     f'<ul>{"".join(f"<li>{escape(one)}</li>" for one in what)}</ul>'
                     f'<p class="sub">{counted(count, "report")} in {counted(seconds, "second")}.</p></section>')
        before = period
    return REPORTS.format(periods="".join(parts))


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
        print("Quotes")
        for number, period in enumerate(run["periods"], 1):
            print(f"{number:>3}  {when(period['from']).astimezone():%H:%M:%S}  {period['requests']:>6,} quotes  {words(period)}")
            print(f"     {period['decided']}")
        if run.get("reports"):
            print("\nAccount reports")
            for number, period in enumerate(run["reports"]["periods"], 1):
                print(f"{number:>3}  {when(period['from']).astimezone():%H:%M:%S}  {report_words(period)}")
                print(f"     {period['decided']}")
    else:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(page(run, source), encoding="utf-8")
        print(args.out)


if __name__ == "__main__":
    main()

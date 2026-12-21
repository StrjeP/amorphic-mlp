"""Questions about how things stand now.

It reads a graph of the present in NetworkX's node-link form, made by whatever holds the records, and knows nothing of
what is in it. An edge says that one thing rests on another: `source` rests on `target`. Two questions are asked of it:

    present touches <name>   what rests on it, however far away
    present without <name>   which expectations couldn't be met if it went away now

A node has an `id`, a `label` and a `kind`, and may have:

    names     other things it is called
    short     what to call it in passing, where its label is long
    state     how it stands, in words
    open      whether it is an expectation still to be met, so that it could fail
    standing  whether it is something made again and again, so that it could no longer be
    note      something to say of it
    action    what is proposed about it

An edge's `gone` says what would become of the source without the target:

    breaks    it couldn't go on (what an edge means when it doesn't say)
    goes-on   it would go on with what it has: `note` says with what
    done      it has had what it needed, so nothing

The graph itself says what to call its kinds, in the order to show them (`kinds`), and when `now` is.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import textwrap

import networkx as nx

WIDTH = 110
MOST = 12
BREAKS, GOES_ON = "breaks", "goes-on"


class Unknown(Exception):
    """Nothing, or more than one thing, is called that."""


def load(text: str) -> nx.DiGraph:
    data = json.loads(text)
    known = {n["id"] for n in data["nodes"]}
    for e in data["edges"]:
        for end in (e["source"], e["target"]):
            if end not in known:
                raise ValueError(f"'{end}' is in an edge and isn't a node")
    return nx.node_link_graph(data, directed=True, multigraph=False, edges="edges")


def find(graph: nx.DiGraph, name: str) -> str:
    """The node called `name`: by its id, its label or one of its names; or the one whose names it is part of.

    Of several, it is the one whose label the others only add to: `tern` is Tern and Thistle, not Tern and Thistle's list.
    """
    wanted = name.strip().lower()
    called = {n: [n, d["label"], *d.get("names", [])] for n, d in graph.nodes(data=True)}
    part = re.compile(r"(?<!\w)" + re.escape(wanted), re.IGNORECASE)  # from the start of a word
    exact = [n for n, names in called.items() if wanted in (x.lower() for x in names)]
    found = exact or [n for n, names in called.items() if wanted and any(part.search(x) for x in names[1:])]
    first = min(found, key=lambda n: len(graph.nodes[n]["label"]), default=None)
    if len(found) > 1 and all(graph.nodes[n]["label"].startswith(graph.nodes[first]["label"]) for n in found) \
            and sum(graph.nodes[n]["label"] == graph.nodes[first]["label"] for n in found) == 1:
        found = [first]
    if len(found) == 1:
        return found[0]
    if not found:
        raise Unknown(f"nothing here is called '{name}'")
    some = ", ".join(graph.nodes[n]["label"] for n in found[:5])
    raise Unknown(f"'{name}' could be {len(found)} things: {some}{', and more' if len(found) > 5 else ''}")


def touches(graph: nx.DiGraph, node: str) -> dict[str, str | None]:
    """Everything that rests on `node`, each with what comes between them nearest to it, or None."""
    return {n: _through(graph, n, node) for n in sorted(nx.ancestors(graph, node))}


def _through(graph: nx.DiGraph, source: str, target: str) -> str | None:
    path = nx.shortest_path(graph, source, target)
    return path[-2] if len(path) > 2 else None


def without(graph: nx.DiGraph, node: str) -> tuple[dict[str, str | None], dict[str, str]]:
    """What couldn't go on without `node`, as `touches` has it; and what would, each with what it would go on with."""
    hard = graph.edge_subgraph([(s, t) for s, t, d in graph.edges(data=True) if d.get("gone", BREAKS) == BREAKS])
    broken = {n: _through(hard, n, node) for n in sorted(nx.ancestors(hard, node))} if node in hard else {}
    goes_on = {}
    for source, target, d in graph.edges(data=True):
        if d.get("gone") == GOES_ON and source not in broken and source != node and (target == node or target in broken):
            goes_on[source] = d.get("note", "")
    return broken, goes_on


def _tops(graph: nx.DiGraph, nodes: list[str]) -> list[str]:
    """Those of `nodes` that no other of them rests on: an expectation says what the parts of it would."""
    chosen = set(nodes)
    return [n for n in nodes if not (nx.ancestors(graph, n) & chosen)]


def _line(text: str) -> str:
    return textwrap.fill(text, WIDTH, initial_indent="  ", subsequent_indent="    ")


def _said(graph: nx.DiGraph, node: str, through: str | None) -> str:
    d = graph.nodes[node]
    text = d["label"]
    if d.get("state"):
        text += f": {d['state']}"
    if through:
        text += f" (through {_short(graph, through)})"
    if d.get("note"):
        text += f". {d['note']}"
    return text


def _title(graph: nx.DiGraph) -> str:
    now = graph.graph.get("now")
    return f", {now}" if now else ""


def say_touches(graph: nx.DiGraph, node: str) -> str:
    d = graph.nodes[node]
    found = touches(graph, node)
    out = [f"What {d['label']} touches{_title(graph)}"]
    if d.get("note"):
        out += [textwrap.fill(d["note"] + ".", WIDTH)]
    if not found:
        return "\n".join([*out, "", "Nothing rests on it now."])
    kinds = graph.graph.get("kinds", {})
    there = {graph.nodes[n]["kind"] for n in found}
    for kind in [*(k for k in kinds if k in there), *sorted(there - set(kinds))]:
        some = [n for n in found if graph.nodes[n]["kind"] == kind]
        out += ["", kinds.get(kind, kind) + ":"]
        for n in some[:MOST]:
            out.append(_line(_said(graph, n, found[n])))
            if graph.nodes[n].get("action"):
                out.append(_line("  -> " + graph.nodes[n]["action"]))
        if len(some) > MOST:
            out.append(f"  and {len(some) - MOST} more")
    if not any(graph.nodes[n].get("action") for n in found):
        out += ["", "Nothing is proposed about any of it."]
    return "\n".join(out)


def say_without(graph: nx.DiGraph, node: str) -> str:
    broken, goes_on = without(graph, node)
    opened = [n for n, d in graph.nodes(data=True) if d.get("open")]
    breaks = [n for n in broken if graph.nodes[n].get("open")]
    never = [n for n in broken if graph.nodes[n].get("standing")]
    out = [f"If {_lower(graph.nodes[node]['label'])} went away now{_title(graph)}"]
    out += ["", "These expectations couldn't be met:" if breaks else "Every expectation that is open now could still be met."]
    out += [_line(_said(graph, n, broken[n])) for n in _tops(graph, breaks)]
    if never:
        out += ["", "These couldn't be made again:"]
        out += [_line(graph.nodes[n]["label"] + (f" (through {_short(graph, broken[n])})" if broken[n] else ""))
                for n in _tops(graph, never)]
    if goes_on:
        out += ["", "These would go on:"]
        out += [_line(graph.nodes[n]["label"] + (f", {why}" if why else "")) for n, why in sorted(goes_on.items())]
    rest = len(_tops(graph, opened)) - len(_tops(graph, breaks))
    if rest:
        out += ["", f"{'One other open expectation doesn' if rest == 1 else f'The other {rest} open expectations don'}'t rest on it."]
    return "\n".join(out)


def _short(graph: nx.DiGraph, node: str) -> str:
    d = graph.nodes[node]
    return d.get("short") or _lower(d["label"])


def _lower(label: str) -> str:
    """`The wholesaler` within a sentence. Names, and anything else, are left as they are."""
    return "the " + label[4:] if label.startswith("The ") else label


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="present", description="Asks a graph of the present, read from a file or standard input.")
    parser.add_argument("question", choices=["touches", "without"])
    parser.add_argument("name", nargs="+")
    parser.add_argument("--graph", help="the file it is in (default: standard input)")
    args = parser.parse_args(argv)
    try:
        text = open(args.graph, encoding="utf-8").read() if args.graph else sys.stdin.read()
        graph = load(text)
        node = find(graph, " ".join(args.name))
    except (Unknown, ValueError, KeyError, OSError) as e:
        print(f"present: {e}", file=sys.stderr)
        return 1
    print(say_touches(graph, node) if args.question == "touches" else say_without(graph, node))
    return 0

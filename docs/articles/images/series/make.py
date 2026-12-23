"""Draws the picture of the whole series, once for each article that shows it: python3 make.py docs/articles/images/series"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from svgkit import *

OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)


def save(name, svg):
    open(os.path.join(OUT, name), "w").write(svg.render())


# ---------------------------------------------------------------- the series
def series(here_at=1, name="series.svg"):
    s = Svg(760, 586, "Five demos, each building on the others")
    demos = [
        ("Moving the work", "the foundation", "Shapes change safely",
         ["one address, many implementations", "shadow, canary, promote, retire", "every move proved on live traffic"],
         "a person designs the moves; the planner finds one recipe", True),
        ("Reshaping the pipeline", "", "The system proposes the shape",
         ["the planner devises it from contracts", "adopted through evidence", "earned from the teams who own it"],
         "the planner draws a whole pipeline", True),
        ("Judging the answer", "", "The system adds what is missing",
         ["answers judged, not compared as text", "tested on each kind of customer", "a new safeguard, proposed"],
         "the system extends it", True),
        ("Making room", "", "The system sees a shortage coming",
         ["a forecast, three weeks ahead", "the data says what may happen to it", "delete, move, ask, and buy last"],
         "what it runs on changes, before it runs out", True),
        ("Patched by Friday", "", "The system has to change by a date",
         ["the change is written once, by an AI", "every patched build earns its place", "any change can be made again, and audited"],
         "one change, made the same way everywhere", True),
    ]
    x, y, w, h, gap = 24, 54, 346, 156, 20
    for i, (title, status, adds, items, shape, finished) in enumerate(demos):
        here = i == here_at
        cx, cy = x + (i % 2) * (w + gap), y + (i // 2) * (h + gap)
        s.rect(cx, cy, w, h, fill=BLUE_BG if here else PAPER, stroke=BLUE if here else EDGE,
               sw=2 if here else 1.25, dash=None if finished else "5 4")
        tag = ", ".join(t for t in [str(i + 1), "this demo" if here else "", status] if t)
        s.label(cx + 16, cy + 22, tag, fill=BLUE if here else EDGE)
        s.text(cx + 16, cy + 43, title, size=14, weight=600)
        s.text(cx + 16, cy + 63, adds, size=12, weight=600, fill=BLUE if here else INK)
        for j, it in enumerate(items):
            s.circle(cx + 20, cy + 79 + j * 18, 2.5, SUB)
            s.sub(cx + 30, cy + 83 + j * 18, it, size=11)
        s.label(cx + 16, cy + 144, "the shape", fill=EDGE)
        s.sub(cx + 80, cy + 144, shape, size=10.5)
    s.sub(406, 484, "After these: the full system, its tooling,", size=11.5)
    s.sub(406, 501, "and how others extend it.", size=11.5)
    save(name, s)


series(); series(0, "series-foundation.svg"); series(2, "series-judging.svg"); series(3, "series-making-room.svg"); series(4, "series-patched.svg")
print("done")

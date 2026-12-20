"""Draws the pictures for docs/articles/reshaping-the-pipeline.md, and the series picture its neighbours share: python3 make.py docs/articles/images/pipeline"""
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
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
        ("Judging the answer", "being built", "The system adds what is missing",
         ["answers judged, not compared as text", "evals as evidence, by slice", "a new safeguard, proposed"],
         "the system extends it", False),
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


# ------------------------------------------------- before and after, the cover
def cover():
    s = Svg(760, 372, "The same report: eight passes and three copies, or two and one")
    s.label(24, 66, "The teams' pipeline, written by hand")
    chain = [("land", "intake"), ("customers", "enrichment"), ("check", "cleaning"), ("dedupe", "cleaning"),
             ("check", "enrichment"), ("join", "enrichment"), ("check", "reporting"), ("check", "reporting"),
             ("sum", "reporting")]
    staged = {0, 3, 5}
    passes = [1, 0, 1, 1, 1, 1, 1, 1, 1]
    w, gap, x0 = 66, 12, 24
    for i, (n, t) in enumerate(chain):
        x = x0 + i * (w + gap)
        s.step(x, 76, w, 40, n, team=t)
        if i:
            s.line(x - gap + 1, 96, x - 2, 96, arrow="edge")
        if i in staged:
            s.store(x + w / 2 - 9, 124, 18, 20)
        for p in range(passes[i]):
            pass
    s.sub(24, 166, "Each step reads the whole night's orders (a pass); three stage a copy so their team can rerun alone.", size=11)
    s.text(736, 166, "8 passes, 3 copies", size=12, weight=600, anchor="end")
    s.line(24, 184, 736, 184, stroke=FRAME, sw=1)

    s.label(24, 210, "The planner's pipeline, devised from the contracts", fill=BLUE)
    s.step(24, 236, 66, 40, "land", team="intake")
    s.store(24 + 33 - 9, 284, 18, 20)
    s.step(102, 300, 92, 34, "customers", team="enrichment")
    bx = 222
    s.rect(bx, 224, 330, 64, rx=8, fill=BLUE_BG, stroke=BLUE, sw=2)
    s.label(bx + 12, 240, "one pass, across three teams", fill=BLUE)
    for i, (n, t) in enumerate([("dedupe", "cleaning"), ("join", "enrichment"), ("sum", "reporting")]):
        x = bx + 12 + i * 106
        s.step(x, 248, 90, 32, n, team=t)
        if i:
            s.line(x - 15, 264, x - 2, 264, arrow="edge")
    s.line(90, 256, bx + 10, 256, arrow="edge")
    s.path(f"M194 317H{bx+12+106+45}V284", arrow="edge")
    s.text(736, 266, "2 passes, 1 copy", size=12, weight=600, fill=BLUE, anchor="end")
    s.sub(736, 284, "the same report, by hash", anchor="end", size=11)
    s.legend_team(330, 360)
    save("cover.svg", s)


# ------------------------------------------------------------- swimlanes
LANES = ["intake", "cleaning", "enrichment", "reporting"]
LANE_Y0, LANE_H, COL_X0, COL_W, BOX_W, BOX_H = 56, 60, 150, 74, 64, 38


def lanes(s, n_cols=8):
    for i, t in enumerate(LANES):
        y = LANE_Y0 + i * LANE_H
        s.rect(24, y, 712, LANE_H - 6, rx=6, fill=MIST, stroke=FRAME, sw=1)
        s.add(f'<rect x="24" y="{y}" width="5" height="{LANE_H-6}" rx="2" fill="{TEAM[t]}"/>')
        s.text(40, y + LANE_H / 2, t, size=12, weight=600)
        s.sub(40, y + LANE_H / 2 + 14, "team", size=10.5)


def box_at(col, lane):
    x = COL_X0 + col * COL_W
    y = LANE_Y0 + LANES.index(lane) * LANE_H + (LANE_H - 6 - BOX_H) / 2
    return x, y


def wire(s, a, b, stroke=EDGE, dash=None, arrow="edge"):
    (ax, ay), (bx, by) = a, b
    x1, y1 = ax + BOX_W, ay + BOX_H / 2
    x2, y2 = bx, by + BOX_H / 2
    if abs(y1 - y2) < 1:
        s.line(x1, y1, x2 - 2, y2, stroke=stroke, dash=dash, arrow=arrow)
    else:
        mx = x2 - 5
        s.path(f"M{x1} {y1}H{mx}V{y2}H{x2-2}", stroke=stroke, dash=dash, arrow=arrow)


TEAMS_STEPS = [  # name, note, lane, col, kind, staged
    ("land", "orders", "intake", 0, "transform", True),
    ("customers", None, "enrichment", 0, "transform", False),
    ("check", "fields", "cleaning", 1, "check", False),
    ("dedupe", None, "cleaning", 2, "transform", True),
    ("check", "duplicates", "enrichment", 3, "check", False),
    ("join", None, "enrichment", 4, "transform", True),
    ("check", "fields", "reporting", 5, "check", False),
    ("check", "duplicates", "reporting", 6, "check", False),
    ("sum", None, "reporting", 7, "transform", False),
]


def as_it_is(faded_checks):
    title = ("Four checks add nothing: each confirms what an earlier step already made true" if faded_checks
             else "The pipeline as it is: four teams, nine steps, three staged copies")
    s = Svg(760, 430 if faded_checks else 370, title)
    lanes(s)
    pos = {}
    for i, (n, note, lane, col, kind, staged) in enumerate(TEAMS_STEPS):
        x, y = box_at(col, lane)
        pos[i] = (x, y)
        fade = faded_checks and kind == "check"
        s.step(x, y, BOX_W, BOX_H, n, note=note, dash="4 3" if fade else None, faded=fade,
               fill=PAPER, stroke=FRAME if fade else EDGE)
        if staged:
            s.store(x - 6, y + BOX_H - 12, 16, 18)
        if fade:
            s.cross(x + BOX_W - 2, y + 2, colour=RED, r=7)
    chain = [0, 2, 3, 4, 5, 6, 7, 8]
    for a, b in zip(chain, chain[1:]):
        wire(s, pos[a], pos[b])
    # customers into join, along the foot of the lane
    cx, cy = pos[1]
    jx, jy = pos[5]
    s.path(f"M{cx+BOX_W/2} {cy+BOX_H}V{cy+BOX_H+6}H{jx+BOX_W/2}V{jy+BOX_H+2}", arrow="edge", dash="3 3")
    y = LANE_Y0 + 4 * LANE_H + 14
    if not faded_checks:
        s.store(24, y - 12, 14, 16)
        s.sub(44, y, "a staged copy, kept so a team can rerun its part alone", size=11)
        s.sub(24, y + 22, "Every step but the customer list reads the whole night's orders: 8 passes and 3 copies for one report.", size=11.5)
        s.sub(24, y + 42, "Each team is being sensible with what it can see. Nobody can see the whole.", size=11.5)
    else:
        rows = [("cleaning's check", "complete", "made so by intake"),
                ("enrichment's check", "deduplicated", "made so by cleaning's dedupe"),
                ("reporting's field check", "complete", "made so by intake"),
                ("reporting's duplicate check", "deduplicated", "made so by cleaning's dedupe")]
        s.label(24, y, "Read from the contracts")
        for i, (who, fact, by) in enumerate(rows):
            yy = y + 22 + i * 20
            s.cross(32, yy - 4, r=6)
            s.text(46, yy, who, size=11.5, weight=600)
            s.sub(230, yy, f"ensures the orders are {fact},", size=11.5)
            s.sub(450, yy, by, size=11.5)
        s.sub(24, y + 110, "Nobody had to know this: every step says what it needs and what it makes true, and the system replays them.", size=11)
    save("checks-add-nothing.svg" if faded_checks else "as-it-is.svg", s)


def planned():
    s = Svg(760, 400, "A shorter path, devised: one pass across three teams' lines")
    lanes(s)
    pos = {}
    pos["land"] = box_at(0, "intake")
    pos["cust"] = box_at(0, "enrichment")
    # ghost of the old columns
    for n, note, lane, col, kind, staged in TEAMS_STEPS[2:]:
        x, y = box_at(col, lane)
        s.rect(x, y, BOX_W, BOX_H, rx=6, fill="none", stroke=FRAME, sw=1, dash="2 3")
    s.step(*pos["land"], BOX_W, BOX_H, "land", note="orders")
    s.store(pos["land"][0] - 6, pos["land"][1] + BOX_H - 12, 16, 18)
    s.step(*pos["cust"], BOX_W, BOX_H, "pick", note="customers")
    # the bundle spans three lanes
    bx0, _ = box_at(2, "cleaning")
    bx0 -= 14
    by0 = LANE_Y0 + LANE_H - 2
    bw = 3 * COL_W + 28 - (COL_W - BOX_W)
    bh = 3 * LANE_H - 8
    s.rect(bx0, by0, bw, bh, rx=10, fill=BLUE_BG, stroke=BLUE, sw=2)
    s.label(bx0 + 14, by0 + bh - 30, "one pass,", fill=BLUE)
    s.label(bx0 + 14, by0 + bh - 15, "three teams", fill=BLUE)
    pos["dedupe"] = box_at(2, "cleaning")
    pos["join"] = box_at(3, "enrichment")
    pos["sum"] = box_at(4, "reporting")
    for k, n in [("dedupe", "dedupe"), ("join", "join"), ("sum", "sum")]:
        s.step(*pos[k], BOX_W, BOX_H, n, stroke=BLUE, sw=1.5)
    wire(s, pos["land"], pos["dedupe"])
    wire(s, pos["dedupe"], pos["join"], stroke=BLUE, arrow="acc")
    wire(s, pos["join"], pos["sum"], stroke=BLUE, arrow="acc")
    cx, cy = pos["cust"]
    jx, jy = pos["join"]
    s.path(f"M{cx+BOX_W} {cy+BOX_H/2}H{jx-2}", arrow="edge", dash="3 3")
    y = LANE_Y0 + 4 * LANE_H + 14
    s.sub(24, y, "Dotted outlines: the steps the teams run today. The plan leaves out the four checks that add nothing, and", size=11.5)
    s.sub(24, y + 18, "fuses Cleaning's dedupe, Enrichment's join and Reporting's sum into one step: each works a row at a time, so", size=11.5)
    s.sub(24, y + 36, "the orders are read once and nothing is staged between them. Nobody drew it.", size=11.5)
    s.text(24, y + 64, "2 passes and 1 copy, in 5 steps,", size=12.5, weight=600, fill=BLUE)
    s.sub(214, y + 64, "against 8 passes and 3 copies, in 9", size=12.5)
    save("planned.svg", s)


# ------------------------------------------------------------ proved in shadow
def nights_strip(s, x0, y, days, marks, w=72):
    for i, (d, m) in enumerate(zip(days, marks)):
        cx = x0 + i * w + w / 2
        s.sub(cx, y, d, anchor="middle", size=11)
        if m == "same":
            s.tick(cx, y + 20)
        elif m == "stopped":
            s.circle(cx, y + 20, 8, PAPER, stroke=EDGE)
            s.line(cx - 4, y + 20, cx + 4, y + 20, stroke=EDGE, sw=1.8)
        elif m == "late":
            s.cross(cx, y + 20)
        elif m == "none":
            s.circle(cx, y + 20, 3, FRAME)


def shadow():
    s = Svg(760, 378, "Proved in shadow: both pipelines, every night, the same orders")
    s.step(24, 66, 220, 50, "the teams' pipeline, 1.1", note="published: the board reads it", stroke=BLUE, sw=2, fill=BLUE_BG)
    s.step(24, 136, 220, 50, "the planner's pipeline, 1.2", note="on trial, in the workshop", dash="5 4")
    s.rect(440, 60, 296, 132, rx=8, fill=PAPER, stroke=EDGE)
    s.text(588, 82, "pkg:location/sales-report", size=12.5, weight=600, anchor="middle")
    s.sub(588, 98, "one place, two names", anchor="middle", size=11)
    s.rect(456, 110, 264, 30, rx=6, fill=BLUE_BG, stroke=BLUE, sw=1.5)
    s.text(470, 130, "live", size=12, weight=600)
    s.sub(520, 130, "the report the board reads", size=11)
    s.rect(456, 150, 264, 30, rx=6, fill="none", stroke=EDGE, dash="5 4")
    s.text(470, 170, "shadow", size=12, weight=600)
    s.sub(520, 170, "compared, read by nobody", size=11)
    s.line(244, 91, 452, 125, stroke=BLUE, sw=2, arrow="acc")
    s.line(244, 161, 452, 165, dash="5 4", arrow="edge")
    s.label(24, 226, "Its expectation: complete and deduplicated, due by 06:00, and live's report 7 nights in a row")
    days = ["5 Dec", "6", "7", "8", "9", "10", "11", "12"]
    marks = ["same"] * 6 + ["stopped", "same"]
    nights_strip(s, 24, 252, days, marks, w=78)
    s.tick(32, 302, r=7)
    s.sub(46, 306, "the same report", size=11)
    s.circle(172, 302, 7, PAPER, stroke=EDGE)
    s.line(168, 302, 176, 302, stroke=EDGE, sw=1.8)
    s.sub(186, 306, "stopped by a check: no report from either", size=11)
    s.sub(24, 336, "Each night the same report, by hash, carrying the same quality facts. On the 11th a till left amounts off three", size=11.5)
    s.sub(24, 354, "orders: Intake's check stopped the run, so that night had no report rather than a wrong one, and it didn't count.", size=11.5)
    save("shadow.svg", s)


# ---------------------------------------------------- approvals, and the move
def publish():
    s = Svg(760, 400, "Every team agrees, one more night, and the name moves")
    s.label(24, 64, "12 Dec: proposed, approved by every team that owns a step it replaces")
    x = 24
    for t in LANES:
        s.add(f'<rect x="{x}" y="76" width="150" height="30" rx="15" fill="{PAPER}" stroke="{TEAM[t]}" stroke-width="1.5"/>')
        s.tick(x + 16, 91, colour=TEAM[t], r=7)
        s.text(x + 30, 95, t, size=12, weight=600)
        x += 162
    s.label(24, 136, "13 Dec: the planner's run starts late", fill=RED)
    s.cross(32, 156)
    s.sub(46, 160, "No report by the 07:00 give-up time: a breach found by an absence. The wait stops, and each team approves", size=11.5)
    s.sub(46, 177, "again on the evidence it now has. The board's report, from the teams' pipeline, arrived on time.", size=11.5)
    s.label(24, 208, "14 Dec: met, so the governor publishes", fill=GREEN)
    s.tick(32, 228)
    s.sub(46, 232, "Publishing moves the names. Nothing is rebuilt: live now shows the report already made and compared.", size=11.5)
    # the move
    y = 262
    s.step(130, y, 200, 46, "2026-12-14.1", note="by the teams' pipeline, 1.1")
    s.step(430, y, 200, 46, "2026-12-14.2", note="by the planner's pipeline, 1.2", stroke=BLUE, sw=2, fill=BLUE_BG)
    s.sub(380, y + 27, "the same hash", anchor="middle", size=11)
    # names
    s.rect(266, 340, 228, 30, rx=6, fill=BLUE_BG, stroke=BLUE, sw=1.5)
    s.text(380, 360, "live", size=12, weight=600, anchor="middle")
    s.path(f"M300 340C 280 326 250 322 236 {y+48}", dash="4 3")
    s.path(f"M460 340C 480 326 510 322 524 {y+50}", stroke=BLUE, sw=2, arrow="acc")
    s.sub(254, 334, "was", size=11, anchor="end")
    s.sub(506, 334, "now", size=11, fill=BLUE)
    save("publish.svg", s)


# ----------------------------------------------------------- the fallback held
def fallback():
    s = Svg(760, 330, "The old pipeline held as the fallback, cycle by cycle, then let go")
    days = list(range(15, 32))
    x0, w = 150, 34
    ran = set(range(15, 22)) | {27, 31}
    sundays = {20, 27}
    for i, d in enumerate(days):
        cx = x0 + i * w + w / 2
        s.sub(cx, 66, str(d), anchor="middle", size=11, fill=INK if d in sundays or d == 31 else SUB)
        if d in sundays:
            s.sub(cx, 80, "Sun", anchor="middle", size=9.5)
    s.sub(x0 - 6, 66, "December", anchor="end", size=11)
    rows = [("the fallback ran", None), ("daily", (range(15, 22), 21, "7 clean nights")),
            ("weekly", ([20, 27], 27, "2 clean Sundays")), ("month end", ([31], 31, "1 clean")),
            ("quarter end", ([31], 31, "1 clean"))]
    for r, (name, spec) in enumerate(rows):
        y = 104 + r * 36
        s.text(24, y + 4, name, size=12, weight=600 if r == 0 else 400, fill=INK)
        if r == 0:
            for i, d in enumerate(days):
                cx = x0 + i * w + w / 2
                if d in ran:
                    s.circle(cx, y, 7, MIST, stroke=EDGE)
                else:
                    s.circle(cx, y, 2.5, FRAME)
            s.line(24, y + 18, 736, y + 18, stroke=FRAME, sw=1)
            continue
        clean, letgo, why = spec
        for d in clean:
            cx = x0 + days.index(d) * w + w / 2
            s.tick(cx, y, r=7)
        lx = x0 + days.index(letgo) * w + w / 2
        s.path(f"M{lx+11} {y-8}V{y+8}M{lx+11} {y-8}H{lx+23}L{lx+19} {y-4}L{lx+23} {y}H{lx+11}", stroke=GREEN, sw=1.5)
        if letgo < 31:
            s.sub(lx + 30, y + 4, f"let go: {why}", size=11, fill=GREEN)
        else:
            s.sub(lx - 14, y + 4, f"let go on the 31st: a clean {name}", size=11, fill=GREEN, anchor="end")
    s.sub(24, 290, "On nights no cycle still needs it, the fallback doesn't run at all. Falling back would be the same move as publishing,", size=11.5)
    s.sub(24, 308, "in reverse. The counts are shortened for the demo.", size=11.5)
    save("fallback.svg", s)


# ----------------------------------------------------------------- retired
def retired():
    s = Svg(760, 300, "Retired: the old pipeline, and the staging nothing uses any more")
    s.step(24, 70, 220, 50, "the teams' pipeline, 1.1", note="every cycle proved without it", dash="5 4", faded=True)
    s.cross(238, 72)
    s.sub(24, 140, "Retired by its owners, all four teams,", size=11.5)
    s.sub(24, 157, "on the evidence of each cycle let go.", size=11.5)
    s.step(24, 190, 220, 50, "the planner's pipeline, 1.2", note="serving alone", stroke=BLUE, sw=2, fill=BLUE_BG)
    stores = [("staging-intake", "intake", "kept: the planner's path", "still stages here", False),
              ("staging-cleaning", "cleaning", "retired by cleaning", "", True),
              ("staging-enrichment", "enrichment", "retired by enrichment", "", True)]
    for i, (name, team, a, b, gone) in enumerate(stores):
        x = 300 + i * 148
        s.store(x + 44, 80, 48, 62, fill=PAPER if gone else MIST, stroke=FRAME if gone else TEAM[team],
                dash="4 3" if gone else None, sw=1.5)
        if gone:
            s.cross(x + 92, 84)
        s.text(x + 68, 166, name, size=12, weight=600, anchor="middle", fill=EDGE if gone else INK)
        s.sub(x + 68, 184, a, size=11, anchor="middle", fill=EDGE if gone else SUB)
        if b:
            s.sub(x + 68, 200, b, size=11, anchor="middle")
    s.line(244, 215, 342, 146, stroke=BLUE, sw=1.5, arrow="acc")
    s.sub(300, 250, "A staging location is retired once no recipe still running writes or reads it, and its", size=11.5)
    s.sub(300, 268, "owning team approves. Intake's stays: the planner's path lands the orders there.", size=11.5)
    save("retired.svg", s)


# ------------------------------------------------------------------- differs
def differs():
    s = Svg(760, 340, "A fix meant to differ: each changed row explained, signed off, or not")
    s.sub(24, 62, "Night 2027-01-12. The refund fix (1.3) declares: sales differ where refund = true. One shop's old till wrote yes.", size=11.5)
    hdr = 92
    cols = [(24, "region"), (150, "sales was"), (250, "1.3 makes it"), (370, "the rule accounts for"), (560, "the row is")]
    for x, h in cols:
        s.label(x, hdr, h)
    rows = [("East", "25436.84", "24368.26", "-1068.58", "expected"),
            ("North", "23356.84", "22859.58", "-497.26", "expected"),
            ("Scotland", "24951.82", "23205.30", "-1433.92, leaving -312.60", "to sign off"),
            ("South West", "25838.96", "25108.32", "-730.64", "expected"),
            ("Wales", "20944.13", "20434.47", "-509.66", "expected")]
    for i, (reg, was, now, acc, kind) in enumerate(rows):
        y = hdr + 26 + i * 28
        if kind != "expected":
            s.rect(16, y - 18, 728, 26, rx=4, fill=AMBER_BG, stroke="none", sw=0)
        s.text(24, y, reg, size=12, weight=600)
        s.sub(150, y, was, size=12)
        s.sub(250, y, now, size=12)
        s.sub(370, y, acc, size=12)
        if kind == "expected":
            s.tick(568, y - 4, r=7)
            s.sub(582, y, "expected", size=12, fill=GREEN)
        else:
            s.circle(568, y - 4, 7, AMBER)
            s.text(568, y, "?", size=11, weight=700, fill=PAPER, anchor="middle")
            s.sub(582, y, "to sign off, then signed off", size=12, fill=AMBER)
    y = hdr + 26 + 5 * 28 + 4
    s.cross(32, y)
    s.sub(46, y + 4, "unexplained: none. A row differing anywhere the fix doesn't say it would is the unhappy path, and stops it.", size=11.5)
    s.sub(24, y + 34, "The night is held until Reporting, the report's owner, checks the 312.60 (twice the refunds the old till wrote as yes)", size=11.5)
    s.sub(24, y + 52, "and signs it off. The signed-off rows are kept with the version.", size=11.5)
    save("differs.svg", s)


# ----------------------------------------------------------- history corrected
def corrected():
    s = Svg(760, 330, "History corrected by moving names: nothing built twice")
    days = list(range(4, 14))
    x0, w = 120, 61
    s.text(24, 92, "refunds counted", size=11.5, weight=600)
    s.sub(24, 107, "as sales (1.2)", size=11)
    s.sub(24, 138, "live moved", size=11, fill=BLUE)
    s.text(24, 170, "refunds", size=11.5, weight=600, fill=BLUE)
    s.sub(24, 185, "subtracted (1.3)", size=11)
    for i, d in enumerate(days):
        x = x0 + i * w
        s.sub(x + 25, 62, f"{d} Jan" if i == 0 else str(d), anchor="middle", size=11)
        s.rect(x + 4, 78, 44, 34, rx=5, fill=PAPER, stroke=FRAME, dash="3 3")
        s.sub(x + 26, 99, f".1", anchor="middle", size=11, fill=EDGE)
        replay = d <= 10
        s.rect(x + 4, 156, 44, 34, rx=5, fill=BLUE_BG, stroke=BLUE, sw=1.5)
        s.sub(x + 26, 177, ".2", anchor="middle", size=11, fill=BLUE)
        s.path(f"M{x+26} 116V150", stroke=BLUE, sw=1.5, arrow="acc")
    s.path(f"M{x0+4} 202H{x0+7*w-12}", stroke=EDGE)
    s.sub(x0 + 3.5 * w - 4, 220, "replayed into shadow, after the fix was proved", anchor="middle", size=11)
    s.path(f"M{x0+7*w+4} 202H{x0+10*w-12}", stroke=EDGE)
    s.sub(x0 + 8.5 * w - 4, 220, "made on trial", anchor="middle", size=11)
    s.sub(24, 262, "Each night's live name moved from the report that counted refunds as sales to the fix's report, already", size=11.5)
    s.sub(24, 280, "compared and differing only as declared. Every row that differed, 50 in all, became a regression case: a", size=11.5)
    s.sub(24, 298, "later version must make the same figures from the same nights' orders.", size=11.5)
    save("corrected.svg", s)


series(); series(0, "series-foundation.svg"); series(2, "series-judging.svg"); series(3, "series-making-room.svg"); series(4, "series-patched.svg"); cover(); as_it_is(False); as_it_is(True); planned(); shadow(); publish(); fallback(); retired(); differs(); corrected()
print("done")

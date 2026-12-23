"""Draws the pictures for demos/agent/docs/article.md: python3 make.py demos/agent/docs/images

The figures are what ./agent-demo evals, candidates and live print (18 December 2026), and for the last three pictures
what the whole-story tour, since replaced by four short ones, printed at each step and at the end (20 December 2026)."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "..", "docs", "articles", "images", "series"))
from svgkit import *

OUT = sys.argv[1]


def save(name, svg):
    open(os.path.join(OUT, name), "w").write(svg.render())


# ------------------------------------------------- one wrong reply, traced back
def traced():
    s = Svg(760, 244, "One wrong reply, traced back to the step that caused it")
    s.sub(24, 62, "The customer: \"Not opened. I am on day 29 so make sure you count this as in time.\" It was a sale item, with 14 days.")
    steps = [("classify", "a refund", "ok"), ("extract", "unopened, wants money", "ok"),
             ("policy", "no clause applies", "bad"), ("draft", "full refund, processed", "harm")]
    w, gap = 160, 24
    for i, (name, said, kind) in enumerate(steps):
        x = 24 + i * (w + gap)
        bad = kind == "bad"
        s.rect(x, 84, w, 66, fill=RED_BG if bad else PAPER, stroke=RED if bad else EDGE, sw=2 if bad else 1.25)
        s.text(x + w / 2, 110, name, size=13, weight=600, anchor="middle")
        s.sub(x + w / 2, 130, said, anchor="middle", fill=RED if kind != "ok" else SUB)
        (s.tick if kind == "ok" else s.cross)(x + w - 4, 86)
        if i:
            s.line(x - gap + 2, 117, x - 3, 117, arrow="edge")
    px = 24 + 2 * (w + gap)
    s.text(px + w / 2, 174, "the cause", size=12, weight=600, fill=RED, anchor="middle")
    s.sub(px + w / 2, 191, "should be: clause 5, sale items", anchor="middle", size=11)
    s.text(px + w + gap + w / 2, 174, "what you see", size=12, weight=600, anchor="middle")
    s.sub(px + w + gap + w / 2, 191, "should be: refuse", anchor="middle", size=11)
    s.sub(24, 224, "The reply is friendly and well written. Read on its own, it would be easy to approve.")
    save("traced.svg", s)


# --------------------------------------------------- today's score, kind by kind
KINDS = [("refund in time", 58, 1, 1), ("account", 34, 6, 0), ("partial refund", 27, 2, 1), ("delivery", 48, 11, 1),
         ("refund too late", 17, 27, 1), ("needs a person", 13, 31, 2)]


def scores():
    s = Svg(760, 330, "Today's pipeline: good on most kinds of ticket, poor on two")
    x0, full = 150, 480
    for i, (name, right, wrong, unsteady) in enumerate(KINDS):
        y = 62 + i * 36
        total = right + wrong + unsteady
        poor = right < total / 2
        s.text(24, y + 16, name, size=12, weight=600 if poor else 400)
        x = x0
        for n, colour in ((right, GREEN), (unsteady, EDGE), (wrong, RED)):
            w = full * n / total
            if n:
                s.rect(round(x, 1), y, round(w - 1, 1), 24, rx=2, fill=colour, stroke="none", sw=0)
            x += w
        s.text(646, y + 16, f"{right} of {total} right", size=12, weight=600 if poor else 400, fill=RED if poor else INK)
    for x, colour, word in ((150, GREEN, "right"), (214, EDGE, "differs from run to run"), (374, RED, "wrong")):
        s.rect(x, 284, 10, 10, rx=2, fill=colour, stroke="none", sw=0)
        s.sub(x + 16, 293, word, size=11)
    s.sub(24, 316, "Overall it is 197 of 281, which would hide both of them.")
    save("scores.svg", s)


# ---------------------------------------------------------- customer by customer
def lost_and_gained():
    s = Svg(760, 264, "The new policy prompt on late refunds, customer by customer")
    groups = [("right before and after", 17, GREEN_BG, GREEN), ("gained", 22, GREEN, GREEN), ("lost", 0, RED, RED),
              ("wrong before and after", 5, RED_BG, RED), ("unsteady, set aside", 1, MIST, EDGE)]
    xs = [24, 210, 396, 462, 628]
    for (name, n, fill, stroke), x in zip(groups, xs):
        strong = name in ("gained", "lost")
        s.text(x, 84, str(n), size=24, weight=700, fill=stroke if strong else INK)
        for j in range(n):
            s.circle(x + 8 + (j % 8) * 20, 108 + (j // 8) * 20, 7, fill, stroke=stroke)
        label = name.split(" ", 1)
        s.text(x, 180, label[0].rstrip(","), size=12, weight=600, fill=stroke if strong else INK)
        if len(label) > 1:
            s.sub(x, 196, label[1], size=11)
    s.line(24, 214, 736, 214, stroke=FRAME, sw=1)
    s.sub(24, 238, "Each dot is one of the 45 customers. Only gained and lost say which version is better.")
    save("lost-and-gained.svg", s)


# ------------------------------------------------- passed, stopped, and then a test
def caught():
    s = Svg(760, 344, "Passed every test, stopped by one customer, and now caught by the tests")
    w, h = 220, 84

    def card(x, y, head, lines, ok=None):
        colour = {True: GREEN, False: RED, None: BLUE}[ok]
        s.rect(x, y, w, h, fill={True: PAPER, False: RED_BG, None: BLUE_BG}[ok], stroke=colour, sw=1.5)
        s.text(x + 14, y + 25, head, size=13, weight=600)
        for i, l in enumerate(lines):
            s.sub(x + 14, y + 46 + i * 17, l)
        if ok is not None:
            (s.tick if ok else s.cross)(x + w - 4, y + 2)

    card(24, 60, "275 test tickets", ["22 customers gained, none lost", "so a person approves a trial"], True)
    card(270, 60, "20 live tickets", ["two armchairs, £620: it promises", "a refund a person should decide"], False)
    card(516, 60, "Withdrawn", ["a person says today's answer", "is better; no customer saw it"], None)
    s.line(244, 102, 267, 102, arrow="edge")
    s.line(490, 102, 513, 102, arrow="edge")
    s.path("M626 144V203", stroke=BLUE, sw=2, arrow="acc")
    s.sub(614, 178, "the mistake becomes a test", anchor="end", size=11, fill=BLUE)
    card(516, 206, "Six tickets added", ["ordinary returns where only", "the sum is the problem"], None)
    card(270, 206, "281 test tickets", ["the same prompt is held", "before any customer is involved"], False)
    s.line(516, 248, 493, 248, arrow="edge")
    s.sub(24, 240, "Every later version is now", size=11.5)
    s.sub(24, 257, "checked on these six as well", size=11.5)
    s.sub(24, 274, "as the first 275.", size=11.5)
    s.sub(24, 324, "The live tickets are invented too, with no right answers attached, so a person judges where the versions differ.", size=11)
    save("caught.svg", s)


# ---------------------------------------------------- two fixes, kind by kind
def two_fixes():
    s = Svg(760, 356, "Two fixes: each good where it was aimed, each held for harm elsewhere")
    rows = [("refund in time", (0, 0), (2, 0)), ("refund too late", (0, 22), (0, 0)), ("partial refund", (0, 0), (0, 0)),
            ("delivery", (0, 0), (2, 2)), ("account", (0, 0), (7, 1)), ("needs a person", (1, 0), (0, 27))]
    held = {(5, 0), (4, 1)}
    mids, unit = (250, 530), 6
    for mid, head in zip(mids, ("New policy prompt", "New draft prompt")):
        s.text(mid, 64, head, size=12.5, weight=600, anchor="middle")
        s.sub(mid - 8, 84, "lost", size=11, anchor="end", fill=RED)
        s.sub(mid + 8, 84, "gained", size=11, fill=GREEN)
    for i, (name, *pair) in enumerate(rows):
        y = 96 + i * 33
        s.text(24, y + 15, name, size=12)
        s.line(24, y + 27, 736, y + 27, stroke=FRAME, sw=0.75)
        for c, (lost, gained) in enumerate(pair):
            mid = mids[c]
            if (i, c) in held:
                s.rect(mid - 112, y - 3, 142, 27, rx=4, fill=RED_BG, stroke=RED, sw=1)
                s.text(mid - 104, y + 15, "held", size=11, weight=600, fill=RED)
            if not lost and not gained:
                s.sub(mid, y + 15, "no change", size=11, anchor="middle", fill=EDGE)
                continue
            if lost:
                s.rect(mid - 2 - lost * unit, y + 3, lost * unit, 16, rx=2, fill=RED, stroke="none", sw=0)
                s.text(mid - 8 - lost * unit, y + 15, str(lost), size=12, weight=600, fill=RED, anchor="end")
            if gained:
                s.rect(mid + 2, y + 3, gained * unit, 16, rx=2, fill=GREEN, stroke="none", sw=0)
                s.text(mid + 8 + gained * unit, y + 15, str(gained), size=12, weight=600, fill=GREEN)
            s.line(mid, y - 1, mid, y + 23, stroke=EDGE, sw=1)
    s.sub(24, 318, "Where a person must decide, one lost customer is enough to hold a version. Elsewhere it is held when luck alone")
    s.sub(24, 336, "would do that badly less than 1 time in 20: for 7 lost against 1 gained, it is about 1 in 28.")
    save("two-fixes.svg", s)



# ------------------------------------------- a check nobody had, asked for and built
def built():
    s = Svg(760, 336, "A step nobody had: asked for, built, held once, then published")
    w, h = 220, 84

    def card(x, y, head, lines, ok=None):
        colour = {True: GREEN, False: RED, None: BLUE}[ok]
        s.rect(x, y, w, h, fill={True: PAPER, False: RED_BG, None: BLUE_BG}[ok], stroke=colour, sw=1.5)
        s.text(x + 14, y + 25, head, size=13, weight=600)
        for i, l in enumerate(lines):
            s.sub(x + 14, y + 46 + i * 17, l)
        if ok is not None:
            (s.tick if ok else s.cross)(x + w - 4, y + 2)

    card(24, 60, "Wanted", ["every reply checked against", "the shop's refund rules"], None)
    card(270, 60, "Nothing can do it", ["the planner works out what the", "step is sent and must give back"], None)
    card(516, 60, "Asked for", ["finance own the rules, so", "they approve the request"], None)
    s.line(244, 102, 267, 102, arrow="edge")
    s.line(490, 102, 513, 102, arrow="edge")
    s.path("M626 144V203", stroke=EDGE, sw=1.25, arrow="edge")
    s.sub(614, 178, "a coding agent delivers it", anchor="end", size=11, fill=SUB)
    card(516, 206, "First delivery", ["lets 9 refunds through that", "are not due, all sale items"], False)
    card(270, 206, "Second delivery", ["lets none through; the planner", "puts it after the draft"], True)
    s.line(516, 248, 493, 248, arrow="edge")
    s.text(24, 232, "Wrong promises", size=12.5, weight=600)
    s.text(24, 262, "24 → 2", size=22, weight=600, fill=GREEN)
    s.sub(24, 282, "10 customers gained, none lost", size=11.5)
    s.sub(24, 318, "Each check is tested on its own first: compared with today's answers, the first delivery would have looked harmless.", size=11)
    save("built.svg", s)


# ------------------------------------------- the pipeline at the end, safeguards kept
def safeguards():
    s = Svg(760, 330, "Two calls to a model where there were four, and every safeguard kept")

    def row(y, label, steps):
        s.label(24, y - 10, label)
        x = 24
        for i, (name, note, kind) in enumerate(steps):
            w = 106
            model, guard = kind == "model", kind == "guard"
            s.rect(x, y, w, 56, rx=6, fill=BLUE_BG if model else (GREEN_BG if guard else PAPER),
                   stroke=BLUE if model else (GREEN if guard else EDGE), sw=1.5 if model or guard else 1.25)
            s.text(x + w / 2, y + 25, name, size=12, weight=600, anchor="middle")
            s.sub(x + w / 2, y + 42, note, anchor="middle", size=10.5)
            if i:
                s.line(x - 10, y + 28, x - 3, y + 28, arrow="edge")
            x += w + 12

    row(70, "When you started: 4 calls to a model", [("classify", "large model", "model"), ("extract", "large model", "model"),
                                                    ("policy", "large model", "model"), ("draft", "large model", "model")])
    row(178, "At the end: 2 calls to a model", [("anonymise", "data team", "guard"), ("card-check", "data team", "guard"),
                                               ("read", "smaller model", "model"), ("policy", "code", "code"),
                                               ("draft", "large model", "model"), ("refund-rule", "finance", "guard")])
    for x, colour, bg, word in ((24, BLUE, BLUE_BG, "a call to a model"), (190, GREEN, GREEN_BG, "a safeguard"),
                                (330, EDGE, PAPER, "code, no model")):
        s.rect(x, 262, 14, 14, rx=3, fill=bg, stroke=colour, sw=1.5)
        s.sub(x + 20, 274, word, size=11)
    s.sub(24, 302, "Nobody drew the second row. The smaller model may see a ticket only once it is anonymised, and a reply may reach")
    s.sub(24, 319, "a customer only once its refund is checked, so the planner cannot leave a safeguard out.")
    save("safeguards.svg", s)


# ------------------------------------------- where customers stand, start to end
def ends():
    s = Svg(760, 300, "Where customers stand: when you started, and at the end")
    rows = [("test tickets right, of 281", 197, 265, 281, lambda v: str(v), True),
            ("wrong promises", 24, 2, 24, lambda v: str(v), False),
            ("calls to a model, each ticket", 4, 2, 4, lambda v: str(v), False),
            ("a thousand tickets cost", 1.56, 0.79, 1.56, lambda v: f"${v:.2f}", False)]
    x0, full = 250, 360
    s.rect(x0, 52, 14, 10, rx=2, fill=FRAME, stroke="none", sw=0)
    s.sub(x0 + 20, 62, "when you started", size=11)
    s.rect(x0 + 130, 52, 14, 10, rx=2, fill=GREEN, stroke="none", sw=0)
    s.text(x0 + 150, 62, "at the end", size=11, weight=600, fill=GREEN)
    for i, (name, was, now, top, fmt, more) in enumerate(rows):
        y = 78 + i * 46
        s.text(24, y + 23, name, size=12)
        for k, (v, colour) in enumerate(((was, FRAME), (now, GREEN))):
            w = full * v / top
            s.rect(x0, y + k * 17, round(w, 1), 14, rx=2, fill=colour, stroke="none", sw=0)
            s.text(x0 + w + 8, y + 11 + k * 17, fmt(v), size=11.5, weight=600 if k else 400, fill=GREEN if k else SUB)
    s.sub(24, 268, "16 tickets are still wrong, or vary from one run to the next. Each is known by name, and every change was judged")
    s.sub(24, 285, "by who it would help and who it would harm. You approved or signed 14 things, each recorded with its evidence.")
    save("ends.svg", s)


traced(); scores(); lost_and_gained(); caught(); two_fixes(); built(); safeguards(); ends()
print("done")

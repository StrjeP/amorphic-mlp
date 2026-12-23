"""Draws the pictures for demos/forced-change/docs/article.md: python3 make.py demos/forced-change/docs/images

The figures are what ./forced-change-demo prints (20 December 2026)."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "..", "docs", "articles", "images", "series"))
from svgkit import *

OUT = sys.argv[1]
MONO = "ui-monospace, SFMono-Regular, Menlo, Consolas, monospace"


def save(name, svg):
    open(os.path.join(OUT, name), "w").write(svg.render())


def mono(s, x, y, text, fill=INK, size=11):
    s.add(f'<text x="{x}" y="{y}" font-size="{size}" font-family="{MONO}" fill="{fill}">{escape(text)}</text>')


# ------------------------------------------ the AI writes once, plain software applies it
def written_once():
    s = Svg(760, 340, "The AI writes the change once, and plain software applies it")
    s.rect(24, 120, 120, 84, fill=BLUE_BG, stroke=BLUE, sw=1.5)
    s.text(84, 152, "An AI", size=13, weight=600, anchor="middle")
    s.sub(84, 172, "reads the release", size=11, anchor="middle")
    s.sub(84, 187, "notes, once", size=11, anchor="middle")
    s.line(146, 162, 185, 162, arrow="edge")
    s.rect(188, 72, 292, 180, stroke=INK, sw=1.5)
    s.text(204, 98, "The rewrite", size=13, weight=600)
    s.sub(464, 98, "read, then proved", size=11, anchor="end")
    for i, (line, colour) in enumerate([("ChangeMethodName", SUB), ("  Dates parseIso(String)", INK), ("  -> readIso", GREEN),
                                        ("ChangeMethodName", SUB), ("  Dates parse(String)", INK), ("  -> read", GREEN)]):
        mono(s, 204, 126 + i * 19, line, colour, 12)
    for i, name in enumerate(("checkout", "delivery", "gift-cards", "returns")):
        y = 62 + i * 52
        s.path(f"M482 162L536 {y + 20}", arrow="edge")
        s.rect(540, y, 196, 40)
        s.text(554, y + 25, name, size=12, weight=600)
        s.sub(722, y + 25, "patched, on trial", size=11, anchor="end")
    s.label(84, 284, "may differ each time", fill=BLUE, anchor="middle")
    s.label(460, 284, "the same result every time", fill=GREEN, anchor="middle")
    s.line(188, 268, 736, 268, stroke=GREEN, sw=1.5)
    s.line(24, 268, 144, 268, stroke=BLUE, sw=1.5)
    s.sub(24, 320, "The rules are shortened here. The whole file is 11 lines, and contains no program.")
    save("written-once.svg", s)


# ----------------------------------------------------- one date, read two ways
def two_ways():
    s = Svg(760, 262, "One receipt, read two ways")
    s.rect(24, 86, 170, 92, fill=MIST)
    s.sub(109, 112, "bought on", size=11, anchor="middle")
    s.text(109, 138, "02/03/2027", size=18, weight=700, anchor="middle")
    s.sub(109, 162, "returned on 4 March", size=11, anchor="middle")
    for y, who, read, ago, said, ok in ((62, "The old build, still answering", "day first: 2 March", "2 days ago", "allowed", True),
                                        (140, "The patched build, only compared", "month first: 3 February", "29 days ago", "refused", False)):
        s.path(f"M196 132L247 {y + 31}", arrow="edge")
        s.rect(250, y, 486, 62, fill=PAPER if ok else RED_BG, stroke=GREEN if ok else RED, sw=1.5)
        s.text(266, y + 25, who, size=12.5, weight=600)
        s.sub(266, y + 45, f"{read}, {ago}")
        s.text(690, y + 37, said, size=13, weight=600, fill=GREEN if ok else RED, anchor="end")
        (s.tick if ok else s.cross)(712, y + 32)
    s.sub(24, 228, "A return is allowed for 28 days. Every recorded case had passed, because none had a date that could show this.")
    s.sub(24, 246, "The release notes of the fixed library do not mention it.")
    save("two-ways.svg", s)


# ---------------------------------------------- the correction goes back over all four
def one_catch():
    s = Svg(760, 318, "One correction, run over every service again")
    s.rect(24, 72, 190, 84, fill=RED_BG, stroke=RED, sw=1.5)
    s.text(38, 98, "Rewrite 1.0, withdrawn", size=12.5, weight=600)
    mono(s, 38, 122, "parse(text)")
    mono(s, 38, 140, "-> read(text)", RED)
    s.line(119, 158, 119, 181, arrow="edge")
    s.rect(24, 184, 190, 84, stroke=GREEN, sw=1.5)
    s.text(38, 210, "Rewrite 1.1, proved", size=12.5, weight=600)
    mono(s, 38, 234, "parse(text)")
    mono(s, 38, 252, "-> read(text, DAY_FIRST)", GREEN, 10.5)
    rows = [("checkout", "the same build", "nothing to do", MIST, EDGE),
            ("delivery", "the same build", "nothing to do", MIST, EDGE),
            ("returns", "a different build", "the one that was held", PAPER, GREEN),
            ("gift-cards", "a different build", "had served the fault since Wednesday", AMBER_BG, AMBER)]
    for i, (name, what, why, fill, stroke) in enumerate(rows):
        y = 62 + i * 54
        s.path(f"M216 226L267 {y + 21}", arrow="edge")
        s.rect(270, y, 466, 42, fill=fill, stroke=stroke, sw=2 if name == "gift-cards" else 1.25)
        s.text(286, y + 26, name, size=12.5, weight=600)
        s.text(390, y + 26, what, size=12)
        s.sub(722, y + 26, why, size=11.5, anchor="end")
    s.sub(24, 300, "gift-cards had passed on 120 requests. Every card ran to the end of a month, and there is no month 28, 30 or 31 to mistake it for.")
    save("one-catch.svg", s)


written_once(); two_ways(); one_catch()
print("done")

"""Draws the pictures for docs/articles/work-you-dont-run.md: python3 make.py docs/articles/images/promises

The figures are what ./pipeline-demo tour promises prints (21 December 2026)."""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "pipeline"))
from svgkit import *

OUT = sys.argv[1]


def save(name, svg):
    open(os.path.join(OUT, name), "w").write(svg.render())


def box(s, x, y, w, h, title, *lines, fill=PAPER, stroke=EDGE, sw=1.25, dash=None):
    s.rect(x, y, w, h, fill=fill, stroke=stroke, sw=sw, dash=dash)
    top = y + h / 2 + 4 - len(lines) * 8
    s.text(x + w / 2, top, title, size=12.5, weight=600, anchor="middle")
    for i, line in enumerate(lines):
        s.sub(x + w / 2, top + 17 + i * 16, line, size=11, anchor="middle")


# ------------------------------------------------------- one promise, then two orders
def two_orders():
    s = Svg(760, 334, "One promise becomes two orders, before anything is late")
    s.label(24, 66, "Agreed on Saturday")
    box(s, 24, 80, 190, 66, "The promise", "enough in every shop", "by Friday 12 February", fill=BLUE_BG, stroke=BLUE, sw=1.5)
    s.line(119, 148, 119, 189, arrow="edge")
    box(s, 24, 192, 190, 66, "One order", "240 copies", "from the wholesaler")

    s.label(244, 66, "Heard on Monday", fill=AMBER)
    s.line(216, 225, 241, 225, arrow="edge")
    box(s, 244, 192, 176, 66, "Their word", "160 copies by Friday,", "80 on the 22nd", fill=AMBER_BG, stroke=AMBER, dash="4 3")
    s.line(332, 190, 332, 149, arrow="edge")
    box(s, 244, 80, 176, 66, "In danger", "with four days left", "to do something", fill=AMBER_BG, stroke=AMBER, sw=1.5)
    s.line(422, 113, 447, 113, arrow="edge")

    s.label(450, 66, "Chosen on Monday", fill=GREEN)
    box(s, 450, 80, 286, 66, "The same promise", "enough in every shop", "by Friday 12 February", fill=BLUE_BG, stroke=BLUE, sw=1.5)
    s.line(518, 148, 518, 189, arrow="edge")
    s.line(668, 148, 668, 189, arrow="edge")
    box(s, 450, 192, 136, 66, "The first order", "now 160 copies,", "the wholesaler")
    box(s, 600, 192, 136, 66, "A second order", "80 copies, another", "wholesaler, £96 more", stroke=GREEN, sw=1.5)
    s.sub(24, 292, "The record keeps what the order was, why it changed and who agreed, and shows that both orders came from it.")
    s.sub(24, 310, "The other way out was a new date for the 80 copies, at no extra cost.")
    save("two-orders.svg", s)


# ----------------------------------------------------------- what they said, what we counted
def told_and_known():
    s = Svg(760, 310, "Told, and known: only the count keeps the promise")
    cols = (120, 330, 540)
    for x, day in zip(cols, ("Monday", "Wednesday", "Friday")):
        s.label(x + 98, 66, day, anchor="middle")
    s.text(24, 112, "Told", size=13, weight=600)
    s.sub(24, 129, "their word", size=11)
    s.text(24, 206, "Known", size=13, weight=600)
    s.sub(24, 223, "our count", size=11)
    box(s, 120, 82, 196, 66, "Confirmed", "160 copies, here on Friday", dash="4 3")
    box(s, 330, 82, 196, 66, "Sent", "160 copies, and an invoice", "for all of them", dash="4 3")
    s.line(24, 162, 736, 162, stroke=FRAME, sw=1)
    s.text(218, 210, "nothing yet", size=11.5, fill=EDGE, anchor="middle")
    s.text(428, 210, "nothing yet", size=11.5, fill=EDGE, anchor="middle")
    box(s, 540, 176, 196, 66, "Counted", "159 copies: near enough,", "by the rule we set", fill=GREEN_BG, stroke=GREEN, sw=1.5)
    s.text(638, 119, "nothing more to say", size=11.5, fill=EDGE, anchor="middle")
    s.tick(722, 190)
    s.sub(24, 274, "What we are told moves an expectation along. Only what we have checked can meet it.")
    s.sub(24, 292, "Both numbers are kept, and the missing copy turned up again in the accountant's figures.")
    save("told-and-known.svg", s)


two_orders(); told_and_known()
print("done")

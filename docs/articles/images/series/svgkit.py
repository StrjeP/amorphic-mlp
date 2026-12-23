"""A tiny SVG kit in the storyboard's style (GitHub-like palette)."""
from xml.sax.saxutils import escape

INK, SUB, EDGE, FRAME, PAPER, MIST = "#1F2328", "#57606A", "#8C959F", "#D0D7DE", "#FFFFFF", "#F6F8FA"
BLUE, BLUE_BG, GREEN, GREEN_BG, RED, RED_BG, AMBER, AMBER_BG = (
    "#0969DA", "#DDF4FF", "#1A7F37", "#DAFBE1", "#CF222E", "#FFEBE9", "#9A6700", "#FFF8C5")
TEAM = {"intake": "#8250DF", "cleaning": "#BF8700", "enrichment": "#1A7F37", "reporting": "#BC4C00"}
FONT = "-apple-system, 'Segoe UI', Helvetica, Arial, sans-serif"


class Svg:
    def __init__(self, w, h, title):
        self.w, self.h, self.title, self.parts = w, h, title, []
        self.rect(0.5, 0.5, w - 1, h - 1, rx=10, fill=PAPER, stroke=FRAME, sw=1)
        self.text(24, 34, title, size=15, weight=600)

    def add(self, s):
        self.parts.append(s)

    def rect(self, x, y, w, h, rx=8, fill="none", stroke=EDGE, sw=1.25, dash=None):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        self.add(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}"{d}/>')

    def text(self, x, y, s, size=11.5, weight=400, fill=INK, anchor="start", spacing=None, italic=False):
        ls = f' letter-spacing="{spacing}"' if spacing else ""
        it = ' font-style="italic"' if italic else ""
        self.add(f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{weight}" fill="{fill}" text-anchor="{anchor}"{ls}{it}>{escape(s)}</text>')

    def sub(self, x, y, s, anchor="start", size=11.5, fill=SUB, **k):
        self.text(x, y, s, size=size, fill=fill, anchor=anchor, **k)

    def label(self, x, y, s, fill=EDGE, anchor="start"):
        self.text(x, y, s.upper(), size=10, weight=600, fill=fill, anchor=anchor, spacing=0.5)

    def line(self, x1, y1, x2, y2, stroke=EDGE, sw=1.25, dash=None, arrow=None):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        m = f' marker-end="url(#{arrow})"' if arrow else ""
        self.add(f'<path d="M{x1} {y1}L{x2} {y2}" stroke="{stroke}" stroke-width="{sw}" fill="none"{d}{m}/>')

    def path(self, d, stroke=EDGE, sw=1.25, dash=None, arrow=None, fill="none"):
        da = f' stroke-dasharray="{dash}"' if dash else ""
        m = f' marker-end="url(#{arrow})"' if arrow else ""
        self.add(f'<path d="{d}" stroke="{stroke}" stroke-width="{sw}" fill="{fill}"{da}{m}/>')

    def circle(self, cx, cy, r, fill, stroke="none", sw=1.25):
        self.add(f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}"/>')

    def tick(self, cx, cy, colour=GREEN, r=8):
        self.circle(cx, cy, r, colour)
        self.path(f"M{cx-3.6} {cy+0.2}L{cx-1} {cy+2.8}L{cx+3.8} {cy-2.6}", stroke=PAPER, sw=1.8)

    def cross(self, cx, cy, colour=RED, r=8):
        self.circle(cx, cy, r, colour)
        self.path(f"M{cx-3} {cy-3}L{cx+3} {cy+3}M{cx+3} {cy-3}L{cx-3} {cy+3}", stroke=PAPER, sw=1.8)

    def store(self, x, y, w, h, fill=MIST, stroke=EDGE, sw=1.25, dash=None):
        """A cylinder: a staged copy."""
        e = 5
        d = f' stroke-dasharray="{dash}"' if dash else ""
        self.add(f'<path d="M{x} {y+e}V{y+h-e}A{w/2} {e} 0 0 0 {x+w} {y+h-e}V{y+e}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}"{d}/>')
        self.add(f'<ellipse cx="{x+w/2}" cy="{y+e}" rx="{w/2}" ry="{e}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}"{d}/>')

    def step(self, x, y, w, h, name, team=None, fill=PAPER, stroke=EDGE, sw=1.25, dash=None, note=None, faded=False):
        self.rect(x, y, w, h, rx=6, fill=fill, stroke=stroke, sw=sw, dash=dash)
        if team:
            self.add(f'<rect x="{x+1}" y="{y+1}" width="{w-2}" height="4" rx="2" fill="{TEAM[team]}"{" opacity=\"0.35\"" if faded else ""}/>')
        cy = y + h / 2 + (4 if note is None else -2)
        self.text(x + w / 2, cy, name, size=11.5, weight=600, fill=EDGE if faded else INK, anchor="middle")
        if note:
            self.sub(x + w / 2, cy + 15, note, anchor="middle", size=10.5, fill=EDGE if faded else SUB)

    def legend_team(self, x, y):
        for t, c in TEAM.items():
            self.add(f'<rect x="{x}" y="{y-8}" width="14" height="4" rx="2" fill="{c}"/>')
            self.sub(x + 20, y - 2, t, size=11)
            x += 30 + len(t) * 6.2

    def render(self):
        defs = ('<defs>'
                f'<marker id="acc" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L10 5L0 10z" fill="{BLUE}"/></marker>'
                f'<marker id="edge" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L10 5L0 10z" fill="{EDGE}"/></marker>'
                f'<marker id="green" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto"><path d="M0 0L10 5L0 10z" fill="{GREEN}"/></marker>'
                '</defs>')
        t = escape(self.title)
        return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {self.w} {self.h}" width="{self.w}" height="{self.h}" '
                f'role="img" aria-label="{t}" font-family="{FONT}"><title>{t}</title>{defs}' + "".join(self.parts) + "</svg>\n")

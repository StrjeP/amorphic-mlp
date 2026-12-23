"""Makes the article's pictures from a page that ./demo picture wrote: python3 make.py <network.html>.

Each is one morning's drawing, as the demo drew it, with the page's light colours written into it so that it stands alone.
The page was drawn from a fresh run with Leeds' file for Sunday 28 February held back (demos/pipeline/docs/guide-one-late-file.md)."""
import re
import sys
from pathlib import Path

page = Path(sys.argv[1]).read_text()
style = re.search(r"<style>(.*?)</style>", page, re.S).group(1)
style = re.sub(r"@media \(prefers-color-scheme: dark\) \{.*?\} \}\n", "", style, flags=re.S)
style = "\n".join(line for line in style.splitlines() if not line.startswith(("body", "h1", "section", "ul")))
defs = re.search(r"<defs>.*?</defs>", page, re.S).group(0)
pictures = re.findall(r'<svg viewBox="[^"]*" role="img".*?</svg>', page, re.S)
names = {1: "monday", 2: "tuesday"}
for i, name in names.items():
    svg = pictures[i].replace('role="img"', 'xmlns="http://www.w3.org/2000/svg" role="img"', 1)
    svg = re.sub(r"(<svg[^>]*>)", lambda m: m.group(1) + f"<style>{style}\nsvg {{ background: #fff; font-family: -apple-system, 'Segoe UI', Helvetica, Arial, sans-serif; }}</style>{defs}"
                 + '<rect x="0" y="0" width="100%" height="100%" fill="#fff" stroke="none"/>', svg, count=1)
    Path(__file__).with_name(f"{name}.svg").write_text(svg + "\n")
    print("wrote", name + ".svg")

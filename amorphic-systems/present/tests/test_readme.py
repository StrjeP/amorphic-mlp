"""Keeps the example in README.md true: its graph is read, and must give the answers the page shows."""

from pathlib import Path

import present

PAGE = Path(__file__).parent.parent / "README.md"


def test_the_graph_on_the_page_gives_the_pages_answers(tmp_path, capsys):
    page = PAGE.read_text(encoding="utf-8")
    kitchen = tmp_path / "kitchen.json"
    kitchen.write_text(page.split("```json\n")[1].split("```")[0], encoding="utf-8")

    for question in ("touches", "without"):
        assert present.main([question, "the mill", "--graph", str(kitchen)]) == 0
        assert f"```text\n{capsys.readouterr().out}```" in page

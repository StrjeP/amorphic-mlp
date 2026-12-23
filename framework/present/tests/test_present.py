"""A birthday party at four o'clock. The cake is ordered from a baker, who gets flour from a mill."""

import json

import pytest

import present


def node(id, kind, label, **more):
    return {"id": id, "kind": kind, "label": label, **more}


def edge(source, target, **more):
    return {"source": source, "target": target, **more}


PARTY = {
    "directed": True,
    "multigraph": False,
    "graph": {"now": "Saturday morning", "kinds": {"expectation": "Expected", "made": "Made every week"}},
    "nodes": [
        node("baker", "who", "The baker"),
        node("mill", "who", "The mill", short="flour"),
        node("grocer", "who", "The grocer"),
        node("eggs", "thing", "Eggs", names=["a dozen eggs"], note="They are off sale"),
        node("tea", "expectation", "Tea at four", open=True, state="waiting"),
        node("cake", "expectation", "The cake", open=True, state="waiting", action="order biscuits instead"),
        node("kettle", "expectation", "The kettle, boiled", open=False, state="met"),
        node("music", "expectation", "The music", open=True, state="waiting"),
        node("bread", "made", "Bread on Sundays", standing=True),
        node("menu", "made", "The menu", standing=True),
    ],
    "edges": [
        edge("tea", "cake"),
        edge("tea", "kettle", gone="done"),
        edge("kettle", "grocer", gone="done"),
        edge("cake", "baker"),
        edge("cake", "eggs"),
        edge("baker", "mill"),
        edge("bread", "baker"),
        edge("menu", "bread", gone="goes-on", note="without bread"),
    ],
}


@pytest.fixture
def party():
    return present.load(json.dumps(PARTY))


def test_it_touches_whatever_rests_on_it_however_far_away(party):
    assert present.touches(party, "eggs") == {"cake": None, "tea": "cake"}
    assert set(present.touches(party, "mill")) == {"baker", "cake", "tea", "bread", "menu"}
    assert present.touches(party, "music") == {}


def test_what_would_break_is_only_what_cannot_do_without(party):
    broken, goes_on = present.without(party, "mill")
    assert set(broken) == {"baker", "cake", "tea", "bread"}
    assert broken["tea"] == "baker"
    assert goes_on == {"menu": "without bread"}


def test_what_has_come_already_cannot_break(party):
    assert present.without(party, "grocer") == ({}, {})
    assert "Every expectation that is open now could still be met." in present.say_without(party, "grocer")


def test_an_expectation_speaks_for_its_parts(party):
    said = present.say_without(party, "baker")
    assert said.startswith("If the baker went away now, Saturday morning\n\nThese expectations couldn't be met:\n  Tea at four: waiting (through the cake)\n")
    assert "\n  The cake" not in said
    assert "The baker (through" not in present.say_touches(party, "mill")
    assert "(through the baker)" in present.say_without(party, "mill")
    assert "These couldn't be made again:\n  Bread on Sundays\n" in said
    assert "The menu, without bread" in said
    assert "One other open expectation doesn't rest on it." in said


def test_what_is_proposed_is_said_beside_what_it_is_about(party):
    said = present.say_touches(party, "eggs")
    assert "They are off sale.\n\nExpected:\n  The cake: waiting\n    -> order biscuits instead\n  Tea at four: waiting (through the cake)" in said
    assert "Nothing is proposed about any of it." in present.say_touches(party, "grocer")
    assert "Nothing rests on it now." in present.say_touches(party, "music")


def test_things_are_found_by_what_they_are_called(party):
    assert present.find(party, "A DOZEN EGGS") == "eggs"
    assert present.find(party, "the cake") == "cake"
    assert present.find(party, "dozen") == "eggs"
    assert present.find(party, "kett") == "kettle"
    party.add_node("late", kind="expectation", label="The baker's van")
    assert present.find(party, "bake") == "baker", "the others only add to it"
    party.remove_node("late")
    with pytest.raises(present.Unknown, match="nothing here is called 'ettle'"):
        present.find(party, "ettle")
    with pytest.raises(present.Unknown, match="nothing here is called 'jelly'"):
        present.find(party, "jelly")
    with pytest.raises(present.Unknown, match="could be 7 things"):
        present.find(party, "the ")


def test_an_edge_to_nothing_is_refused():
    with pytest.raises(ValueError, match="'jam' is in an edge"):
        present.load(json.dumps({**PARTY, "edges": [edge("tea", "jam")]}))


def test_the_command_reads_a_file(tmp_path, capsys):
    file = tmp_path / "now.json"
    file.write_text(json.dumps(PARTY))
    assert present.main(["touches", "--graph", str(file), "Eggs"]) == 0
    assert "The cake" in capsys.readouterr().out
    assert present.main(["without", "--graph", str(file), "jelly"]) == 1
    assert "jelly" in capsys.readouterr().err

"""Tests for picture.py, on records made up here: a greeter moves from a service into the app."""
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import picture

SCRIPT = Path(picture.__file__)


def role(step, role_name, resolved, identity, realises=None, binding="remote"):
    return {"step": step, "role": role_name, "requested": "pkg:amorphic/greeter", "resolved": resolved,
            "binding": binding, "handle": None if binding == "local" else "http://greeter:8080",
            "instance": {"identity": identity, "realises": realises or resolved, "host": None}, "undeclared": False}


OLD = "pkg:amorphic/greeter@1.0?lang=python"
NEW = "pkg:amorphic/greeter@1.1?lang=java"


class Records:
    """A records folder written line by line, as the app writes it."""

    def __init__(self, folder):
        self.folder, self.lines, self.decisions, self.shapes, self.n = Path(folder), [], [], {}, 0

    def shape(self, name, app, *roles):
        address = f"pkg:topology/quote?hash={name}"
        self.shapes[name] = address
        self.lines.append({"topology": {"name": "quote", "caller": {"identity": app, "realises": "pkg:amorphic/app@0.1",
                                                                     "host": None}, "roles": list(roles), "address": address}})

    def quotes(self, shape, count, second, generation):
        for _ in range(count):
            self.n += 1
            at = f"2027-01-04T09:00:{second:02d}Z"
            # A quote writes a line for itself, and one for the call it led to.
            self.lines.append({"call": {"envelope": f"q{self.n}", "causedBy": [f"caller-{self.n}"],
                                        "generation": generation, "topology": self.shapes[shape], "at": at}})
            self.lines.append({"call": {"envelope": f"c{self.n}", "causedBy": [f"q{self.n}"],
                                        "generation": generation, "topology": self.shapes[shape], "at": at}})

    def decide(self, second, how, generation=None, **more):
        self.decisions.append(dict({"at": f"2027-01-04T09:00:{second:02d}Z", "by": "Ann", "how": how,
                                    "change": "table", "generation": generation}, **more))

    def write(self):
        (self.folder / "topology.jsonl").write_text("".join(json.dumps(l) + "\n" for l in self.lines))
        (self.folder / "decisions.jsonl").write_text("".join(json.dumps(d) + "\n" for d in self.decisions))
        return self.folder


class PictureTest(unittest.TestCase):

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.records = Records(self.tmp.name)
        r = self.records
        r.shape("alone", "app-1", role("greet", "serve", OLD, "py-1"))
        r.shape("shadow", "app-1", role("greet", "serve", OLD, "py-1"), role("greet", "shadow", NEW, "java-1"))
        r.shape("canary", "app-1", role("greet", "canary", NEW, "java-1"), role("greet", "serve", OLD, "py-1"))
        r.shape("inside", "app-2", role("greet", "serve", NEW, "app-2/greeter-1.1", binding="local"))
        r.decide(0, "by hand, deploying the app", 1, why="stage-0.yaml")
        r.quotes("alone", 4, 1, 1)
        r.decide(10, "approved", 2, proposal="p1", why="Compare the new one.")
        r.quotes("shadow", 6, 11, 2)
        r.decide(20, "approved", 3, proposal="p2", why="Let it answer some.")
        r.quotes("canary", 1, 21, 3)
        r.quotes("alone", 3, 22, 3)
        r.decide(30, "approved, needs the app redeployed", None, proposal="p3", why="Bring it inside.")
        r.decide(40, "redeployed for an approval", 1, proposal="p3", why="stage-4.yaml")
        r.quotes("inside", 5, 41, 1)

    def tearDown(self):
        self.tmp.cleanup()

    def test_a_run_is_cut_where_a_person_changed_the_routing(self):
        run = picture.read(self.records.write())

        self.assertEqual([4, 6, 4, 5], [p["requests"] for p in run["periods"]], "a quote counts once, not per line")
        self.assertEqual(19, run["requests"])
        self.assertEqual("Ann: step 0, set by hand, with the app deployed.", run["periods"][0]["decided"])
        self.assertEqual("Approved by Ann. The governor said: Bring it inside.", run["periods"][3]["decided"],
                         "a redeploy carries the words of the approval it carried out")

    def test_a_canary_is_one_period_with_the_share_each_answered(self):
        canary = picture.read(self.records.write())["periods"][2]

        self.assertEqual("Python 1.0 (a service) answers 75%; Java 1.1 (a service) answers 25%", picture.words(canary))
        self.assertEqual(2, canary["shapes"])

    def test_what_changed_is_said_in_words(self):
        periods = picture.read(self.records.write())["periods"]

        self.assertEqual(["Java 1.1 joins as a service. Its answer is only compared."],
                         picture.changed(periods[0], periods[1]))
        self.assertCountEqual(["Java 1.1 joins inside the app, and answers.", "Python 1.0, the service, is gone.",
                               "Java 1.1, the service, is gone.", "The app was rebuilt."],
                              picture.changed(periods[2], periods[3]))

    def test_a_request_that_finishes_after_a_change_belongs_to_the_routing_it_ran_on(self):
        self.records.quotes("alone", 2, 12, 1)

        periods = picture.read(self.records.write())["periods"]

        self.assertEqual([6, 6], [p["requests"] for p in periods[:2]])

    def test_what_answered_is_drawn_even_when_something_else_was_asked_for(self):
        self.records.shape("swapped", "app-1", role("greet", "serve", OLD, "py-1"),
                           role("greet", "shadow", "pkg:amorphic/greeter@1.0?lang=java", "java-1", realises=NEW))
        self.records.quotes("swapped", 2, 15, 2)

        shadow = picture.read(self.records.write())["periods"][1]

        java = [b for b in shadow["boxes"] if b["identity"] == "java-1"]
        self.assertEqual([2], [b["unexpected"] for b in java], "one box for what answered, with the surprises counted")
        self.assertIn("not the version asked for, 2 quotes", picture.words(shadow))

    def test_a_kept_copy_draws_the_same_page(self):
        records = self.records.write()
        kept = Path(self.tmp.name) / "kept.json"
        mine, again = Path(self.tmp.name) / "mine.html", Path(self.tmp.name) / "again.html"
        run = [sys.executable, str(SCRIPT), "--records", str(records)]
        subprocess.run(run + ["--keep", str(kept)], check=True, capture_output=True)
        subprocess.run(run + ["--out", str(mine)], check=True, capture_output=True)
        subprocess.run(run + ["--from", str(kept), "--out", str(again)], check=True, capture_output=True)

        self.assertEqual(mine.read_text().replace("This is your own run.", ""),
                         again.read_text().replace("This is a copy kept in kept.json.", ""))
        self.assertIn("<svg", mine.read_text())

    def test_the_kept_tour_still_reads(self):
        kept = SCRIPT.parent.parent / "pictures" / "tour-2026-12-20.json"
        run = json.loads(kept.read_text())

        self.assertEqual(32804, sum(p["requests"] for p in run["periods"]))
        self.assertIn("<svg", picture.page(run, "kept"))


if __name__ == "__main__":
    unittest.main()

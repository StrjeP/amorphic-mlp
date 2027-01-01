"""Tests for picture.py, on records made up here: a greeter moves from a service into the app."""
import html
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import picture

SCRIPT = Path(picture.__file__)
PLAN_OF_TOUR = "pkg:plan/account-value?hash=17a9f53f753d7fad33a234440b7f2cfecbf79737ff6dbfd49aebd8c54e258a67"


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

    def report(self, shape, second, calls, beside=None, plan=None):
        """A greeting card: one request, the calls it led to, and maybe a recipe run beside it with calls of its own."""
        self.n += 1
        at, root = f"2027-01-04T09:01:{second:02d}Z", f"r{self.n}"

        def call(envelope, cause, topology, made_by=None):
            self.lines.append({"call": {"envelope": envelope, "causedBy": [cause], "generation": 1,
                                        "topology": self.shapes[topology], "at": at, **({"plan": made_by} if made_by else {})}})
        call(root, f"caller-{self.n}", shape, plan)
        for k in range(calls):
            call(f"{root}.{k}", root, shape, plan)
        if beside:
            other, others_calls, others_plan = beside
            call(f"{root}.beside", root, other, others_plan)
            for k in range(others_calls):
                call(f"{root}.beside.{k}", f"{root}.beside", other, others_plan)

    def write(self):
        (self.folder / "topology.jsonl").write_text("".join(json.dumps(l) + "\n" for l in self.lines))
        (self.folder / "decisions.jsonl").write_text("".join(json.dumps(d) + "\n" for d in self.decisions))
        return self.folder


CARD = "pkg:outcome/card"
PLAN = "pkg:plan/card?hash=abc"
CATALOGUE = f"""changes:
  - entry: pkg:outcome/account-value@1.0
    recipe:
      steps:
        - name: names
        - name: greet
          each: names.names
        - name: sign
  - entry: pkg:outcome/account-value@1.1
    recipe:
      steps:
      - name: names
      - name: greet-all
    plan:
      address: {PLAN}
"""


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

    def by_name(self, period):
        return {b["identity"]: b["stops"] for b in period["boxes"]}

    def test_what_would_stop_is_what_used_its_answer(self):
        _, shadow, canary, inside = picture.read(self.records.write())["periods"]

        self.assertEqual({"py-1": {"quotes": [6, 6]}, "java-1": {"quotes": [0, 6]}}, self.by_name(shadow),
                         "an answer only compared stops nothing")
        self.assertEqual({"py-1": {"quotes": [3, 4]}, "java-1": {"quotes": [1, 4]}}, self.by_name(canary))
        self.assertEqual(["some quotes"], picture.gone(self.by_name(canary)["java-1"]))
        self.assertEqual(["nothing"], picture.gone(self.by_name(shadow)["java-1"]))
        self.assertEqual("If it went away, 25% of the quotes would stop.", picture.gone_words(self.by_name(canary)["java-1"]))
        self.assertIn("if gone, stops:", picture.svg(inside))

    def test_one_instance_answering_both_outcomes_stops_both(self):
        r = self.records
        r.lines.append({"topology": {"name": "account-value", "caller": {"identity": "app-2"},
                                     "roles": [role("greet", "serve", NEW, "app-2/greeter-1.1", binding="local")],
                                     "address": "pkg:topology/account-value?hash=card"}})
        r.shapes["card"] = "pkg:topology/account-value?hash=card"
        # The report runs after the last quote, so in the last period of quotes, while the greeter is inside the app.
        r.report("card", 0, 2)
        run = picture.read(r.write())

        self.assertEqual({"quotes": [5, 5], "reports": [1, 1]}, self.by_name(run["periods"][3])["app-2/greeter-1.1"])
        self.assertEqual({"quotes": [4, 4], "reports": [0, 0]}, self.by_name(run["periods"][0])["py-1"],
                         "no report ran while it answered")
        step = run["reports"]["periods"][0]["lanes"]["answered"]["steps"][0]
        self.assertEqual({"reports": [1, 1], "quotes": [0, 0]}, step["stops"],
                         "the quotes were all before the first report, so none ran in its period")
        self.assertEqual(["quotes", "reports"], picture.gone(self.by_name(run["periods"][3])["app-2/greeter-1.1"]))

    def test_a_run_is_cut_where_a_person_changed_the_routing(self):
        run = picture.read(self.records.write())

        self.assertEqual([4, 6, 4, 5], [p["requests"] for p in run["periods"]], "a quote counts once, not per line")
        self.assertEqual(19, run["requests"])
        self.assertEqual("Ann: step 0, set by hand, with the app deployed.", run["periods"][0]["decided"])
        self.assertEqual("Approved by Ann. The governor said: Bring it inside.", run["periods"][3]["decided"],
                         "a redeploy carries the words of the approval it carried out")

    def test_decisions_in_the_shared_shape_cut_the_run_the_same(self):
        before = picture.read(self.records.write())
        self.records.decisions = [{"schema": "pkg:schema/decision@1.0", "at": d["at"], "by": d["by"], "how": "made",
                                   "details": d} for d in self.records.decisions]

        self.assertEqual(before, picture.read(self.records.write()))

    def test_a_step_approved_in_advance_says_so_and_the_approval_itself_cuts_nothing(self):
        before = picture.read(self.records.write())
        self.records.decisions = [{"schema": "pkg:schema/decision@1.0", "at": d["at"], "by": d["by"], "how": "made",
                                   "details": d} for d in self.records.decisions]
        step = next(d["details"] for d in self.records.decisions if d["details"]["how"] == "approved")
        step["how"] = "as approved in advance"
        self.records.decisions.append({"schema": "pkg:schema/decision@1.0", "at": step["at"], "by": "Ann",
                                       "how": "in-advance", "kind": "take-over", "why": "Let it answer everyone.",
                                       "details": {"needs": "the rules", "held": True}})
        run = picture.read(self.records.write())

        self.assertEqual([p["requests"] for p in before["periods"]], [p["requests"] for p in run["periods"]])
        self.assertIn("Made by the system, as Ann approved in advance. The governor said: ",
                      " ".join(p["decided"] for p in run["periods"]))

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

    def test_an_instance_is_read_whichever_way_it_was_written(self):
        written_before = role("greet", "serve", NEW, "app-2/greeter-1.1", binding="local")
        written_now = dict(written_before, instance={"address": "pkg:instance/greeter-1.1?host=app-2", "realises": NEW})

        topology = {"roles": [written_before]}
        self.assertEqual("app-2/greeter-1.1", picture.boxes(topology)[0][0]["identity"])
        self.assertEqual("pkg:instance/greeter-1.1?host=app-2", picture.boxes({"roles": [written_now]})[0][0]["identity"])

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

    def cards(self):
        """Account reports for a greeting card: written by hand, one greet per name; then the planner's, greeting all."""
        r = self.records
        local = dict(binding="local")
        r.lines.append({"topology": {"name": "account-value", "caller": {"identity": "app-2", "realises": "pkg:amorphic/app@0.1",
                                                                          "host": None},
                                     "roles": [role("names", "serve", "pkg:amorphic/names@1.0?lang=java", "app-2/names", **local),
                                               role("greet", "serve", NEW, "app-2/greeter", **local),
                                               role("sign", "serve", "pkg:amorphic/sign@1.0?lang=java", "app-2/sign", **local)],
                                     "address": "pkg:topology/account-value?hash=hand"}})
        r.shapes["hand"] = "pkg:topology/account-value?hash=hand"
        r.lines.append({"topology": {"name": "account-value", "caller": {"identity": "app-2", "realises": "pkg:amorphic/app@0.1",
                                                                          "host": None},
                                     "roles": [role("names", "serve", "pkg:amorphic/names@1.0?lang=java", "app-2/names", **local),
                                               role("greet-all", "serve", "pkg:amorphic/greet-all@1.0?lang=java",
                                                    "app-2/greet-all", **local)],
                                     "address": "pkg:topology/account-value?hash=planned"}})
        r.shapes["planned"] = "pkg:topology/account-value?hash=planned"
        r.report("hand", 0, 4)
        r.report("hand", 1, 6)
        r.decisions.append({"at": "2027-01-04T09:01:10Z", "by": "Ann", "how": "approved", "change": "catalogue",
                            "proposal": "g1-shadow-new-recipe-account-value", "why": "Run it beside."})
        r.report("hand", 11, 8, beside=("planned", 2, PLAN))
        r.decisions.append({"at": "2027-01-04T09:01:20Z", "by": "Ann", "how": "approved", "change": "catalogue",
                            "proposal": "g1-publish-recipe-account-value", "why": "Publish it."})
        r.report("planned", 21, 2, plan=PLAN)
        (Path(self.tmp.name) / "catalogue.yaml").write_text(CATALOGUE)
        return picture.read(r.write())["reports"]

    def test_account_reports_are_cut_where_a_recipe_moved(self):
        reports = self.cards()

        self.assertEqual(4, reports["reports"], "a recipe run beside is not a report of its own")
        self.assertEqual(["answered"], list(reports["periods"][0]["lanes"]))
        self.assertEqual("Approved by Ann. The governor said: Publish it.", reports["periods"][2]["decided"])

    def test_each_recipe_is_drawn_as_its_steps_with_the_calls_a_report_took(self):
        hand, both, planned = self.cards()["periods"]

        self.assertEqual("The hand-written recipe answered 2 reports (names, greet (one call a holding), sign): "
                         "5 calls a report, from 4 to 6", picture.report_words(hand))
        self.assertEqual("2 calls a report", picture.per_report(both["lanes"]["beside"]))
        self.assertEqual(["names", "greet-all"], [step["step"] for step in planned["lanes"]["answered"]["steps"]])
        page = html.unescape(picture.report_page({"periods": [hand, both, planned]}))
        self.assertIn("The planner's recipe answers now.", page)
        self.assertIn("1 report in 10 seconds.", page)

    def test_the_kept_tour_still_reads(self):
        kept = SCRIPT.parent.parent / "pictures" / "tour-2026-12-20.json"
        run = json.loads(kept.read_text())

        self.assertEqual(32558, sum(p["requests"] for p in run["periods"]))
        self.assertTrue(all("stops" in b for p in run["periods"] for b in p["boxes"]), "it was kept with the question's answers")
        self.assertEqual([None, PLAN_OF_TOUR], [l["recipe"] for l in run["reports"]["periods"][1]["lanes"].values()])
        self.assertIn("<svg", picture.page(run, "kept"))


if __name__ == "__main__":
    unittest.main()

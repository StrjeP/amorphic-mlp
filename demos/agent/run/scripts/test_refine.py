"""uv run --no-project --with pyyaml --with jsonschema python -m unittest discover -s demos/agent/run/scripts -p 'test_*.py'

No model is called: the refiner's answers are made up. Everything is written to a copy of the demo's files.
"""
import contextlib
import io
import json
import os
import shutil
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import yaml

import record
import refine

REAL = record.ENV
BASE = (REAL / "prompts" / "policy@1.0.md").read_text()
GOOD = BASE.replace("The policy:", "A clause that sets a time limit decides a request that comes too late.\n\nThe policy:")


class Said:
    """A service that gives each answer in turn, and keeps what it was asked."""

    asked, answers = [], []

    def ask(self, request):
        Said.asked.append(request)
        prompt = Said.answers.pop(0)
        return json.dumps({"finding": "It names no clause\nfor a \"late\" return.", "note": "Says a limit decides.", "prompt": prompt}), None, {
            "input": 1, "output": 1, "thinking": 0}


class RefineTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.env = Path(folder.name) / "env"
        shutil.copytree(REAL, self.env, ignore=shutil.ignore_patterns(".run", "recordings-check", "refiner-*.jsonl"))
        # Whatever has been answered and proposed for real is left out, so that these tests always start from the same place.
        (self.env / "refinements.yaml").write_text("refinements:\n")
        for patch in (mock.patch.object(record, "ENV", self.env), mock.patch.dict(os.environ, {"GROQ_API_KEY": "none"}),
                      mock.patch.object(refine, "following", lambda step: "1.99")):
            patch.start()
            self.addCleanup(patch.stop)
        Said.asked, Said.answers = [], []

    def refine(self, *args, says=()):
        Said.answers = list(says)
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = refine.main(["policy", *args], {"groq": Said})
        return code, out.getvalue()

    def written(self):
        return yaml.safe_load((self.env / "refinements.yaml").read_text())["refinements"] or []

    def test_a_proposal_is_written_down_where_the_demo_and_the_recorder_find_it(self):
        code, _ = self.refine(says=[GOOD])
        self.assertEqual(0, code)
        self.assertEqual(GOOD, (self.env / "prompts" / "policy@1.99.md").read_text())
        made = self.written()[0]
        self.assertEqual("pkg:support/policy@1.99?model=gpt-oss-120b", made["version"])
        self.assertEqual("It names no clause for a \"late\" return.", made["finding"])
        declared = yaml.safe_load((self.env / "instances.yaml").read_text())["instances"][-1]
        self.assertEqual(made["version"], declared["realises"])
        self.assertEqual("pkg:instance/" + record.Instance("policy", "1.99", "openai/gpt-oss-120b", "medium").name, declared["address"])
        self.assertTrue((self.env / "recordings" / f"{made['recorded']}.jsonl").exists())

    def test_it_is_shown_some_of_the_mistakes_and_never_told_of_the_others(self):
        self.refine(says=[GOOD])
        made, sent = self.written()[0], json.loads(Said.asked[0]["messages"][1]["content"])
        self.assertEqual(refine.SHOWN, len(made["shown"]))
        self.assertGreaterEqual(len(made["held-back"]), len(made["shown"]))
        self.assertFalse(set(made["shown"]) & set(made["held-back"]))
        self.assertEqual(len(made["shown"]), len(sent["mistakes"]))
        self.assertIn(refine.KEEP, sent["prompt"])
        self.assertGreater(Said.asked[0]["max_completion_tokens"], record.MAX_TOKENS["groq"])

    def test_a_step_is_not_blamed_for_a_fact_it_was_sent_wrong(self):
        # In both, extract said that something was damaged, and nobody had said so: clause 7 was the right answer to that.
        self.refine(says=[GOOD])
        made = self.written()[0]
        self.assertFalse({"T-0303", "T-0319"} & {*made["shown"], *made["held-back"]})

    def test_what_a_held_version_lost_is_shown_first(self):
        _, out = self.refine("--after", "policy@1.1", "--dry-run")
        self.assertIn("Shown to the refiner: T-0643", out)
        self.assertIn('\\"lost\\": true', out)

    def test_the_same_question_is_asked_once(self):
        self.refine(says=[GOOD])
        code, out = self.refine()
        self.assertEqual((0, 1, 1), (code, len(Said.asked), len(self.written())))
        self.assertIn("answered this already", out)

    def test_a_dry_run_and_a_missing_key_send_and_write_nothing(self):
        before = {p: p.read_bytes() for p in self.env.rglob("*") if p.is_file()}
        self.refine("--dry-run")
        with mock.patch.dict(os.environ, {"GROQ_API_KEY": ""}):
            code, out = self.refine()
        self.assertEqual(1, code)
        self.assertIn("Nothing was sent", out)
        self.assertEqual([], Said.asked)
        self.assertEqual(before, {p: p.read_bytes() for p in self.env.rglob("*") if p.is_file()})

    def test_a_proposal_that_cannot_be_used_is_kept_as_an_answer_and_goes_no_further(self):
        for run, (prompt, why) in enumerate(((BASE, "changed nothing"), (GOOD.replace("{policy}", ""), "{policy} 0 times"),
                            (GOOD + "Take T-0201, for one.", "names 'T-0201'"), (GOOD + "An alder wool THROW can go back.", "Alder wool throw"),
                            (GOOD + "Think. " * 1000, "characters long")), 1):
            with self.subTest(why):
                code, out = self.refine("--run", str(run), says=[prompt])
                self.assertEqual(1, code)
                self.assertIn(why, out)
                self.assertEqual([], self.written())
                self.assertFalse((self.env / "prompts" / "policy@1.99.md").exists())

    def test_an_answer_cut_short_is_said_to_be_and_writes_nothing(self):
        with mock.patch.object(Said, "ask", lambda self, request: (None, "length", {"input": 1, "output": 1, "thinking": 1})):
            code, out = self.refine()
        self.assertEqual((1, []), (code, self.written()))
        self.assertIn("used all its room thinking", out)

    def test_the_score_tells_the_tickets_it_saw_from_those_it_did_not(self):
        # policy@1.2 is recorded, so take it as the refiner's.
        (self.env / "refinements.yaml").write_text("refinements:\n  - version: pkg:support/policy@1.2?model=gpt-oss-120b\n"
                                                   "    shown: [T-0201]\n    held-back: [T-0202, T-0207]\n")
        _, out = self.refine("--score", "policy@1.2")
        self.assertRegex(out, r"shown to the refiner +\d of +1 right, where 0 were")
        self.assertRegex(out, r"held back from it +\d of +2 right, where 0 were")


class FollowingTest(unittest.TestCase):

    def test_the_next_version_comes_after_the_code_too(self):
        with mock.patch.object(record, "CODE", {"policy@3.7"}):
            self.assertEqual("3.8", refine.following("policy"))


if __name__ == "__main__":
    unittest.main()

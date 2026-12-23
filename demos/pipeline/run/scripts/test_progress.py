"""python3 demos/pipeline/run/scripts/test_progress.py"""
import unittest

from progress import AT, HEAD, bar, story, view


def work(*states, tries=1):
    return {"state": states[-1], "tries": tries, "reached": [{"state": s, "at": "2027-03-03T09:00:00Z"} for s in states]}


def expected(state, w, since="2027-03-05T06:00:00Z", parts=()):
    return {"what": "The cake", "on": "2027-03-06", "state": state, "since": since, "work": w, "parts": list(parts)}


class ProgressTest(unittest.TestCase):

    def test_a_state_nobody_told_us_of_is_a_line_and_not_a_dot(self):
        self.assertEqual("●────●─────────────────●", bar(work("NEW", "STARTED", "COMPLETE")).strip())

    def test_each_dot_is_under_its_state(self):
        for name, at in zip(("new", "started", "running", "complete", "success"), AT):
            self.assertEqual(at, HEAD.index(name))

    def test_failed_ends_in_a_cross(self):
        self.assertTrue(bar(work("NEW", "STARTED", "COMPLETE", "FAILED")).endswith("✗"))

    def test_the_work_and_the_expectation_are_said_apart(self):
        lines = view({"day": "2027-03-05", "ours": [], "asked": [expected("in_danger", work("NEW", "STARTED", "RUNNING"))]})
        self.assertIn("●────●────────●", lines[-1])
        self.assertTrue(lines[-1].endswith("IN DANGER, due Sat 6 Mar"))

    def test_what_was_over_long_ago_is_counted_and_not_listed(self):
        old = expected("met", work("NEW", "COMPLETE", "SUCCESS"), since="2027-02-01T06:00:00Z")
        lines = view({"day": "2027-03-05", "ours": [], "asked": [old]})
        self.assertEqual("Left out: 1 that was over more than a week before.", lines[-1])

    def test_a_second_try_is_said(self):
        then = {"day": "2027-03-05", "state": "met", "said": "two tiers", "work": work("NEW", "COMPLETE", "SUCCESS", tries=2)}
        lines = story([{"what": "The cake", "on": "2027-03-06", "of": "the baker", "days": [then]}])
        self.assertTrue(lines[-2].endswith("met (try 2)"))
        self.assertEqual("two tiers", lines[-1].strip())


if __name__ == "__main__":
    unittest.main()

"""Tests for the page that shows how the pipelines rest on one another."""
import unittest

import network


def node(name, on=(), state="waiting", by=None):
    return {"name": name, "what": name.capitalize(), "cycle": "2027-03-05", "state": state,
            "giveUp": "2027-03-05T19:30:00Z", "needs": "PT2H" if on else None, "by": by, "on": list(on)}


def link(name, cycles=1, here=1, goes_on=None):
    return {"name": name, "what": name.capitalize(), "cycles": cycles, "here": here, "goesOn": goes_on}


class NetworkTest(unittest.TestCase):

    def test_each_is_drawn_under_what_it_rests_on(self):
        lines = network.view({"nodes": [
            node("shopping", state="met"),
            node("dinner", [link("shopping"), link("flowers", 0, 0, "with the candles")], by="2027-03-05T17:30:00Z"),
            node("accounts", [link("shopping", 31, 5)], "in_danger", "2027-03-24T18:00:00Z")]})
        self.assertRegex(lines[1], r"^Shopping +kept +Fri 5 Mar 19:30$")
        self.assertRegex(lines[2], r"^  Dinner +on track +Fri 5 Mar 19:30 +Fri 5 Mar 17:30 +here$")
        self.assertRegex(lines[3], r"^  Accounts +IN DANGER +Fri 5 Mar 19:30 +Wed 24 Mar 18:00 +5 of 31 nights here$")
        self.assertEqual("Dinner can go on without “Flowers”, with the candles.", lines[-1])

    def test_what_rests_on_several_is_drawn_once(self):
        lines = network.view({"nodes": [node("shopping"), node("oven"), node("dinner", [link("shopping"), link("oven", here=0)])]})
        self.assertEqual(1, sum("Dinner" in l for l in lines))
        self.assertRegex(lines[3], r"^  Dinner .*here, not here$")


if __name__ == "__main__":
    unittest.main()

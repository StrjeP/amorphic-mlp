"""Tests for the page that shows how the pipelines rest on one another."""
import unittest

import network


def node(name, on=(), state="waiting", by=None, danger=None):
    return {"name": name, "what": name.capitalize(), "cycle": "2027-03-05", "state": state,
            "giveUp": "2027-03-05T19:30:00Z", "needs": "PT2H" if on else None, "by": by, "danger": danger, "on": list(on)}


def link(name, cycles=1, here=1, goes_on=None, late=0, until=None):
    return {"name": name, "what": name.capitalize(), "cycles": cycles, "here": here, "late": late,
            "until": until, "goesOn": goes_on}


class NetworkTest(unittest.TestCase):

    def test_each_is_drawn_under_what_it_rests_on(self):
        lines = network.view({"causes": [], "nodes": [
            node("shopping", state="met"),
            node("dinner", [link("shopping"), link("flowers", 0, 0, "with the candles")], by="2027-03-05T17:30:00Z"),
            node("accounts", [link("shopping", 31, 5)], "in_danger", "2027-03-24T18:00:00Z")]})
        self.assertRegex(lines[1], r"^Shopping +kept +Fri 5 Mar 19:30$")
        self.assertRegex(lines[2], r"^  Dinner +on track +Fri 5 Mar 19:30 +Fri 5 Mar 17:30 +here$")
        self.assertRegex(lines[3], r"^  Accounts +IN DANGER +Fri 5 Mar 19:30 +Wed 24 Mar 18:00 +5 of 31 nights here$")
        self.assertEqual("Dinner can go on without “Flowers”, with the candles.", lines[-1])

    def test_one_delay_means_something_else_to_each(self):
        friday = "2027-03-05T18:00:00Z"
        lines = network.view({"causes": ["The van is late. It says that it will come by six."], "nodes": [
            node("shopping", state="chasing"),
            node("dinner", [link("shopping", here=0, late=1, until=friday)], "in_danger", "2027-03-05T17:30:00Z", "the van"),
            node("accounts", [link("shopping", 31, 4, late=1, until=friday)], by="2027-03-24T18:00:00Z"),
            node("picnic", [link("shopping", 31, 4, late=1)], "breached", "2027-03-04T18:00:00Z")]})
        self.assertRegex(lines[2], r"IN DANGER .* late until Fri 5 Mar 18:00$")
        self.assertRegex(lines[3], r"on track .* 4 of 31 nights here, 1 late until Fri 5 Mar 18:00$")
        self.assertRegex(lines[4], r"1 late and nobody can say until when$")
        self.assertEqual(["", "It starts here: The van is late. It says that it will come by six.",
                          "  Dinner: can't wait for it past Fri 5 Mar 17:30.",
                          "  Accounts: can wait for it until Wed 24 Mar 18:00."], lines[5:])

    def test_what_rests_on_several_is_drawn_once(self):
        lines = network.view({"causes": [], "nodes": [node("shopping"), node("oven"), node("dinner", [link("shopping"), link("oven", here=0)])]})
        self.assertEqual(1, sum("Dinner" in l for l in lines))
        self.assertRegex(lines[3], r"^  Dinner .*here, not here$")


if __name__ == "__main__":
    unittest.main()

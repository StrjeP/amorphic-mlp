"""Tests for the page that draws how the pipelines rest on one another, morning by morning: a dinner, and its van."""
import re
import unittest
import xml.dom.minidom

import network_picture as picture

VAN = "The van is late. It says that it will come by six."
SIX = "2027-03-05T18:00:00Z"


def link(name, late=0, until=None, cycles=1, here=1, goes_on=None):
    return {"name": name, "what": name.capitalize(), "cycles": cycles, "here": here, "late": late, "until": until, "goesOn": goes_on}


def node(name, on=(), state="waiting"):
    return {"name": name, "what": name.capitalize(), "cycle": "2027-03-05", "state": state, "giveUp": "2027-03-05T19:30:00Z",
            "needs": None, "by": "2027-03-05T17:30:00Z" if on else None, "danger": None, "on": list(on)}


def morning(day, dinner="waiting", late=False):
    held = dict(late=1, until=SIX, here=0) if late else {}
    return {"day": day, "night": "2027-03-01", "month": "2027-03", "causes": [VAN] if late else [], "nodes": [
        node("shopping", state="chasing" if late else "met"),
        node("dinner", [link("shopping", **held), link("flowers", cycles=0, here=0, goes_on="with candles")], dinner),
        node("accounts", [link("shopping", **{**held, "cycles": 31, "here": 4})])]}


CALM, LATE, AGAIN, OVER, AFTER = (morning("2027-03-01"), morning("2027-03-02", "in_danger", True),
                                  morning("2027-03-03", "in_danger", True), morning("2027-03-04"), morning("2027-03-05"))


class PictureTest(unittest.TestCase):

    def test_the_latest_trouble_is_drawn_from_the_morning_before_until_it_is_over(self):
        self.assertEqual([CALM, LATE, AGAIN, OVER], picture.latest_trouble([CALM, CALM, LATE, AGAIN, OVER, AFTER])[-4:])
        self.assertEqual([OVER, LATE], picture.latest_trouble([LATE, OVER, LATE]))
        self.assertEqual([AFTER], picture.latest_trouble([CALM, AFTER]))

    def test_a_morning_like_the_one_before_is_named_and_not_drawn_again(self):
        self.assertEqual([(CALM, []), (LATE, ["2027-03-03"]), (OVER, ["2027-03-05"])],
                         picture.together([CALM, LATE, AGAIN, OVER, AFTER]))
        page = picture.page([CALM, LATE, AGAIN, OVER])
        self.assertEqual(3, page.count("<section>"))
        self.assertIn("The same on Wednesday 3 March.", page)

    def test_what_is_late_reaches_one_and_stops_before_the_other(self):
        drawn = picture.svg(LATE)
        self.assertEqual((1, 1), (drawn.count('class="passed"'), drawn.count('class="stopped"')))
        self.assertIn("can&#x27;t wait past Fri 5 Mar 17:30", drawn)
        self.assertIn("can wait until Fri 5 Mar 17:30", drawn)
        self.assertEqual(2, picture.svg(CALM).count('class="ok"'))

    def test_each_is_drawn_after_what_it_rests_on(self):
        at, most = picture.places(LATE["nodes"])
        self.assertEqual(2, most)
        self.assertLess(at["shopping"][0], at["dinner"][0])
        self.assertEqual(at["dinner"][0], at["accounts"][0])

    def test_what_changed_is_said(self):
        self.assertEqual([f"It starts here: {VAN}", "Shopping: LATE, where it was met.", "Dinner: IN DANGER, where it was on track."],
                         picture.changed(CALM, LATE))
        self.assertIn("What was late is here now.", picture.changed(LATE, OVER))

    def test_the_drawings_are_well_formed_and_names_are_escaped(self):
        odd = morning("2027-03-02", "breached", True)
        odd["nodes"][0]["what"] = "Fish & <chips>"
        for drawn in re.findall(r"<svg.*?</svg>", picture.page([CALM, odd], True), re.S):
            xml.dom.minidom.parseString(drawn)


if __name__ == "__main__":
    unittest.main()

"""settle.sh, with a made-up inventory: what it does for each thing the inventory may say."""

import json
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("settle.sh")
VERSION = "pkg:kitchen/bake@1.1"
WHERE = "http://oven:8080"

# Everything ./demo gives settle.sh. Each call of curl returns the next answer, and the last one again after that.
STUBS = r"""
set -euo pipefail
APP_URL=http://app SETTLE_EVERY=0 SETTLE_SILENCES=3
app_running() { [[ "$APP" == up ]]; }
deployed_version() { echo "pkg:kitchen/bake@1.1"; }
service_url() { echo "http://oven:8080"; }
curl() {
  local n; n=$(($(cat "$DIR/asked") + 1)); echo "$n" > "$DIR/asked"
  [[ -f "$DIR/$n" ]] || n="$(cat "$DIR/last")"
  cat "$DIR/$n"
}
tell_inventory() { [[ "$TOLD" == yes ]] || return 1; echo "TOLD $1 $2 $3"; }
start_again() { echo "STARTED AGAIN $1"; }
wait_for_answer() { echo "WAITED WITHOUT IT $1"; }
die() { echo "DIED $*"; exit 1; }
source "$SCRIPT"
settle oven
echo SETTLED
"""


def says(state, *actions, why="it didn't answer", answers=False):
    other = {"version": "pkg:kitchen/bake@1.0", "where": WHERE, "state": "CONFIRMED", "actions": [], "answers": True}
    mine = {"version": VERSION, "where": WHERE, "state": state, "why": why, "actions": list(actions), "answers": answers}
    return json.dumps({"standings": [other, mine]})


THERE = says("CONFIRMED", answers=True)


class SettleTest(unittest.TestCase):

    def settle(self, *answers, app="up", told="yes"):
        with tempfile.TemporaryDirectory() as folder:
            for i, answer in enumerate(answers, 1):
                Path(folder, str(i)).write_text(answer)
            Path(folder, "last").write_text(str(len(answers)))
            Path(folder, "asked").write_text("0")
            run = subprocess.run(["bash", "-c", STUBS], capture_output=True, text=True, timeout=30,
                                 env={"PATH": __import__("os").environ["PATH"], "DIR": folder, "APP": app, "TOLD": told,
                                      "SCRIPT": str(SCRIPT)})
        return run.returncode, run.stdout.splitlines()

    def test_it_waits_until_the_version_answers_as_itself(self):
        self.assertEqual((0, ["SETTLED"]), self.settle(says("EXPECTED"), says("CONFIRMED"), THERE))

    def test_one_that_fails_is_started_again_and_the_inventory_is_told_first(self):
        code, said = self.settle(says("FAILED", "try-again", "tell-owners"), says("EXPECTED"), THERE)
        self.assertEqual(0, code)
        self.assertIn("Starting it again", said[0])
        self.assertEqual([f"TOLD starting oven {VERSION}", "STARTED AGAIN oven", "SETTLED"], said[1:])

    def test_a_try_the_inventory_couldnt_be_told_of_is_the_last(self):
        code, said = self.settle(says("FAILED", "try-again"), told="no")
        self.assertEqual(0, code)
        self.assertEqual(["STARTED AGAIN oven", "WAITED WITHOUT IT oven", "SETTLED"], said[1:])

    def test_when_no_try_is_left_it_stops_and_says_why(self):
        code, said = self.settle(says("FAILED", "tell-owners", "fall-back", "hand-to-person", why="tried again twice"))
        self.assertEqual(1, code)
        self.assertEqual(1, len(said))
        self.assertTrue(said[0].startswith("DIED oven: tried again twice. Its template allows no more tries"), said)

    def test_a_long_wait_is_mentioned_once(self):
        late = says("EXPECTED", "tell-owners")
        code, said = self.settle(late, late, late, THERE)
        self.assertEqual(0, code)
        self.assertEqual(2, len(said))
        self.assertIn("Still waiting", said[0])

    def test_without_an_inventory_to_ask_it_waits_as_it_used_to(self):
        self.assertEqual((0, ["WAITED WITHOUT IT oven", "SETTLED"]), self.settle(THERE, app="down"))
        self.assertEqual((0, ["WAITED WITHOUT IT oven", "SETTLED"]), self.settle("", '{"error":"closed"}', "", ""))


if __name__ == "__main__":
    unittest.main()

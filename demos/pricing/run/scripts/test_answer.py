"""What ./demo answer makes of a person's answer. Run: python3 -m unittest discover -s scripts -p 'test_*.py'"""
import json
import pathlib
import subprocess
import unittest

RUN = pathlib.Path(__file__).parent.parent


class Answer(unittest.TestCase):
    def test_the_case_it_adds_makes_the_file_that_a_step_brought_up_by_hand_uses(self):
        """Either way into step 1b, version 1.1 has the same test cases."""
        made = subprocess.run(
            ["jq", "--arg", "amount", "732.98", "--arg", "from", "GBP", "--arg", "to", "USD", "--arg", "right", "916.22",
             "-f", RUN / "scripts/add-case.jq", RUN / "cases/pricing-calc-1.0.json"],
            check=True, capture_output=True, text=True).stdout
        self.assertEqual(json.loads((RUN / "cases/pricing-calc-1.1.json").read_text()), json.loads(made))


if __name__ == "__main__":
    unittest.main()

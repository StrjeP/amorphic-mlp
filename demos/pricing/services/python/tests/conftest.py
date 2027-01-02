from pathlib import Path

import pytest

# The newest version's: the system sends the same cases to what is running.
CASES = Path(__file__).resolve().parents[3] / "run" / "cases" / "pricing-calc-1.1.json"


@pytest.fixture(scope="session")
def cases_path() -> Path:
    return CASES

# /// script
# requires-python = ">=3.12"
# dependencies = ["google-genai>=3.9,<4"]
# ///
"""Slice 0 of the forced change demo: can an AI write a code change once, for one service, and have it patch another?

    uv run demos/forced-change/run/slice0/ask.py check                 # no AI: the services as they are
    uv run demos/forced-change/run/slice0/ask.py rewrite --dry-run     # shows what would be sent, sends nothing
    uv run demos/forced-change/run/slice0/ask.py rewrite               # the AI writes a rewrite; it is proved and used
    uv run demos/forced-change/run/slice0/ask.py direct                # without reuse: the AI changes each service

The rewrite is asked for with the release notes and checkout's code, and nothing else: not the library's source, not
returns, not any recorded case. Every answer is written to recordings/ with its tokens, and an answer already recorded
for the same request is never asked for again.

The model is Google's Gemini, and the key is read from GEMINI_API_KEY. Use a project without billing for the free tier:
only this invented code is sent, though people at Google may read what the free tier is sent. A rewrite written in Java
is a program: it is shown to you, and runs
only if you say so. Whatever the AI wrote, and the code it changed, runs with no network and can write only here.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
from datetime import UTC, datetime
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
OUT = HERE / "harness" / "build" / "slice0"
LIB = HERE / "harness" / "build" / "install" / "slice0-harness" / "lib"
SERVICES = {"checkout": "checkout.Checkout", "returns": "returns.Returns"}
FIRST = "checkout"  # the only service the rewrite's author sees
ATTEMPTS = 3
MODEL = "gemini-3.8-flash"
MAX_TOKENS = 16000  # thinking and answer together

SYSTEM = """You change Java code for an upgrade of a library. The program must behave as it did before the upgrade, \
apart from what the release notes say the upgrade changes on purpose."""

REWRITE_TASK = """A library we use must be upgraded, in this service and in other services you will not see. Write an \
OpenRewrite (8.x) rewrite that makes the code change the upgrade needs, for any code that uses the library.

Use the first of these that can do the job correctly:
- "yaml": a declarative recipe made of existing OpenRewrite recipes, with "type: specs.openrewrite.org/v1beta/recipe", \
a "name:" and a "recipeList:". Only rewrite-core, rewrite-java and rewrite-yaml are available.
- "java": one public class with a no-argument constructor that extends org.openrewrite.Recipe, with no package. The new \
library jar is on the runtime classpath, for JavaParser.fromJavaVersion().classpath("tidy-dates").

Also give examples that prove it: complete Java source files that compile against the old library, each with "after" \
(what the rewrite must make of it, exactly) or with "after" null where the rewrite must leave it alone. Give at least \
one of each.

Release notes:
{notes}

The first service's code:
{code}
"""

DIRECT_TASK = """A library we use must be upgraded. Change this service's code for the upgrade, and return the whole \
file.

Release notes:
{notes}

The code:
{code}
"""


def record_of(**fields):
    return {"type": "object", "properties": fields, "required": list(fields), "additionalProperties": False}


REWRITE_ANSWER = record_of(
    kind={"type": "string", "enum": ["yaml", "java"]},
    rewrite={"type": "string"},
    examples={"type": "array", "items": record_of(before={"type": "string"}, after={"type": ["string", "null"]})},
    note={"type": "string"})
DIRECT_ANSWER = record_of(source={"type": "string"}, note={"type": "string"})


def gemini(model, system, asked, schema):
    if not (os.environ.get("GEMINI_API_KEY") or os.environ.get("GOOGLE_API_KEY")):
        sys.exit("GEMINI_API_KEY isn't set in this shell, so nothing was sent. Set it in a terminal and run this again "
                 "there.")
    from google import genai
    client = genai.Client()  # held in a name: a client thrown away is closed under its own request
    got = client.interactions.create(
        model=model, system_instruction=system, input=asked, store=False,
        generation_config={"max_output_tokens": MAX_TOKENS},
        response_format={"type": "text", "mime_type": "application/json", "schema": schema})
    if got.status != "completed":
        sys.exit(f"The answer ended early: {got.status}")
    used = got.usage
    return got.output_text, {"input": used.total_input_tokens or 0,
                             "output": (used.total_output_tokens or 0) + (used.total_thought_tokens or 0)}, model


class Author:
    """The AI, or what it already said."""

    def __init__(self, model: str, recordings: Path, task: str):
        self.model = model
        self.path = recordings / f"{task}-{model.replace('/', '-')}.jsonl"
        self.tokens = {"input": 0, "output": 0}
        self.calls = 0

    def ask(self, asked: str, schema: dict) -> dict:
        key = hashlib.sha256(json.dumps([SYSTEM, asked, schema, self.model]).encode()).hexdigest()[:12]
        held = [json.loads(line) for line in self.path.read_text().splitlines()] if self.path.exists() else []
        row = next((row for row in held if row["request"] == key), None)
        if row is None:
            print(f"  asking {self.model}...", flush=True)
            started = time.monotonic()
            text, tokens, answered = gemini(self.model, SYSTEM, asked, schema)
            row = {"request": key, "model": answered, "answer": json.loads(text), "tokens": tokens,
                   "ms": round((time.monotonic() - started) * 1000),
                   "at": datetime.now(UTC).isoformat(timespec="seconds")}
            self.path.parent.mkdir(parents=True, exist_ok=True)
            with self.path.open("a") as file:
                file.write(json.dumps(row, ensure_ascii=False) + "\n")
        else:
            print("  (recorded)")
        self.calls += 1
        for part in self.tokens:
            self.tokens[part] += row["tokens"][part]
        return row["answer"]

    def spent(self) -> str:
        return (f"{self.tokens['input'] + self.tokens['output']} tokens in {self.calls} call(s) "
                f"({self.tokens['input']} sent, {self.tokens['output']} written)")


def java_tool(name: str) -> str:
    home = os.environ.get("JAVA_HOME")
    return str(Path(home, "bin", name)) if home else name


def run(command: list, shut_in: bool = False) -> tuple[bool, str]:
    if shut_in and shutil.which("sandbox-exec"):
        places = " ".join(f'(subpath "{Path(p).resolve()}")' for p in (OUT, tempfile.gettempdir()))
        rules = f'(version 1)(allow default)(deny network*)(deny file-write*)(allow file-write* {places} (subpath "/dev"))'
        command = ["sandbox-exec", "-p", rules, *command]
    try:
        done = subprocess.run(command, capture_output=True, text=True, timeout=300)
    except subprocess.TimeoutExpired:
        return False, "Stopped after five minutes"
    return done.returncode == 0, (done.stdout + done.stderr).strip()


def must(command: list) -> None:
    ok, said = run(command)
    if not ok:
        sys.exit(said)


def build() -> dict:
    """The runner and both versions of the library."""
    must([str(ROOT / "gradlew"), "-q", "-p", str(HERE / "harness"), "installDist"])
    shutil.rmtree(OUT, ignore_errors=True)
    jars = {}
    for version in ("1.4", "1.5"):
        classes = OUT / f"classes-{version}"
        must([java_tool("javac"), "--release", "21", "-d", str(classes),
              *map(str, sorted((HERE / "tidy-dates" / version).rglob("*.java")))])
        jars[version] = OUT / f"tidy-dates-{version}.jar"
        must([java_tool("jar"), "--create", "--file", str(jars[version]), "-C", str(classes), "."])
    return jars


def harness(jars: dict, *args) -> tuple[bool, str]:
    classpath = f"{LIB}/*{os.pathsep}{jars['1.5']}"
    return run([java_tool("java"), "-cp", classpath, "slice0.Rewrite", *map(str, args)], shut_in=True)


def check(jars: dict, service: str, sources: Path, version: str, cases: str = "cases.tsv") -> tuple[bool, str]:
    """Compiles a service's code against one version of the library and sends it recorded requests."""
    classes = OUT / f"{service}-{version}-{cases}"
    ok, said = run([java_tool("javac"), "-proc:none", "--release", "21", "-cp", str(jars[version]), "-d", str(classes),
                    str(HERE / "Cases.java"), *map(str, sorted(sources.rglob("*.java")))], shut_in=True)
    if not ok:
        return False, "does not compile:\n" + said
    return run([java_tool("java"), "-cp", f"{classes}{os.pathsep}{jars[version]}", "Cases", SERVICES[service],
                str(HERE / "services" / service / cases)], shut_in=True)


def source_of(service: str) -> Path:
    return HERE / "services" / service / "src"


def code_of(service: str) -> str:
    return "\n".join(path.read_text() for path in sorted(source_of(service).rglob("*.java")))


def report(jars: dict, service: str, patched: Path) -> None:
    ok, said = check(jars, service, patched, "1.5")
    print(f"\n{service}, patched, recorded cases: {said}")
    if ok and (HERE / "services" / service / "live.tsv").exists():
        ok, said = check(jars, service, patched, "1.5", "live.tsv")
        print(f"{service}, patched, the live request: {said}")
        print("  CAUGHT: the recorded cases passed and a live request did not." if not ok
              else "  Nothing to catch: the patched service read the live date as the old one did.")


def approved(path: Path, yes: bool) -> None:
    print(f"\nThe rewrite is a Java program. Read it before it runs: {path}\n\n{path.read_text()}")
    if not yes and input("Run it? [y/N] ").strip().lower() != "y":
        sys.exit("Not run.")


def write_rewrite(folder: Path, answer: dict) -> Path:
    shutil.rmtree(folder, ignore_errors=True)
    folder.mkdir(parents=True)
    if answer["kind"] == "yaml":
        path = folder / "rewrite.yml"
    else:
        words = answer["rewrite"].split("class ", 1)
        name = words[1].split()[0].split("<")[0].strip("{") if len(words) > 1 else "Rewrite"
        path = folder / f"{name if name.isidentifier() else 'Rewrite'}.java"
    path.write_text(answer["rewrite"])
    for number, example in enumerate(answer["examples"], 1):
        case = folder / "examples" / str(number)
        case.mkdir(parents=True)
        (case / "before.java").write_text(example["before"])
        if example["after"] is not None:
            (case / "after.java").write_text(example["after"])
    return path


def rewrite(args, jars: dict) -> None:
    author = Author(args.model, args.recordings, "rewrite")
    asked = REWRITE_TASK.format(notes=(HERE / "release-notes.md").read_text(), code=code_of(FIRST))
    if args.dry_run:
        print(SYSTEM + "\n\n" + asked)
        return
    fault = ""
    for attempt in range(1, ATTEMPTS + 1):
        print(f"\nThe rewrite, attempt {attempt}:")
        answer = author.ask(asked + fault, REWRITE_ANSWER)
        path = write_rewrite(OUT / "rewrite", answer)
        print(f"  {answer['kind']}, {len(answer['examples'])} examples: {path}")
        print(f"  the author's note: {answer['note']}")
        if answer["kind"] == "java":
            approved(path, args.yes)
        ok, said = harness(jars, "prove", path, jars["1.4"], jars["1.5"], path.parent / "examples")
        print("  " + said.replace("\n", "\n  "))
        if ok:
            patched = OUT / "patched" / FIRST
            ok, said = harness(jars, "apply", path, jars["1.4"], source_of(FIRST), patched)
            if ok:
                ok, said = check(jars, FIRST, patched, "1.5")
            if not ok:
                print("  " + said.replace("\n", "\n  "))
        if ok:
            break
        fault = (f"\nAttempt {attempt}. Your last rewrite was:\n{answer['rewrite']}\n\nIts examples were:\n"
                 f"{json.dumps(answer['examples'])}\n\nIt was refused:\n{said[:4000]}\n")
    else:
        sys.exit(f"\nNo rewrite passed in {ATTEMPTS} attempts. Spent: {author.spent()}")
    for service in SERVICES:
        patched = OUT / "patched" / service
        ok, said = harness(jars, "apply", path, jars["1.4"], source_of(service), patched)
        print(f"\n{service}: rewrite applied with no AI. {said}")
        if ok:
            report(jars, service, patched)
    print(f"\nWith reuse, both services: {author.spent()}")


def direct(args, jars: dict) -> None:
    author = Author(args.model, args.recordings, "direct")
    notes = (HERE / "release-notes.md").read_text()
    for service in SERVICES:
        asked = DIRECT_TASK.format(notes=notes, code=code_of(service))
        if args.dry_run:
            print(SYSTEM + "\n\n" + asked)
            continue
        print(f"\n{service}:")
        answer = author.ask(asked, DIRECT_ANSWER)
        print(f"  the author's note: {answer['note']}")
        patched = OUT / "direct" / service
        package, name = SERVICES[service].split(".")
        (patched / package).mkdir(parents=True, exist_ok=True)
        (patched / package / f"{name}.java").write_text(answer["source"])
        report(jars, service, patched)
    if not args.dry_run:
        print(f"\nWithout reuse, both services: {author.spent()}")


def main() -> None:
    options = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    options.add_argument("task", choices=("check", "rewrite", "direct"))
    options.add_argument("--model", default=MODEL)
    options.add_argument("--recordings", type=Path, default=HERE / "recordings")
    options.add_argument("--dry-run", action="store_true", help="show what would be sent, and send nothing")
    options.add_argument("--yes", action="store_true", help="run a Java rewrite without asking")
    args = options.parse_args()
    if args.dry_run and args.task != "check":
        (rewrite if args.task == "rewrite" else direct)(args, {})
        return
    jars = build()
    if args.task == "check":
        for service in SERVICES:
            print(f"{service}, as it is, on tidy-dates 1.4: {check(jars, service, source_of(service), '1.4')[1]}")
        print(f"returns, as it is, the live request: {check(jars, 'returns', source_of('returns'), '1.4', 'live.tsv')[1]}")
    else:
        (rewrite if args.task == "rewrite" else direct)(args, jars)


if __name__ == "__main__":
    main()

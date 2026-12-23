# /// script
# requires-python = ">=3.12"
# dependencies = ["google-genai>=3.9,<4"]
# ///
"""Asks the AI, once, for the next version of the rewrite, and records its answer. The demo itself never calls a model.

    uv run demos/forced-change/run/scripts/record.py --dry-run     # shows what would be sent, sends nothing
    uv run demos/forced-change/run/scripts/record.py               # asks, proves the answer, and keeps it

It is sent the release notes, the last version of the rewrite with its examples, and what was caught: one date, how the
old library read it and how the rewritten code does. It isn't sent the code of any service, or told how to put it right.
An answer is kept only if it is settings and not a program, its examples hold, and every service still gives the right
answer, the caught request included. A refusal goes back to the AI, three times at most, and every try's tokens count.

The key is read from GEMINI_API_KEY (slice0/ask.py says more about it). Answers are kept in slice0/recordings/ too, and
one already recorded for the same request is never asked for again.
"""
import argparse
import json
import subprocess
import sys
from datetime import UTC, datetime
from pathlib import Path

ENV = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ENV / "slice0"))
import ask  # noqa: E402  the same author, runner and checks as slice 0

LAST, NEXT = "1.0", "1.1"
RECORDINGS = ENV / "recordings"
CAUGHT_IN = "returns"  # whose live request showed it: the first line of live.tsv
PROBE = """import tidy.Dates;
public class Probe {
    public static void main(String[] a) { System.out.print(Dates.%s(a[0])); }
}
"""

TASK = """You wrote an OpenRewrite (8.x) rewrite that makes the code change a library upgrade needs, for any code that \
uses the library. It was used on several services. In one of them it was caught giving a wrong answer. Write the next \
version, which makes the same change without the fault, for any code that uses the library.

It must be "yaml": a declarative recipe made of existing OpenRewrite recipes, with "type: \
specs.openrewrite.org/v1beta/recipe", a "name:" and a "recipeList:". Only rewrite-core, rewrite-java and rewrite-yaml \
are available. A rewrite that is a program is refused.

Notes on the tool, where its documentation is thin:
- org.openrewrite.java.ChangeMethodName (methodPattern, newMethodName) renames a method, in calls and in method \
references.
- org.openrewrite.java.AddLiteralMethodArgument (methodPattern, argumentIndex, literal, primitiveType) adds a literal.
- org.openrewrite.java.InlineMethodCalls (methodPattern, replacement, imports) replaces a whole call with an expression. \
The libraries here are compiled without parameter names, so in the replacement the call's arguments are named arg0, arg1 \
and so on. An import of a type that only the new library has is not added, so write types in the replacement with their \
package. An import that nothing uses any more is removed.

Also give examples that prove it: complete Java source files that compile against the old library, each with "after" \
(what the rewrite must make of it, exactly) or with "after" null where the rewrite must leave it alone. Keep the old \
examples that are still right, and put right those that are not.

Release notes:
{notes}

The last version of the rewrite:
{rewrite}

Its examples:
{examples}

What was caught:
A service was sent the date "{date}". With the old library, Dates.parse("{date}") gave {was}. In the rewritten code, \
Dates.read("{date}") gives {now}. The old answer is the right one.
"""


def probe(jars: dict, version: str, method: str, date: str) -> str:
    """What a version of the library makes of a date, worked out by asking it."""
    folder = ask.OUT / f"probe-{version}"
    folder.mkdir(parents=True, exist_ok=True)
    source = folder / "Probe.java"
    source.write_text(PROBE % method)
    ask.must([ask.java_tool("javac"), "-d", str(folder), "-cp", str(jars[version]), str(source)])
    return subprocess.run([ask.java_tool("java"), "-cp", f"{folder}:{jars[version]}", "Probe", date],
                          capture_output=True, text=True, check=True).stdout


def faults(jars: dict, path: Path) -> str:
    """Why this answer can't be kept; empty if it can. The same proof as the app's, then every service's own answers."""
    ok, said = ask.harness(jars, "prove", path, jars["1.4"], jars["1.5"], path.parent / "examples")
    if not ok:
        return said
    for service, type_ in {"checkout": "checkout.Checkout", "delivery": "delivery.Delivery",
                           "gift-cards": "giftcards.GiftCards", "returns": "returns.Returns"}.items():
        patched = ask.OUT / "patched-next" / service
        ok, said = ask.harness(jars, "apply", path, jars["1.4"], ENV / "services" / service / "src", patched)
        if not ok:
            return said
        sent = [ENV / "services" / service / "cases.tsv", *sorted((ENV / "requests").glob(f"*/{service}.tsv"))]
        classes = ask.OUT / f"classes-next-{service}"
        ok, said = ask.run([ask.java_tool("javac"), "-proc:none", "--release", "21", "-cp", str(jars["1.5"]),
                            "-d", str(classes), str(ask.HERE / "Cases.java"),
                            *map(str, sorted(patched.rglob("*.java")))], shut_in=True)
        if not ok:
            # The author never sees a service's code, so it is told what failed and not shown where.
            return "The rewritten code of a service you have not seen does not compile:\n" + "\n".join(
                line.split("error:", 1)[1].strip() for line in said.splitlines() if "error:" in line)
        for file in sent:
            ok, said = ask.run([ask.java_tool("java"), "-cp", f"{classes}:{jars['1.5']}", "Cases", type_, str(file)],
                               shut_in=True)
            if not ok:
                print(f"  {service}, {file.parent.name}: {said[:600]}")
                return "The rewritten code compiles, and a service you have not seen still gives a wrong answer: it " \
                       "reads a date otherwise than the old library did."
        print(f"  {service}: every recorded case and request answered right")
    return ""


def main() -> None:
    options = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    options.add_argument("--model", default=ask.MODEL)
    options.add_argument("--dry-run", action="store_true", help="show what would be sent, and send nothing")
    options.add_argument("--recordings", type=Path, default=ask.HERE / "recordings", help=argparse.SUPPRESS)
    options.add_argument("--into", type=Path, default=RECORDINGS, help=argparse.SUPPRESS)
    args = options.parse_args()

    kept = args.into / f"tidy-dates-rewrite-{NEXT}.json"
    if kept.exists():
        sys.exit(f"Rewrite {NEXT} is already recorded: {kept}")
    last = json.loads((RECORDINGS / f"tidy-dates-rewrite-{LAST}.json").read_text())
    jars = ask.build()
    date = (ask.HERE / "services" / CAUGHT_IN / "live.tsv").read_text().split("\t")[0]
    asked = TASK.format(notes=(ask.HERE / "release-notes.md").read_text(), rewrite=last["rewrite"],
                        examples=json.dumps(last["examples"], indent=1), date=date,
                        was=probe(jars, "1.4", "parse", date), now=probe(jars, "1.5", "read", date))
    if args.dry_run:
        print(ask.SYSTEM + "\n\n" + asked)
        return

    author = ask.Author(args.model, args.recordings, "improve")
    fault = ""
    for attempt in range(1, ask.ATTEMPTS + 1):
        print(f"\nRewrite {NEXT}, try {attempt}:")
        answer = author.ask(asked + fault, ask.REWRITE_ANSWER)
        print(f"  the author's note: {answer['note']}")
        if answer["kind"] != "yaml":
            why = "It is a program. Only a declarative yaml recipe is accepted."
        elif not any(example["after"] for example in answer["examples"]):
            why = "None of its examples shows a change."
        else:
            why = faults(jars, ask.write_rewrite(ask.OUT / "next", answer))
        if not why:
            break
        print("  REFUSED: " + why[:1500].replace("\n", "\n  "))
        fault = (f"\nTry {attempt}. Your answer was:\n{answer['rewrite']}\n\nIts examples were:\n"
                 f"{json.dumps(answer['examples'])}\n\nIt was refused:\n{why[:4000]}\n")
    else:
        sys.exit(f"\nNo answer passed in {ask.ATTEMPTS} tries, so nothing was kept for the demo. Spent: {author.spent()}")

    kept.write_text(json.dumps({
        "about": f"The next version of the rewrite, which an AI wrote from version {LAST}, its examples and what was "
                 "caught (scripts/record.py). The demo never calls a model.",
        "model": args.model, "recorded": datetime.now(UTC).isoformat(timespec="seconds"),
        "tokens": author.tokens, "tries": author.calls,
        "rewrite": answer["rewrite"], "examples": answer["examples"], "note": answer["note"]},
        indent=2, ensure_ascii=False) + "\n")
    print(f"\nKept: {kept}\nSpent: {author.spent()}")


if __name__ == "__main__":
    main()

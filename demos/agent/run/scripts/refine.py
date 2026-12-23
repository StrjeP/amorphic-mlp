# /// script
# requires-python = ">=3.12"
# dependencies = ["groq>=1.7,<2", "cerebras-cloud-sdk>=1,<2", "google-genai>=3.9,<4", "jsonschema>=4,<5",
#                 "openai>=2,<3", "pyyaml"]
# ///
"""Asks a model for the next version of a step's prompt, from the tickets the step got wrong. The maintainer's tool.

    uv run demos/agent/run/scripts/refine.py policy --dry-run              # shows what it would send, calls nothing
    uv run demos/agent/run/scripts/refine.py policy --provider cerebras    # asks once, and writes the proposal down

The mistakes come from the recordings, and only those that are the step's own: it was sent the right facts and said the wrong
thing. The refiner is shown at most half of them. The others are held back, since a prompt that passes the tickets it was
written from has shown little.

To go on from a version that was held, name it. Every ticket it lost is shown:

    uv run demos/agent/run/scripts/refine.py policy --after policy@1.1 --provider cerebras

The proposal is written to prompts/, instances.yaml and refinements.yaml. Record its answers with record.py --candidate, as for
any new version, then see how it does on the tickets it was shown and on those it wasn't:

    uv run demos/agent/run/scripts/refine.py policy --score policy@1.4

An answer already recorded for the same question isn't asked for again. --run 2 asks for another. Keys are record.py's, read
from your own terminal. Unlike the steps, the refiner is sent the right answers: that is what it learns from.
"""
import argparse
import json
import re
import sys
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import record  # noqa: E402

REFINER = "refiner"
VERSION = "1.0"
STEPS = ("policy", "draft")  # the steps whose right answer the eval set holds
MAX_TOKENS = 20000  # it writes a whole prompt, and thinks first: about 7,000 for an easy question, and more for a hard one
SHOWN = 12
KEEP = "{policy}"
record.ANSWERS[REFINER] = record.record_of(finding={"type": "string"}, note={"type": "string"}, prompt={"type": "string"})


class Refiner(record.Instance):
    """Asked as any instance is, with room for a longer answer."""

    def request(self, sent: dict) -> dict:
        request = super().request(sent)
        if "generation_config" in request:
            request["generation_config"]["max_output_tokens"] = MAX_TOKENS
        else:
            request["max_tokens" if "max_tokens" in request else "max_completion_tokens"] = MAX_TOKENS
        return request


class Rejected(Exception):
    """The proposal can't be used, and nothing was written but the recording."""


def wrong_facts(right: dict, sent: dict) -> bool:
    """Whether the step was sent a fact that isn't so. The facts written by hand say only what is so: one that doesn't say
    `damaged` means that nothing was, and it is as wrong to be told that something was as to be told that nothing was."""
    return right["asks"] != sent.get("asks") or any(bool(right.get(fact)) != bool(sent.get(fact)) for fact in ("opened", "damaged"))


def answers(step: str, steps: dict, tickets: list) -> dict:
    """What `step` was sent and said on each ticket recorded to the end, and whether it, and the reply, were right."""
    out = {}
    for ticket in tickets:
        if ticket.get("unsteady"):
            continue  # an answer that changes from run to run is no lesson
        heard = record.Overheard(step)
        try:
            got = record.answer_ticket(heard, steps, ticket, 1)
        except record.Stopped:
            continue
        sent, _ = heard.heard[(ticket["id"], 1)]
        right = ticket["answer"]
        clause, decision = got["clause"] == right.get("clause"), got["decision"] == right["decision"]
        said, should = (got["clause"], right.get("clause")) if step == "policy" else (got["decision"], right["decision"])
        misled = wrong_facts(ticket["facts"], sent["facts"])
        # The draft is only to blame for what it decided once it was given the right clause.
        own = not misled and (not clause if step == "policy" else clause and not decision)
        out[ticket["id"]] = {"ticket": ticket, "sent": sent, "said": said, "should": should, "own": own, "right": clause and decision}
    return out


def spread(items: list, n: int) -> list:
    """n of `items`, evenly from first to last, so that no kind of ticket is left out for coming late in the file."""
    return [items[i * len(items) // n] for i in range(n)]


def lesson(step: str, now: dict, before: dict, limit: int) -> tuple:
    """The tickets to show, those held back, and some it gets right."""
    mine = [i for i, a in now.items() if a["own"]]
    lost = [i for i in mine if i in before and before[i]["right"]]
    others = [i for i in mine if i not in lost]
    room = max(0, min(limit - len(lost), (len(others) + 1) // 2))
    shown = lost + (spread(others, room) if room else [])
    keep = {}
    for i, a in now.items():
        if a["right"]:
            keep.setdefault(a["ticket"]["slice"], i)
    return shown, [i for i in mine if i not in shown], lost, list(keep.values())


def question(step: str, prompt: str, now: dict, shown: list, lost: list, right: list) -> dict:
    def example(i: str) -> dict:
        a = now[i]
        return {"sent": a["sent"], "should_say": a["should"]}

    return {"step": step, "prompt": prompt, "keep": [KEEP] if KEEP in prompt else [], "policy": (record.ENV / "policy.md").read_text(),
            "mistakes": [{**example(i), "said": now[i]["said"], "lost": i in lost,
                          **({"why": now[i]["ticket"]["why"]} if now[i]["ticket"].get("why") else {})} for i in shown],
            "right": [example(i) for i in right]}


def check(prompt: str, base: str, tickets: list) -> None:
    """Refuses a proposal that couldn't be run, or that learnt its examples by heart."""
    if prompt.strip() == base.strip():
        raise Rejected("it changed nothing")
    if prompt.count(KEEP) != base.count(KEEP):
        raise Rejected(f"it has {KEEP} {prompt.count(KEEP)} times, and the prompt before it {base.count(KEEP)}")
    if len(prompt) > 3 * len(base) + 500:
        raise Rejected(f"it is {len(prompt)} characters long, where the prompt before it is {len(base)}")
    for ticket in tickets:
        order = ticket.get("order") or {}
        for name in [ticket["id"], order.get("ref"), *(item["name"] for item in order.get("items", []))]:
            if name and name.lower() in prompt.lower() and name.lower() not in base.lower():
                raise Rejected(f"it names '{name}', from one of the tickets, so it isn't a general rule")


def following(step: str) -> str:
    """The next version of `step`, after every one there is, prompt or code."""
    names = {p.stem for p in (record.ENV / "prompts").glob(f"{step}@*.md")} | {c for c in record.CODE if c.startswith(step + "@")}
    major, minor = max(tuple(map(int, name.partition("@")[2].split("."))) for name in names)
    return f"{major}.{minor + 1}"


def refinements() -> list:
    return yaml.safe_load((record.ENV / "refinements.yaml").read_text())["refinements"] or []


def append(name: str, text: str) -> None:
    path = record.ENV / name
    held = path.read_text()
    path.write_text(held + ("" if held.endswith("\n") else "\n") + text)


def write_down(step: str, after: str, answer: dict, refiner, key: str, run: int, shown: list, held: list, thinking: str) -> str:
    version = following(step)
    prompt = record.ENV / "prompts" / f"{step}@{version}.md"
    prompt.write_text(answer["prompt"].strip() + "\n")
    made = record.Instance(step, version, next(iter(record.MODELS)), thinking)
    append("instances.yaml", f"  # Written by the refiner, from what {step}@{after} got wrong (refinements.yaml).\n"
                             f"  - address: pkg:instance/{made.name}\n    realises: {made.realises}\n    prompt: prompts/{prompt.name}\n")
    fields = {"after": record.Instance(step, after, made.model, thinking).realises, "finding": " ".join(answer["finding"].split()),
              "note": " ".join(answer["note"].split()), "shown": shown, "held-back": held,
              "recorded": refiner.name, "input": key, "run": run}
    append("refinements.yaml", f"  - version: {made.realises}\n"
           + "".join(f"    {name}: {json.dumps(value, ensure_ascii=False)}\n" for name, value in fields.items()))
    return version


def score(step: str, name: str, before: dict, now: dict) -> int:
    made = next((r for r in refinements() if f"/{name}?" in r["version"]), None)
    if made is None:
        print(f"The refiner didn't write {name}; refinements.yaml says what it did.")
        return 1
    both = [i for i in now if i in before]
    told = {*made["shown"], *made["held-back"]}
    print(f"{name}, on the {len(both)} steady tickets recorded for it and for what is published:")
    for what, ids in (("shown to the refiner", made["shown"]), ("held back from it", made["held-back"]),
                      ("all the others", [i for i in both if i not in told])):
        of = [i for i in ids if i in both]
        print(f"  {what:<22}{sum(now[i]['right'] for i in of):>4} of {len(of):>3} right, where {sum(before[i]['right'] for i in of)} were")
    lost = [i for i in both if before[i]["right"] and not now[i]["right"]]
    print("  it loses " + (", ".join(lost) or "nobody"))
    return 0


def main(argv=None, clients=record.CLIENTS) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("step", choices=STEPS)
    parser.add_argument("--after", help="the version to improve, as policy@1.1; default: " + record.PUBLISHED)
    parser.add_argument("--beside", action="append", default=[], help="another step's version published since, as draft@1.2")
    parser.add_argument("--limit", type=int, default=SHOWN, help=f"the most mistakes to show it; default: {SHOWN}")
    parser.add_argument("--run", type=int, default=1, help="ask the same question again, for another proposal")
    parser.add_argument("--model", choices=[m for m in record.MODELS if m not in record.ANONYMISED_ONLY], default=next(iter(record.MODELS)),
                        help="who refines; default: %(default)s")
    parser.add_argument("--thinking", default="high", choices=["low", "medium", "high"])
    parser.add_argument("--provider", choices=record.ALSO, help="ask there in place of the model's usual service")
    parser.add_argument("--dry-run", action="store_true", help="show what would be sent; call nothing")
    parser.add_argument("--score", metavar="VERSION", help="how a proposal does on the tickets it was shown and the others; calls nothing")
    args = parser.parse_args(argv)
    if args.limit < 1 or args.run < 1:
        parser.error("--limit and --run start at 1")
    if args.provider and args.model not in record.ALSO[args.provider]:
        parser.error(f"--provider {args.provider} serves only {', '.join(record.ALSO[args.provider])}")

    usual, thinking = next(iter(record.MODELS)), "medium"  # the steps' own, not the refiner's

    def version_of(name: str, steps: tuple) -> tuple:
        step, _, version = name.partition("@")
        if step not in steps or name not in record.CODE and not (record.ENV / "prompts" / f"{name}.md").exists():
            parser.error(f"no version {name} of {' or '.join(steps)}")
        return step, version

    beside = dict(version_of(name, tuple(s for s in record.STEPS if s != args.step)) for name in args.beside)

    def pipeline(version: str) -> dict:
        versions = dict.fromkeys(record.STEPS, record.PUBLISHED) | beside | {args.step: version}
        return {s: record.Code(s, v) if f"{s}@{v}" in record.CODE else record.Instance(s, v, usual, thinking) for s, v in versions.items()}

    tickets = yaml.safe_load((record.ENV / "tickets" / "eval.yaml").read_text())["tickets"]
    published = answers(args.step, pipeline(record.PUBLISHED), tickets)
    if args.score:
        _, version = version_of(args.score, (args.step,))
        return score(args.step, args.score, published, answers(args.step, pipeline(version), tickets))
    after = version_of(args.after, (args.step,))[1] if args.after else record.PUBLISHED
    if f"{args.step}@{after}" in record.CODE:
        parser.error(f"{args.step}@{after} is code; the refiner writes prompts")
    now = published if after == record.PUBLISHED else answers(args.step, pipeline(after), tickets)
    shown, held, lost, right = lesson(args.step, now, published, args.limit)
    print(f"{args.step}@{after}: {len(now)} steady tickets recorded, {len(shown) + len(held)} wrong by its own fault"
          + (f", {len(lost)} of them right before it" if after != record.PUBLISHED else "") + ".")
    if not shown:
        print("Nothing to learn from.")
        return 1
    print(f"Shown to the refiner: {', '.join(shown)}\nHeld back: {', '.join(held) or 'none'}")

    base = (record.ENV / "prompts" / f"{args.step}@{after}.md").read_text()
    sent = question(args.step, base, now, shown, lost, right)
    refiner = Refiner(REFINER, VERSION, args.model, args.thinking)
    refiner.service = args.provider or refiner.service
    about, key = f"{args.step}@{after}", record.fingerprint(sent)
    if args.dry_run:
        print("\nIt would be asked once:\n" + json.dumps(refiner.request(sent), indent=2, ensure_ascii=False) + f"\n\nInstance: {refiner.name}")
        return 0
    made = next((r for r in refinements() if (r["recorded"], r["input"], r["run"]) == (refiner.name, key, args.run)), None)
    if made:
        print(f"It has answered this already: {made['version']}. For another proposal, add --run {args.run + 1}.")
        return 0
    client = None
    if (about, args.run, key) not in refiner.held:
        missing = [k for k in record.KEYS[refiner.service] if not record.os.environ.get(k)]
        if missing:
            print(f"No key: set {' and '.join(missing)} first. Nothing was sent.")
            return 1
        client = {refiner.service: clients[refiner.service]()}
    try:
        answer = record.Recorder(client, 5).ask(refiner, about, args.run, sent)
        check(answer["prompt"], base, tickets)
    except Rejected as why:
        print(f"Its proposal can't be used: {why}. The answer is kept in {refiner.path.name}; add --run {args.run + 1} to ask again.")
        return 1
    except record.Stopped as why:
        cut = " (it used all its room thinking, before it had finished writing)" if "ended length" in str(why) else ""
        print(f"No proposal: {why}{cut}. Nothing was written.")
        return 1
    except record.Refused:
        print("A limit is reached, or the service is busy; the message above says which. Nothing was written.")
        return 1
    version = write_down(args.step, after, answer, refiner, key, args.run, shown, held, thinking)
    print(f"\nIt found: {answer['finding']}\nIt changed: {answer['note']}\n\nWritten to prompts/{args.step}@{version}.md. Read it, then record "
          f"its answers, one slice at a time:\n  uv run demos/agent/run/scripts/record.py --slice \"refund outside window\" --candidate {args.step}@{version}"
          + "".join(f" --beside {name}" for name in args.beside) + (f" --provider {args.provider}" if args.provider else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())

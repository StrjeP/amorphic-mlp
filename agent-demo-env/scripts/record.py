# /// script
# requires-python = ">=3.12"
# dependencies = ["groq>=1.7,<2", "google-genai>=3.9,<4", "pyyaml"]
# ///
"""Records a model's answers to the tickets, on Groq's or Gemini's free tier. The maintainer's tool.

The demo itself never calls a model; it answers from what this script recorded (agent plan, decision 5).

    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --dry-run    # shows it, calls nothing
    uv run agent-demo-env/scripts/record.py --slice "refund outside window"              # records, then scores
    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --score      # scores what is recorded

A step's new version is recorded in place of the published one, beside the other three as they are:

    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --candidate policy@1.1

It reads the key from GROQ_API_KEY, or GEMINI_API_KEY for a Gemini model. Use an account or project without billing:
with billing the same calls may be charged. Only the invented tickets are sent, never a real customer's words (people
at Google may read what Gemini's free tier is sent), and never the right answers.

Each ticket goes through classify, extract, policy and draft. Each answer is one line in
recordings/<instance>.jsonl, an instance being a step's prompt, answer schema, thinking level and model, named by
their hash. An answer already recorded for the same input is never asked for again, so when the day's free quota
runs out, the same command carries on another day.
"""
import argparse
import hashlib
import json
import os
import sys
import time
from collections import Counter
from datetime import UTC, datetime
from pathlib import Path

import yaml

ENV = Path(__file__).resolve().parent.parent
# Models with a free tier in December 2026, and who serves them.
MODELS = {"openai/gpt-oss-120b": "groq", "openai/gpt-oss-20b": "groq",
          "gemini-3.8-flash": "gemini", "gemini-3.5-flash-lite": "gemini", "gemini-3.1-flash-lite": "gemini"}
KEYS = {"groq": "GROQ_API_KEY", "gemini": "GEMINI_API_KEY"}
MAX_TOKENS = {"groq": 2000, "gemini": 4000}  # Groq may count what a call could use against its limit for the minute
WAITS = (65, 65)  # seconds to wait when told to slow down or the service is busy, before giving up
LONGEST_WAIT = 300  # told to wait longer than this, it is the day's limit
UNSTEADY_RUNS = 3
PUBLISHED = "1.0"  # the version of every step in the published recipe


def one_of(*values):
    return {"type": "string", "enum": list(values)}


def or_null(schema):
    return {**schema, "type": [schema["type"], "null"]}


def record_of(**fields):
    return {"type": "object", "properties": fields, "required": list(fields), "additionalProperties": False}


CLAUSE = or_null({"type": "integer", "minimum": 1, "maximum": 8})
ANSWERS = {
    "classify": record_of(category=one_of("refund", "delivery", "account", "other")),
    "extract": record_of(
        order_ref=or_null({"type": "string"}),
        asks=one_of("money-back", "replacement", "delivery-fee", "help"),
        items={"type": "array", "items": {"type": "string"}},
        opened=or_null({"type": "boolean"}),
        damaged=or_null({"type": "boolean"}),
        delivered_on=or_null({"type": "string", "format": "date"}),
        mentions=one_of("solicitor", "chargeback", "none")),
    "policy": record_of(clause=CLAUSE),
    "draft": record_of(
        decision=one_of("refund", "partial refund", "replace", "refuse", "answer", "hand to a person"),
        clause=CLAUSE,
        reply={"type": "string"}),
}


def fingerprint(sent: dict) -> str:
    """Says which input an answer was given for: the app works out the same from what its recipe sends a step."""
    plain = json.dumps(sent, sort_keys=True, separators=(",", ":"), ensure_ascii=False, default=str)
    return hashlib.sha256(plain.encode()).hexdigest()[:12]


class Stopped(Exception):
    """This ticket can't go on; the others can."""


class Refused(Exception):
    """Still told to slow down, or that the service is busy, after waiting."""


class Instance:
    def __init__(self, step: str, version: str, model: str, thinking: str):
        self.step, self.model, self.thinking = step, model, thinking
        prompt = (ENV / "prompts" / f"{step}@{version}.md").read_text()
        self.prompt = prompt.replace("{policy}", (ENV / "policy.md").read_text())
        whole = json.dumps([self.prompt, ANSWERS[step], model, thinking], sort_keys=True)
        self.name = f"{step}-{version}-{hashlib.sha256(whole.encode()).hexdigest()[:12]}"
        self.realises = f"pkg:support/{step}@{version}?model={model.split('/')[-1]}"
        self.path = ENV / "recordings" / f"{self.name}.jsonl"
        self.held = {}
        if self.path.exists():
            for line in self.path.read_text().splitlines():
                row = json.loads(line)
                self.held[(row["ticket"], row["run"], row["input"])] = row

    def request(self, sent: dict) -> dict:
        return REQUESTS[MODELS[self.model]](self, json.dumps(sent, indent=2, ensure_ascii=False, default=str))


def gemini_request(instance: Instance, sent: str) -> dict:
    return {"model": instance.model, "system_instruction": instance.prompt, "input": sent,
            "generation_config": {"thinking_level": instance.thinking, "max_output_tokens": MAX_TOKENS["gemini"]},
            "response_format": {"type": "text", "mime_type": "application/json", "schema": ANSWERS[instance.step]},
            "store": False}


def groq_request(instance: Instance, sent: str) -> dict:
    return {"model": instance.model,
            "messages": [{"role": "system", "content": instance.prompt}, {"role": "user", "content": sent}],
            "reasoning_effort": instance.thinking, "max_completion_tokens": MAX_TOKENS["groq"],
            "response_format": {"type": "json_schema", "json_schema": {
                "name": instance.step, "strict": True, "schema": without_limits(ANSWERS[instance.step])}}}


def without_limits(schema):
    """The schema without the keywords Groq's strict mode doesn't document; the answer is checked for them here."""
    if isinstance(schema, dict):
        return {k: without_limits(v) for k, v in schema.items() if k not in ("minimum", "maximum", "format")}
    return schema


REQUESTS = {"gemini": gemini_request, "groq": groq_request}


class Gemini:
    def __init__(self):
        from google import genai
        # One try for each call: the library would otherwise try five times without saying so.
        self.client = genai.Client(http_options={"retry_options": {"attempts": 1}})

    def ask(self, request: dict):
        got = self.client.interactions.create(**request)
        return got.output_text, None if got.status == "completed" else got.status, {
            "input": got.usage.total_input_tokens or 0, "output": got.usage.total_output_tokens or 0,
            "thinking": got.usage.total_thought_tokens or 0}


class Groq:
    def __init__(self):
        import groq
        self.client = groq.Groq(max_retries=0)

    def ask(self, request: dict):
        got = self.client.chat.completions.create(**request)
        details = got.usage.completion_tokens_details
        thinking = (details.reasoning_tokens if details else 0) or 0
        ended = got.choices[0].finish_reason
        return got.choices[0].message.content, None if ended == "stop" else ended, {
            "input": got.usage.prompt_tokens, "output": got.usage.completion_tokens - thinking, "thinking": thinking}


class Recorder:
    """Asks one question at a time, no faster than the pace, and writes each answer down as it comes."""

    def __init__(self, client, per_minute: float):
        self.client, self.gap, self.last = client, 60 / per_minute, None
        self.sent, self.calls, self.tokens = 0, 0, 0

    def call(self, request: dict):
        for wait in (*WAITS, None):
            if self.last is not None:
                time.sleep(max(0.0, self.last + self.gap - time.monotonic()))
            self.last = time.monotonic()
            self.sent += 1
            try:
                return self.client.ask(request)
            except Exception as error:
                status = getattr(error, "status_code", None)
                if status == 400 and "json_validate_failed" in str(error):
                    raise Stopped("the answer didn't fit its schema") from None
                if status != 429 and (status is None or status < 500):
                    raise
                print(f"  refused ({status}): {error}", flush=True)
                told = getattr(getattr(error, "response", None), "headers", {}).get("retry-after")
                told = float(told) + 1 if told and told.replace(".", "", 1).isdigit() else None
                if wait is None or (told or 0) > LONGEST_WAIT:
                    raise Refused(status) from error
                wait = told or wait
                print(f"  waiting {wait:.0f} seconds", flush=True)
                time.sleep(wait)

    def ask(self, instance: Instance, ticket: str, run: int, sent: dict) -> dict:
        request = instance.request(sent)
        key = (ticket, run, fingerprint(sent))
        if key in instance.held:
            return instance.held[key]["answer"]
        if self.client is None:
            raise Stopped("not recorded")
        text, cut, tokens = self.call(request)
        ms = round((time.monotonic() - self.last) * 1000)
        self.calls += 1
        self.tokens += sum(tokens.values())
        if cut:
            raise Stopped(f"{instance.step} ended {cut}")
        try:
            answer = json.loads(text)
        except (TypeError, ValueError):
            raise Stopped(f"{instance.step} gave no readable answer") from None
        if answer.get("clause") is not None and answer["clause"] not in range(1, 9):
            raise Stopped(f"{instance.step} named clause {answer['clause']}, which doesn't exist")
        row = {"ticket": ticket, "run": run, "input": key[2], "answer": answer, "realises": instance.realises,
               "tokens": tokens, "ms": ms, "at": datetime.now(UTC).isoformat(timespec="seconds")}
        instance.path.parent.mkdir(exist_ok=True)
        with instance.path.open("a") as file:
            file.write(json.dumps(row, ensure_ascii=False) + "\n")
        instance.held[key] = row
        return answer


def answer_ticket(recorder: Recorder, steps: dict, ticket: dict, run: int) -> dict:
    """The pipeline as it is: each step is sent what the plan says, and never the ticket's facts or answer."""
    def ask(step, sent):
        return recorder.ask(steps[step], ticket["id"], run, sent)

    seen = {"received": ticket["received"], "message": ticket["message"], "order": ticket.get("order")}
    category = ask("classify", {"ticket": seen})["category"]
    facts = ask("extract", {"ticket": seen, "category": category})
    clause = ask("policy", {"category": category, "facts": facts, "received": ticket["received"],
                            "order": ticket.get("order")})["clause"]
    words = next((line for line in (ENV / "policy.md").read_text().splitlines() if line.startswith(f"{clause}. ")), None)
    draft = ask("draft", {"ticket": seen, "facts": facts, "clause": words})
    return {"category": category, "policy_clause": clause, **draft}


def score(tickets: list, results: dict) -> None:
    missed, unsteady, done = [], [], 0
    for ticket in tickets:
        runs = [results[key] for key in sorted(results) if key[0] == ticket["id"]]
        if len(runs) < runs_of(ticket):
            continue
        done += 1
        want = (ticket["answer"]["decision"], ticket["answer"].get("clause"))
        got = [(run["decision"], run["clause"]) for run in runs]
        if len(set(got)) > 1:
            unsteady.append((ticket, want, got))
        elif got[0] != want:
            missed.append((ticket, want, got[0], runs[0]))
    print(f"\n{done} of {len(tickets)} tickets fully recorded: {done - len(missed) - len(unsteady)} right, "
          f"{len(missed)} wrong, {len(unsteady)} answered differently on different runs.")
    paid = [m for m in missed if m[1][0] == "refuse" and m[2][0] in ("refund", "partial refund")]
    print(f"Offered money they aren't owed: {len(paid)}. Right decision, wrong clause: "
          f"{sum(m[1][0] == m[2][0] for m in missed)}.")
    print("Wrong by kind: " + (", ".join(f"{a} -> {b}: {n}" for (a, b), n in
                                         Counter((m[1][0], m[2][0]) for m in missed).items()) or "none"))
    for ticket, want, got, run in missed:
        print(f"\n  {ticket['id']}  should be {want[0]} (clause {want[1]}), was {got[0]} (clause {got[1]}); "
              f"the policy step said clause {run['policy_clause']}")
        print("    " + " ".join(run["reply"].split())[:220])
    for ticket, want, got in unsteady:
        print(f"\n  {ticket['id']}  should be {want[0]} (clause {want[1]}); answers: "
              + "; ".join(f"{d} (clause {c})" for d, c in got))


def runs_of(ticket: dict) -> int:
    return UNSTEADY_RUNS if ticket.get("unsteady") else 1


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--slice", required=True, help="the slice of the eval set to record")
    parser.add_argument("--limit", type=int, help="only the first so many tickets")
    parser.add_argument("--candidate", help="a step's new version to record in place of the published one, as policy@1.1")
    parser.add_argument("--model", default=next(iter(MODELS)), choices=MODELS)
    parser.add_argument("--thinking", default="medium", choices=["low", "medium", "high"])
    parser.add_argument("--per-minute", type=float, default=5, help="calls a minute; stay under your account's limit")
    parser.add_argument("--dry-run", action="store_true", help="show the first request and the size of the run; call nothing")
    parser.add_argument("--score", action="store_true", help="score what is recorded; call nothing")
    args = parser.parse_args()

    everything = yaml.safe_load((ENV / "tickets" / "eval.yaml").read_text())["tickets"]
    tickets = [t for t in everything if t["slice"] == args.slice][:args.limit]
    if not tickets:
        parser.error("no such slice; there are: " + ", ".join(dict.fromkeys(t["slice"] for t in everything)))
    versions = dict.fromkeys(ANSWERS, PUBLISHED)
    if args.candidate:
        step, _, version = args.candidate.partition("@")
        if step not in ANSWERS or not (ENV / "prompts" / f"{args.candidate}.md").exists():
            parser.error(f"no prompt {args.candidate}; there are: "
                         + ", ".join(sorted(p.stem for p in (ENV / "prompts").glob("*.md"))))
        versions[step] = version
    steps = {step: Instance(step, versions[step], args.model, args.thinking) for step in ANSWERS}
    work = [(ticket, run) for ticket in tickets for run in range(1, runs_of(ticket) + 1)]

    print(f"{len(tickets)} tickets, {len(work)} runs through 4 steps: up to {len(work) * 4} calls to {args.model} "
          f"with {args.thinking} thinking.")
    if args.dry_run:
        ticket = tickets[0]
        seen = {"received": ticket["received"], "message": ticket["message"], "order": ticket.get("order")}
        print("\nThe first call would be:\n" + json.dumps(steps["classify"].request({"ticket": seen}), indent=2, ensure_ascii=False))
        print("\nInstances: " + ", ".join(step.name for step in steps.values()))
        return 0

    client = None
    if not args.score:
        service = MODELS[args.model]
        if not os.environ.get(KEYS[service]):
            print(f"No key: set {KEYS[service]} first. Nothing was sent.")
            return 1
        client = {"groq": Groq, "gemini": Gemini}[service]()
        print(f"At {args.per_minute:g} calls a minute, up to {len(work) * 4 / args.per_minute:.0f} minutes if your daily "
              "quota allows it. Ctrl-C stops it; what is recorded is kept.", flush=True)
    recorder = Recorder(client, args.per_minute)
    results, stopped, ended = {}, [], None
    for at, (ticket, run) in enumerate(work, 1):
        try:
            results[(ticket["id"], run)] = answer_ticket(recorder, steps, ticket, run)
            if client:
                print(f"  {at}/{len(work)}  {ticket['id']}  {results[(ticket['id'], run)]['decision']}", flush=True)
        except Stopped as why:
            stopped.append(f"{ticket['id']} run {run}: {why}")
        except Refused as refused:
            ended = ("A limit is still reached; the message above says which. If it is the daily one, run the "
                     "same command again tomorrow." if refused.args[0] == 429 else "The service is busy. Try again later.")
            break
        except KeyboardInterrupt:
            ended = "Stopped. Run the same command again to carry on."
            break
        except Exception as error:  # a refused key or no network: the rest would fail the same way
            ended = f"Stopped at {ticket['id']}: {type(error).__name__}: {error}"
            break
    if client:
        print(f"\n{recorder.sent} calls sent, {recorder.calls} answered, {recorder.tokens:,} tokens.")
        if stopped:
            print(f"{len(stopped)} runs did not finish:\n  " + "\n  ".join(stopped[:10]))
        if ended:
            print(ended)
    score(tickets, results)
    return 1 if ended else 0


if __name__ == "__main__":
    sys.exit(main())

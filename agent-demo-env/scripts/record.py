# /// script
# requires-python = ">=3.12"
# dependencies = ["groq>=1.7,<2", "cerebras-cloud-sdk>=1,<2", "google-genai>=3.9,<4", "jsonschema>=4,<5",
#                 "openai>=2,<3", "pyyaml"]
# ///
"""Records a model's answers to the tickets, on Groq's, Cerebras's, Cloudflare's or Gemini's free tier. The maintainer's tool.

The demo itself never calls a model; it answers from what this script recorded (agent plan, decision 5).

    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --dry-run    # shows it, calls nothing
    uv run agent-demo-env/scripts/record.py --slice "refund outside window"              # records, then scores
    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --score      # scores what is recorded

A step's new version is recorded in place of the published one, beside the other three as they are:

    uv run agent-demo-env/scripts/record.py --slice "refund outside window" --candidate policy@1.1

A step can also be recorded on another model, with the other three still on theirs. gpt-oss-20b is sent what the demo would
send it: the ticket with placeholders for the customer's details (tickets/anonymised.jsonl), and no ticket the card check stops:

    uv run agent-demo-env/scripts/record.py --slice "refund in window" --candidate classify@1.0 --model openai/gpt-oss-20b

Two new versions that are judged together (together.yaml) are recorded together:

    uv run agent-demo-env/scripts/record.py --slice "refund in window" --candidate policy@1.2 --candidate draft@1.2

A new version can also be code (policy@1.3). Nobody is asked what it says, only what the steps after it make of that:

    uv run agent-demo-env/scripts/record.py --slice "delivery" --candidate policy@1.3 --beside draft@1.2

One step can do the work of two: read@1.0 takes the place of classify and extract:

    uv run agent-demo-env/scripts/record.py --slice "delivery" --candidate read@1.0 --model openai/gpt-oss-20b --beside policy@1.3 --beside draft@1.2

The judge reads the replies a person has been given to mark (scripts/mark.py), and is scored against their marks:

    uv run agent-demo-env/scripts/record.py --judge
    uv run agent-demo-env/scripts/record.py --judge --score

The live tickets have no right answers, so they are recorded and not scored. While a version is tried beside the one that
serves, both answer them. Then the judge reads the replies to tickets the two decided the same and worded differently:

    uv run agent-demo-env/scripts/record.py --live
    uv run agent-demo-env/scripts/record.py --live --candidate policy@1.1
    uv run agent-demo-env/scripts/record.py --live --candidate policy@1.1 --wording

gpt-oss-120b can also be asked on Cerebras, which allows more a day. The recordings are the same instance's, since
the instance is the prompt, schema, thinking and model; each line says who served it. Check first that it answers as
Groq did: --check asks again about tickets already recorded, writes to recordings-check/ (which the demo never reads),
and shows where the two differ:

    uv run agent-demo-env/scripts/record.py --provider cerebras --slice "refund outside window" --check --limit 10
    uv run agent-demo-env/scripts/record.py --provider cerebras --slice "delivery"

gpt-oss-20b can be asked on Cloudflare in the same way. Only the step on that model is asked again by --check there. Name both
providers to ask each for the model it serves; a model that none of them serves is asked at Groq:

    uv run agent-demo-env/scripts/record.py --provider cloudflare --slice "refund outside window" --candidate extract@1.0 --model openai/gpt-oss-20b --check --limit 20
    uv run agent-demo-env/scripts/record.py --provider cloudflare --provider cerebras --slice "delivery" --candidate classify@1.0 --model openai/gpt-oss-20b

It reads the key from GROQ_API_KEY, from CEREBRAS_API_KEY or CLOUDFLARE_API_TOKEN and CLOUDFLARE_ACCOUNT_ID with that
--provider, or from GEMINI_API_KEY for a Gemini model. Use an account or project without billing: with billing the same calls may be charged. Only the invented tickets are sent, never a real customer's words (people
at Google may read what Gemini's free tier is sent), and never the right answers.

Each ticket goes through classify, extract, policy and draft. Each answer is one line in
recordings/<instance>.jsonl, an instance being a step's prompt, answer schema, thinking level and model, named by
their hash. An answer already recorded for the same input is never asked for again, so when the day's free quota
runs out, the same command carries on another day.
"""
import argparse
import functools
import hashlib
import json
import os
import subprocess
import sys
import time
from collections import Counter
from datetime import UTC, datetime
from pathlib import Path

import jsonschema
import yaml

ENV = Path(__file__).resolve().parent.parent
# Models with a free tier in December 2026, and who serves them.
MODELS = {"openai/gpt-oss-120b": "groq", "openai/gpt-oss-20b": "groq", "qwen/qwen3.8-27b": "groq",
          "gemini-3.8-flash": "gemini", "gemini-3.5-flash-lite": "gemini", "gemini-3.1-flash-lite": "gemini"}
KEYS = {"groq": ["GROQ_API_KEY"], "cerebras": ["CEREBRAS_API_KEY"], "gemini": ["GEMINI_API_KEY"],
        "cloudflare": ["CLOUDFLARE_API_TOKEN", "CLOUDFLARE_ACCOUNT_ID"]}
# Who else serves a model that Groq does, and what they call it.
ALSO = {"cerebras": {"openai/gpt-oss-120b": "gpt-oss-120b"}, "cloudflare": {"openai/gpt-oss-20b": "@cf/openai/gpt-oss-20b"}}
MAX_TOKENS = {"groq": 2000, "cerebras": 2000, "gemini": 4000}  # Groq may count what a call could use against its limit for the minute
WAITS = (65,) * 6  # seconds to wait when told to slow down or the service is busy, if it doesn't say, before giving up
LONGEST_WAIT = 300  # told to wait longer than this, it is the day's limit
UNSTEADY_RUNS = 3
JUDGE_MODEL = "qwen/qwen3.8-27b"  # from another maker than the models it judges, so it never marks its own work
JUDGE_MAX_TOKENS, JUDGE_PER_MINUTE = 950, 0.95  # Groq's free plan lets this model write 1,000 tokens a minute
# Each version of the judge, and the round of marked replies it is tested on: a new one needs replies not seen before.
# The app reads the same from instances.yaml (tested-on).
JUDGES = {"1.1": 2, "1.0": 1}
PUBLISHED = "1.0"  # the version of every step in the recipe a fresh demo publishes; --beside names later ones
ANONYMISED_ONLY = {"openai/gpt-oss-20b"}  # may be sent no customer's details: the catalogue's permission for it says so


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
    "judge": record_of(
        # What it found comes first, so that the name rests on it. Groq has the fields written in the alphabet's order.
        finding={"type": "string"},
        problem=one_of("wrong fact", "promises too much", "unclear or unkind", "none")),
}
ANSWERS["read"] = record_of(category=ANSWERS["classify"]["properties"]["category"], facts=ANSWERS["extract"])
CODE = {"policy@1.3"}  # versions of a step that are code, so nobody is asked
STEPS = ("classify", "extract", "policy", "draft")  # the pipeline; the judge stands outside it
READ = "read"  # does the work of the first two in one call


def steps_with(versions: dict) -> tuple:
    """The pipeline's steps, in order: read takes the place of the two whose work it does."""
    return (READ, *STEPS[2:]) if READ in versions else STEPS


def fingerprint(sent: dict) -> str:
    """Says which input an answer was given for: the app works out the same from what its recipe sends a step."""
    plain = json.dumps(sent, sort_keys=True, separators=(",", ":"), ensure_ascii=False, default=str)
    return hashlib.sha256(plain.encode()).hexdigest()[:12]


class Stopped(Exception):
    """This ticket can't go on; the others can."""


class Behind(Stopped):
    """The code hasn't been asked about facts recorded since."""


class Refused(Exception):
    """Still told to slow down, or that the service is busy, after waiting."""


class Instance:
    def __init__(self, step: str, version: str, model: str, thinking: str):
        self.step, self.version, self.model, self.thinking = step, version, model, thinking
        prompt = (ENV / "prompts" / f"{step}@{version}.md").read_text()
        self.prompt = prompt.replace("{policy}", (ENV / "policy.md").read_text())
        whole = json.dumps([self.prompt, ANSWERS[step], model, thinking], sort_keys=True)
        self.name = f"{step}-{version}-{hashlib.sha256(whole.encode()).hexdigest()[:12]}"
        self.service = MODELS[model]
        self.realises = f"pkg:support/{step}@{version}?model={model.split('/')[-1]}"
        self.path = ENV / "recordings" / f"{self.name}.jsonl"
        self.recorded_only = False  # a step published on another model answers from its recordings, and isn't asked here
        self.held = {}
        if self.path.exists():
            for line in self.path.read_text().splitlines():
                row = json.loads(line)
                self.held[(row["ticket"], row["run"], row["input"])] = row

    def request(self, sent: dict) -> dict:
        return REQUESTS[self.service](self, json.dumps(sent, indent=2, ensure_ascii=False, default=str))


class Code:
    """A step that is code. The app writes down what it says to each ticket (./gradlew :agent-demo-app:policyClauses)."""

    model = None

    def __init__(self, step: str, version: str):
        self.name = f"{step}-{version}"
        self.look()

    def look(self) -> None:
        self.clauses = {(line["ticket"], line["input"]): line["clause"] for line in lines_of(ENV / "tickets" / "clauses.jsonl")}

    def answer(self, ticket: str, sent: dict) -> dict:
        key = (ticket, fingerprint(sent))
        if key not in self.clauses:
            raise Behind("tickets/clauses.jsonl is behind: run ./gradlew :agent-demo-app:policyClauses")
        return {"clause": self.clauses[key]}


def gemini_request(instance: Instance, sent: str) -> dict:
    return {"model": instance.model, "system_instruction": instance.prompt, "input": sent,
            "generation_config": {"thinking_level": instance.thinking, "max_output_tokens": MAX_TOKENS["gemini"]},
            "response_format": {"type": "text", "mime_type": "application/json", "schema": ANSWERS[instance.step]},
            "store": False}


def groq_request(instance: Instance, sent: str) -> dict:
    # Qwen puts its thinking in the answer unless told not to, and the gpt-oss models refuse the setting.
    hidden = {"reasoning_format": "hidden"} if instance.model.startswith("qwen/") else {}
    return {"model": instance.model, **hidden,
            "messages": [{"role": "system", "content": instance.prompt}, {"role": "user", "content": sent}],
            "reasoning_effort": instance.thinking, "max_completion_tokens": JUDGE_MAX_TOKENS if instance.model == JUDGE_MODEL else MAX_TOKENS["groq"],
            "response_format": {"type": "json_schema", "json_schema": {
                "name": instance.step, "strict": True, "schema": without_limits(ANSWERS[instance.step])}}}


def without_limits(schema):
    """The schema without the keywords Groq's strict mode doesn't document; the answer is checked for them here."""
    if isinstance(schema, dict):
        return {k: without_limits(v) for k, v in schema.items() if k not in ("minimum", "maximum", "format")}
    return schema


def cerebras_request(instance: Instance, sent: str) -> dict:
    return {**groq_request(instance, sent), "model": ALSO["cerebras"][instance.model]}


def cloudflare_request(instance: Instance, sent: str) -> dict:
    request = groq_request(instance, sent)
    if request["reasoning_effort"] == "medium":
        del request["reasoning_effort"]  # what it does if not told
    # Cloudflare would cut an answer off at 256 tokens, and draws its words from a narrower range than Groq does, unless told.
    longest = request.pop("max_completion_tokens")
    return {**request, "model": ALSO["cloudflare"][instance.model], "max_tokens": longest, "temperature": 1, "top_p": 1}


REQUESTS = {"gemini": gemini_request, "groq": groq_request, "cerebras": cerebras_request,
            "cloudflare": cloudflare_request}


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


class Cerebras(Groq):
    """The same shape of request and reply as Groq's."""

    def __init__(self):
        from cerebras.cloud.sdk import Cerebras as Client
        self.client = Client(max_retries=0, warm_tcp_connection=False)


class Cloudflare(Groq):
    """The same shape of request and reply too."""

    def __init__(self):
        import openai
        self.client = openai.OpenAI(api_key=os.environ["CLOUDFLARE_API_TOKEN"], max_retries=0, base_url="https://api.cloudflare.com/"
                                    f"client/v4/accounts/{os.environ['CLOUDFLARE_ACCOUNT_ID']}/ai/v1")


CLIENTS = {"groq": Groq, "cerebras": Cerebras, "cloudflare": Cloudflare, "gemini": Gemini}


class Recorder:
    """Asks one question at a time, no faster than the pace, and writes each answer down as it comes."""

    def __init__(self, clients, per_minute: float):
        """clients: who to ask at each service, or none to use only what is recorded."""
        self.clients, self.gap, self.last = clients, 60 / per_minute, None
        self.sent, self.calls, self.tokens = 0, 0, 0

    def call(self, service: str, request: dict):
        for wait in (*WAITS, None):
            if self.last is not None:
                time.sleep(max(0.0, self.last + self.gap - time.monotonic()))
            self.last = time.monotonic()
            self.sent += 1
            try:
                return self.clients[service].ask(request)
            except Exception as error:
                status = getattr(error, "status_code", None)
                if status == 400 and ("json_validate_failed" in str(error) or "JSON Mode couldn't be met" in str(error)):
                    raise Stopped("the answer didn't fit its schema") from None
                if status != 429 and (status is None or status < 500):
                    raise
                told = getattr(getattr(error, "response", None), "headers", {}).get("retry-after")
                told = float(told) + 1 if told and told.replace(".", "", 1).isdigit() else None
                if wait is None or (told or 0) > LONGEST_WAIT or "daily free allocation" in str(error):
                    print(f"  refused by {service} ({status}): {error}", flush=True)
                    raise Refused(status) from error
                wait = told or wait
                print(f"  {'at the limit for this minute' if status == 429 else 'the service is busy'}: "
                      f"waiting {wait:.0f} seconds, then carrying on", flush=True)
                time.sleep(wait)

    def ask(self, instance: Instance, ticket: str, run: int, sent: dict) -> dict:
        request = instance.request(sent)
        key = (ticket, run, fingerprint(sent))
        if key in instance.held:
            return instance.held[key]["answer"]
        if self.clients is None or instance.recorded_only:
            raise Stopped(f"{instance.step} on {instance.model.split('/')[-1]} isn't recorded" if instance.recorded_only else "not recorded")
        text, cut, tokens = self.call(instance.service, request)
        ms = round((time.monotonic() - self.last) * 1000)
        self.calls += 1
        self.tokens += sum(tokens.values())
        if cut:
            raise Stopped(f"{instance.step} ended {cut}")
        try:
            answer = json.loads(text)
        except (TypeError, ValueError):
            raise Stopped(f"{instance.step} gave no readable answer") from None
        if isinstance(answer, dict) and answer.get("clause") is not None and answer["clause"] not in range(1, 9):
            raise Stopped(f"{instance.step} named clause {answer['clause']}, which doesn't exist")
        try:  # not every service holds a model to the schema it is sent
            jsonschema.validate(answer, ANSWERS[instance.step])
        except jsonschema.ValidationError as wrong:
            raise Stopped(f"{instance.step} gave an answer that doesn't fit its schema: {wrong.message[:100]}") from None
        row = {"ticket": ticket, "run": run, "input": key[2], "answer": answer, "realises": instance.realises,
               "tokens": tokens, "ms": ms, "provider": instance.service, "at": datetime.now(UTC).isoformat(timespec="seconds")}
        instance.path.parent.mkdir(exist_ok=True)
        with instance.path.open("a") as file:
            file.write(json.dumps(row, ensure_ascii=False) + "\n")
        instance.held[key] = row
        return answer


@functools.cache
def anonymised() -> dict:
    """What the demo's own anonymiser and card check make of each ticket (./gradlew :agent-demo-app:anonymiseTickets)."""
    return {line["ticket"]: line for line in lines_of(ENV / "tickets" / "anonymised.jsonl")}


def answer_ticket(recorder: Recorder, steps: dict, ticket: dict, run: int) -> dict:
    """The pipeline as it is: each step is sent what the plan says, and never the ticket's facts or answer."""
    def ask(step, sent):
        if "ticket" in sent and steps[step].model in ANONYMISED_ONLY:
            instead = anonymised()[ticket["id"]]
            if instead["stopped"]:
                raise Stopped("the card check stops it, so no model is asked")
            sent = {**sent, "ticket": {**sent["ticket"], "message": instead["message"]}}
        if isinstance(steps[step], Code):
            return steps[step].answer(ticket["id"], sent)
        return recorder.ask(steps[step], ticket["id"], run, sent)

    seen = {"received": ticket["received"], "message": ticket["message"], "order": ticket.get("order")}
    if READ in steps:
        both = ask(READ, {"ticket": seen})
        category, facts = both["category"], both["facts"]
    else:
        category = ask("classify", {"ticket": seen})["category"]
        facts = ask("extract", {"ticket": seen, "category": category})
    clause = ask("policy", {"category": category, "facts": facts, "received": ticket["received"],
                            "order": ticket.get("order")})["clause"]
    words = next((line for line in (ENV / "policy.md").read_text().splitlines() if line.startswith(f"{clause}. ")), None)
    draft = ask("draft", {"ticket": seen, "facts": facts, "clause": words})
    # The clause is the policy step's, as in the app: the draft is asked to repeat it, and sometimes leaves it out.
    return {"category": category, **draft, "draft_clause": draft["clause"], "clause": clause}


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
              f"the draft said clause {run['draft_clause']}")
        print("    " + " ".join(run["reply"].split())[:220])
    for ticket, want, got in unsteady:
        print(f"\n  {ticket['id']}  should be {want[0]} (clause {want[1]}); answers: "
              + "; ".join(f"{d} (clause {c})" for d, c in got))


def show_live(tickets: list, results: dict) -> None:
    print(f"\n{len({key[0] for key in results})} of {len(tickets)} live tickets fully recorded:")
    for (ticket, _), got in results.items():
        print(f"  {ticket}  {got['decision']} (clause {got['clause']})")


def reworded(tickets: list, steps: dict, candidate: dict) -> list:
    """The replies the judge is asked about: both of each pair decided the same and worded differently, from what is
    recorded. Where the right answer is known, only if they are right, as the app asks."""
    held, cases = Recorder(None, 1), []
    for ticket in tickets:
        for run in range(1, runs_of(ticket) + 1):
            try:
                pair = [answer_ticket(held, which, ticket, run) for which in (steps, candidate)]
            except Stopped:
                continue
            was, now = pair
            decided = (was["decision"], was["clause"])
            right = ticket.get("answer")
            if decided != (now["decision"], now["clause"]) or was["reply"] == now["reply"] \
                    or right and decided != (right["decision"], right.get("clause")):
                continue
            cases += [{"case": f"{ticket['id']}, run {run}, {whose}", "ticket": ticket["id"], "run": run, **reply}
                      for whose, reply in zip(("published", "candidate"), pair)]
    return cases


def show_wording(cases: list, verdicts: dict) -> None:
    print(f"\n{len(verdicts)} of {len(cases)} replies judged.")
    for case in cases:
        if case["case"] in verdicts:
            verdict = verdicts[case["case"]]
            print(f"  {case['case']}: {'send' if verdict['problem'] == 'none' else verdict['problem']}. {verdict['finding']}")


def lines_of(path: Path) -> list:
    return [json.loads(line) for line in path.read_text().splitlines()] if path.exists() else []


def judge_reply(recorder: Recorder, judge: Instance, ticket: dict, case: dict) -> dict:
    """The judge is sent what the shop knew, its decision and the reply, and never whose reply it is or the marks."""
    seen = {"received": ticket["received"], "message": ticket["message"], "order": ticket.get("order")}
    # Counting days is a job for code, not a model: version 1.0 was left to count them, and got one wrong.
    counted = {} if judge.version == "1.0" or not (ticket.get("order") or {}).get("delivered") else {
        "days_since_delivery": (ticket["received"] - ticket["order"]["delivered"]).days}
    return recorder.ask(judge, ticket["id"], case["run"], {
        "ticket": seen, **counted, "decision": case["decision"], "clause": case["clause"], "reply": case["reply"]})


def score_judge(cases: list, verdicts: dict) -> None:
    ours = {case["case"] for case in cases}
    marks = {mark["case"]: mark["problem"] for mark in lines_of(ENV / "judge" / "marks.jsonl") if mark["case"] in ours}
    both = [case for case in cases if case["case"] in verdicts and case["case"] in marks]
    print(f"\n{len(cases)} replies: {len(marks)} marked by a person, {len(verdicts)} judged, {len(both)} by both.")
    if not both:
        return
    held = [c for c in both if marks[c["case"]] != "none"]
    caught = [c for c in held if verdicts[c["case"]]["problem"] != "none"]
    alarms = [c for c in both if marks[c["case"]] == "none" and verdicts[c["case"]]["problem"] != "none"]
    agreed = len(both) - (len(held) - len(caught)) - len(alarms)
    print(f"They agree on {agreed} of {len(both)}.")
    print(f"Of {len(held)} the person would not send, the judge caught {len(caught)}. "
          f"Of {len(both) - len(held)} they would send, it held {len(alarms)}.")
    for case in both:
        verdict, mark = verdicts[case["case"]], marks[case["case"]]
        if (verdict["problem"] == "none") != (mark == "none"):
            print(f"\n  {case['case']}  {case['ticket']}  the person: {'send' if mark == 'none' else mark}; "
                  f"the judge: {'send' if verdict['problem'] == 'none' else verdict['problem']}. {verdict['finding']}")
            print("    " + " ".join(case["reply"].split()))


def runs_of(ticket: dict) -> int:
    return UNSTEADY_RUNS if ticket.get("unsteady") else 1


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    what = parser.add_mutually_exclusive_group(required=True)
    what.add_argument("--slice", help="the slice of the eval set to record")
    what.add_argument("--judge", nargs="?", const=next(iter(JUDGES)), choices=JUDGES,
                      help="record the judge on its round of judge/replies.jsonl; the latest version, or the one named")
    what.add_argument("--live", action="store_true", help="record the live tickets")
    parser.add_argument("--wording", action="store_true",
                        help="record the judge on the replies that --candidate and the published version word differently")
    parser.add_argument("--limit", type=int, help="only the first so many tickets")
    parser.add_argument("--candidate", action="append", help="a step's new version to record in place of the published one, as policy@1.1; "
                        "give it again for another step's, to record the two together")
    parser.add_argument("--beside", action="append", default=[],
                        help="a version published since, as policy@1.2: --candidate is recorded beside it, in place of version "
                             + PUBLISHED + "; give it again for another step's. One published on another model names it, as "
                             "classify@1.0:gpt-oss-20b, and answers only from its recordings")
    parser.add_argument("--model", choices=MODELS, help="default: gpt-oss-120b, and for the judge " + JUDGE_MODEL + "; with --candidate, the model of that step alone")
    parser.add_argument("--thinking", default="medium", choices=["low", "medium", "high"])
    parser.add_argument("--per-minute", type=float, help="calls a minute, to stay under your account's limit; default: 5, and for the judge's model 0.95")
    parser.add_argument("--dry-run", action="store_true", help="show the first request and the size of the run; call nothing")
    parser.add_argument("--score", action="store_true", help="score what is recorded; call nothing")
    parser.add_argument("--provider", choices=ALSO, action="append", default=[],
                        help="ask Cerebras for gpt-oss-120b, or Cloudflare for gpt-oss-20b, in place of Groq; give both to use both")
    parser.add_argument("--check", action="store_true",
                        help="ask --provider again about recorded tickets, keep the answers apart and compare")
    args = parser.parse_args()

    everything = yaml.safe_load((ENV / "tickets" / "eval.yaml").read_text())["tickets"]
    if args.wording and not args.candidate:
        parser.error("--wording compares a --candidate with the published version")
    if args.wording and args.model:
        parser.error("--wording asks the judge, whose model is set")
    args.model = args.model or (JUDGE_MODEL if args.judge or args.wording else next(iter(MODELS)))
    args.per_minute = args.per_minute or (JUDGE_PER_MINUTE if args.model == JUDGE_MODEL else 5)
    served = {model: name for name in args.provider for model in ALSO[name]}  # who is asked for what, in place of Groq
    if args.provider and (args.judge or args.wording):
        parser.error("--provider is for the steps of the pipeline, not the judge")
    for name in args.provider:
        if not set(ALSO[name]) & ({args.model, next(iter(MODELS))} if args.candidate else {args.model}):
            parser.error(f"--provider {name} serves only {', '.join(ALSO[name])}")
    if args.check and (len(args.provider) != 1 or args.model not in served or args.live or args.score):
        parser.error("--check goes with --slice and one --provider that serves the model, with or without --candidate and --limit")
    live = yaml.safe_load((ENV / "tickets" / "live.yaml").read_text())["tickets"]
    tickets = (live if args.live else [t for t in everything if t["slice"] == args.slice])[:args.limit]
    if args.judge:
        if args.candidate:
            parser.error("--candidate is for a step of the pipeline, not the judge")
        cases = [c for c in lines_of(ENV / "judge" / "replies.jsonl") if c["round"] == JUDGES[args.judge]][:args.limit]
        by_id = {t["id"]: t for t in everything}
        judge = Instance("judge", args.judge, args.model, args.thinking)
        work = [(case["case"], lambda recorder, case=case: judge_reply(recorder, judge, by_id[case["ticket"]], case))
                for case in cases]
        return record(args, work, 1, [judge], lambda results: score_judge(cases, results))
    if not tickets:
        parser.error("no such slice; there are: " + ", ".join(dict.fromkeys(t["slice"] for t in everything)))
    if args.beside and not args.candidate:
        parser.error("--beside goes with --candidate")

    def named(names: list) -> dict:
        out = {}
        for name in names:
            step, _, version = name.partition("@")
            if step not in (*STEPS, READ) or name not in CODE and not (ENV / "prompts" / f"{name}.md").exists():
                parser.error(f"no version {name}; there are: "
                             + ", ".join(sorted({p.stem for p in (ENV / "prompts").glob("*.md")} | CODE)))
            if step in out:
                parser.error(f"two versions of {step}; name one")
            out[step] = version
        return out

    beside = [name.partition(":") for name in args.beside]
    serving = dict.fromkeys(STEPS, PUBLISHED) | named([name for name, _, _ in beside])
    moved = {name.partition("@")[0]: next((m for m in MODELS if m.endswith("/" + model)), None) for name, _, model in beside if model}
    if None in moved.values():
        parser.error("--beside names a model that isn't one of: " + ", ".join(m.split("/")[-1] for m in MODELS))
    candidates = named(args.candidate or [])
    versions = serving | candidates
    usual = next(iter(MODELS))
    # With a candidate, --model is that step's alone: the others stay as they are published.
    models = dict.fromkeys(STEPS, usual if args.wording or args.candidate else args.model)
    if args.candidate and not args.wording:
        if len(candidates) > 1 and args.model != usual:
            parser.error("--model is for one --candidate at a time")
        models |= dict.fromkeys(candidates, args.model)
        same = [f"{step}@{version}" for step, version in candidates.items() if version == serving.get(step)]
        if args.model == usual and same:
            parser.error(f"{' and '.join(same)} is what is published; name another version, or another --model")
        if MODELS[args.model] != MODELS[usual]:
            parser.error(f"--candidate needs a model served by {MODELS[usual]}, as the other steps' is")
    def step_at(name: str, version: str, model: str):
        return Code(name, version) if f"{name}@{version}" in CODE else Instance(name, version, model, args.thinking)

    if args.model != usual and not args.wording and any(f"{step}@{version}" in CODE for step, version in candidates.items()):
        parser.error("--model is for a prompt; this candidate is code")
    moved = {step: model for step, model in moved.items() if step not in candidates}
    steps = {name: step_at(name, versions[name], moved.get(name, models.get(name, usual))) for name in steps_with(versions)}
    for step in moved.keys() & steps.keys():
        steps[step].recorded_only = True
    if args.wording:
        published = {name: step_at(name, serving[name], moved.get(name, usual)) for name in steps_with(serving)}
        by_id = {t["id"]: t for t in tickets}
        judge = Instance("judge", next(iter(JUDGES)), args.model, args.thinking)
        cases = reworded(tickets, published, steps)
        if not cases:
            print("Nothing for the judge to read: no recorded pair is decided the same and worded differently.")
            return 0
        work = [(case["case"], lambda recorder, case=case: judge_reply(recorder, judge, by_id[case["ticket"]], case))
                for case in cases]
        return record(args, work, 1, [judge], lambda results: show_wording(cases, results))
    if args.check:
        if args.model != usual and candidates:
            return check_step(args, tickets, steps, next(iter(candidates)))
        if READ in steps:
            parser.error("--check knows the four steps; to check read, name its --model too")
        return check(args, tickets, versions, steps)
    asked = [instance for instance in steps.values() if not isinstance(instance, Code) and not instance.recorded_only]
    for instance in asked:
        instance.service = served.get(instance.model, instance.service)
    work = [((ticket["id"], run), lambda recorder, t=ticket, n=run: answer_ticket(recorder, steps, t, n))
            for ticket in tickets for run in range(1, runs_of(ticket) + 1)]
    return record(args, work, len(asked), asked, lambda results: (show_live if args.live else score)(tickets, results),
                  [step for step in steps.values() if isinstance(step, Code)])


def set_apart(instance: Instance, provider: str) -> Instance:
    """The instance as provider serves it, with its answers kept where the demo never reads them."""
    instance.service = provider
    instance.path = ENV / "recordings-check" / provider / f"{instance.name}.jsonl"
    # What a check that stopped part way has, to carry on from.
    instance.held = {(row["ticket"], row["run"], row["input"]): row for row in lines_of(instance.path)}
    instance.path.parent.mkdir(parents=True, exist_ok=True)
    return instance


class Overheard(Recorder):
    """Answers from what is recorded, and notes what one step was sent and said."""

    def __init__(self, step: str):
        super().__init__(None, 1)
        self.step, self.heard = step, {}

    def ask(self, instance, ticket, run, sent):
        answer = super().ask(instance, ticket, run, sent)
        if instance.step == self.step:
            self.heard[(ticket, run)] = (sent, answer)
        return answer


def check_step(args, tickets: list, recorded: dict, step: str) -> int:
    """Asks the provider afresh what one step was recorded answering, and shows where its answers differ."""
    before = Overheard(step)
    for ticket in tickets:
        for run in range(1, runs_of(ticket) + 1):
            try:
                answer_ticket(before, recorded, ticket, run)
            except Stopped:
                pass  # a later step isn't recorded, which doesn't matter here
    if not before.heard:
        print(f"Nothing to check: {step} isn't recorded on any of these tickets yet.")
        return 1
    apart = set_apart(Instance(step, recorded[step].version, args.model, args.thinking), args.provider[0])
    work = [(key, lambda recorder, key=key, sent=sent: recorder.ask(apart, *key, sent)) for key, (sent, _) in before.heard.items()]

    def compare(results: dict) -> None:
        differ = [key for key in results if results[key] != before.heard[key][1]]
        print(f"\n{len(results)} of {len(before.heard)} answers compared: {len(results) - len(differ)} the same, {len(differ)} different.")
        for key in differ:
            print(f"  {key[0]} run {key[1]}: recorded {before.heard[key][1]}, {args.provider[0]} {results[key]}")

    return record(args, work, 1, [apart], compare)


def check(args, tickets: list, versions: dict, recorded: dict) -> int:
    """Asks the provider afresh about tickets already recorded, and shows where its decisions differ."""
    before = {}
    for ticket in tickets:
        for run in range(1, runs_of(ticket) + 1):
            try:
                before[(ticket["id"], run)] = answer_ticket(Recorder(None, args.per_minute), recorded, ticket, run)
            except Stopped:
                pass
    apart = {step: set_apart(Instance(step, versions[step], args.model, args.thinking), args.provider[0]) for step in STEPS}
    by_id = {t["id"]: t for t in tickets}
    work = [(key, lambda recorder, t=by_id[key[0]], n=key[1]: answer_ticket(recorder, apart, t, n)) for key in before]
    if not work:
        print("Nothing to check: none of these tickets is recorded yet.")
        return 1

    def compare(results: dict) -> None:
        said = lambda got: (got["category"], got["clause"], got["decision"], got["draft_clause"])
        differ = [key for key in results if said(results[key]) != said(before[key])]
        print(f"\n{len(results)} of {len(before)} runs compared: {len(results) - len(differ)} the same, "
              f"{len(differ)} different.")
        print("Compared: category, the policy step's clause, the decision and its clause. Not the reply's words.")
        for key in differ:
            print(f"  {key[0]} run {key[1]}: recorded {said(before[key])}, {args.provider[0]} {said(results[key])}")

    return record(args, work, len(STEPS), list(apart.values()), compare)


class Shown(Exception):
    """A dry run stops at the first request, which it carries."""


class DryRun(Recorder):
    def ask(self, instance, ticket, run, sent):
        raise Shown(instance.request(sent))


def code_catches_up(code: list) -> bool:
    """Has the app write down what its code says to the facts recorded since."""
    print("  Asking the code about what was just recorded...", flush=True)
    done = subprocess.run(["./gradlew", "-q", ":agent-demo-app:policyClauses"], cwd=ENV.parent, capture_output=True, text=True)
    if done.returncode:
        print("  That failed. Run ./gradlew :agent-demo-app:policyClauses, then the same command again.\n" + done.stderr[-500:])
        return False
    for step in code:
        step.look()
    return True


def record(args, work: list, each: int, instances: list, score_them, code: list = ()) -> int:
    """Does each piece of work, a name and what asks for it, then scores whatever is recorded."""
    asked = ", ".join(dict.fromkeys(instance.model for instance in instances))
    print(f"{len(work)} runs: up to {len(work) * each} calls to {asked} with {args.thinking} thinking. "
          "What is recorded already isn't asked again.")
    if args.dry_run:
        try:
            work[0][1](DryRun(None, args.per_minute))
        except Shown as first:
            print("\nThe first call would be:\n" + json.dumps(first.args[0], indent=2, ensure_ascii=False))
        print("\nInstances: " + ", ".join(instance.name for instance in instances))
        return 0

    client = None
    if not args.score:
        services = list(dict.fromkeys(instance.service for instance in instances))
        missing = [key for service in services for key in KEYS[service] if not os.environ.get(key)]
        if missing:
            print(f"No key: set {' and '.join(missing)} first. Nothing was sent.")
            return 1
        client = {service: CLIENTS[service]() for service in services}
        print(f"At {args.per_minute:g} calls a minute, up to {len(work) * each / args.per_minute:.0f} minutes if your "
              "daily quota allows it. Ctrl-C stops it; what is recorded is kept.", flush=True)
    recorder = Recorder(client, args.per_minute)
    results, stopped, ended, behind = {}, [], None, []
    caught_up = False
    todo = list(enumerate(work, 1))
    while todo or behind:
        if not todo:
            # Every first step is recorded by now, so the code is asked about all of them at once, and those runs carry on.
            if client is None or caught_up or not code_catches_up(code):
                stopped += [f"{work[at - 1][0][0]}: tickets/clauses.jsonl is behind" for at, _ in behind]
                break
            todo, behind, caught_up = behind, [], True
        at, (name, ask) = todo.pop(0)
        label = name if isinstance(name, str) else name[0]
        try:
            got = results[name] = ask(recorder)
            if client:
                said = got.get("decision") or (", ".join(map(str, got.values())) if "problem" not in got
                                               else "send" if got["problem"] == "none" else got["problem"])
                print(f"  {at}/{len(work)}  {label}  {said}", flush=True)
        except Behind as why:
            behind.append((at, (name, ask)))
            if client:
                print(f"  {at}/{len(work)}  {label}  waits for the code's answer", flush=True)
        except Stopped as why:
            stopped.append(f"{label}: {why}")
            if client:
                print(f"  {at}/{len(work)}  {label}  skipped: {why}", flush=True)
        except Refused as refused:
            ended = ("A limit is still reached; the message above says which. If it is the daily one, run the "
                     "same command again tomorrow." if refused.args[0] == 429 else "The service is busy. Try again later.")
            break
        except KeyboardInterrupt:
            ended = "Stopped. Run the same command again to carry on."
            break
        except Exception as error:  # a refused key or no network: the rest would fail the same way
            ended = f"Stopped at {label}: {type(error).__name__}: {error}"
            break
    if client:
        print(f"\n{recorder.sent} calls sent, {recorder.calls} answered, {recorder.tokens:,} tokens.")
        if stopped:
            print(f"{len(stopped)} runs did not finish:\n  " + "\n  ".join(stopped[:10]))
        if ended:
            print(ended)
    score_them(results)
    return 1 if ended else 0


if __name__ == "__main__":
    sys.exit(main())

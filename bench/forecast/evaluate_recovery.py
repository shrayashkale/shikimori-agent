"""Compare new trials alongside the saved original build on the earlier eight tasks."""
import json
from pathlib import Path
import sys

from bench.forecast.compare import BUILDS, TASKS, validate
from bench.forecast.recovery import CASES

MEANING = tuple(f"meaning{n}" for n in range(len(CASES)))
SETTINGS = {"hour": ("time_12_24", "24"), "lock": ("lockscreen_sounds_enabled", "0")}


def collect(path):
    trials = json.loads(path.read_text())
    for suffix in ("", "-settings"):
        saved = path.with_name(f"2026-12-18-forecast{suffix}.json")
        trials.extend(row for row in json.loads(saved.read_text()) if row["build"] == "first")
    fixtures = [row for row in trials if row["id"] not in SETTINGS]
    index = validate(fixtures, TASKS + MEANING)
    for row in trials:
        b, t = row["build"], row["id"]
        if t not in SETTINGS:
            continue
        if (b, t) in index or b not in BUILDS:
            raise ValueError("Duplicate or unknown trial")
        key, expected = SETTINGS[t]
        check = dict(check=f"settings get system {key} ~ /^{expected}$/", got=expected, ok=True)
        correct = (row["checks"] == [check] and not row["stopped"] and
                   row["model_turns"] > 0 and (row["response_ms"] or 0) > 0)
        if correct != row["passed"] or row["apk"] != index[b, MEANING[0]]["apk"]:
            raise ValueError("Inconsistent setting check or build")
        index[b, t] = row
    for t in SETTINGS:
        if any((b, t) not in index for b in BUILDS):
            raise ValueError("Missing setting trial")
        if len({(index[b, t]["model"], index[b, t]["prompt"]) for b in BUILDS}) != 1:
            raise ValueError("Unmatched setting trials")
    return index


def report(index):
    for label, tasks in (("new", MEANING), ("previous", TASKS), ("settings", tuple(SETTINGS))):
        matched = [t for t in tasks if all(index[b, t]["passed"] for b in BUILDS)]
        times = []
        for b in BUILDS:
            rows = [index[b, t] for t in tasks]
            total = sum(index[b, t]["response_ms"] for t in matched)
            times.append(total)
            print(label, b, "passed", sum(r["passed"] for r in rows), "/", len(rows),
                  "turns", sum(r["model_turns"] for r in rows), "matched ms", total)
        if matched:
            print(label, len(matched), "matched, reductions vs original and previous",
                  *(f"{100 * (1 - times[-1] / old):.2f}%" for old in times[:-1]))


if __name__ == "__main__":
    report(collect(Path(sys.argv[1])))

"""Validate cold app evidence and calculate reductions on matched successes only."""
from pathlib import Path
import json
import sys

BUILDS = ("first", "before", "after")
TASKS = tuple(f"{mode}{n}" for n in range(2) for mode in ("restored", "compact", "delay"))


def validate(rows, tasks=TASKS):
    index = {(r["build"], r["id"]): r for r in rows}
    expected = {(b, t) for b in BUILDS for t in tasks}
    if set(index) != expected or len(rows) != len(expected):
        raise ValueError("Missing or duplicate trial")
    if len({r["apk"] for r in rows}) != len(BUILDS):
        raise ValueError("Expected three distinct app builds")
    for build in BUILDS:
        if len({index[build, t]["apk"] for t in tasks}) != 1:
            raise ValueError("Mixed builds")
    for task in tasks:
        triple = [index[b, task] for b in BUILDS]
        for field in ("prompt", "expected", "fixture", "package", "model"):
            if len({r[field] for r in triple}) != 1:
                raise ValueError(f"{task} has unmatched {field}")
        for r in triple:
            # The fixture appends *every* selection, including repeated identical taps.
            correct = (r["changes"] == [r["expected"]] and not r["stopped"]
                       and r["model_turns"] > 0 and (r["response_ms"] or 0) > 0)
            if correct != r["passed"]:
                raise ValueError(f"Inconsistent verdict in {task}")
    return index


def report(rows):
    index = validate(rows)
    for b in BUILDS:
        group = [index[b, t] for t in TASKS]
        print(b, sum(r["passed"] for r in group), "/", len(group),
              "turns", sum(r["model_turns"] for r in group))
    for base in BUILDS[:-1]:
        for prefix in ("", "restored", "compact", "delay"):
            tasks = [t for t in TASKS if t.startswith(prefix) and
                     index[base, t]["passed"] and index["after", t]["passed"]]
            if not tasks:
                print(base, prefix or "all", "no matched successes")
                continue
            old, new = [sum(index[b, t]["response_ms"] for t in tasks) for b in (base, "after")]
            print(base, prefix or "all", len(tasks), old, new, f"{100 * (1 - new / old):.2f}%")


if __name__ == "__main__":
    report(json.loads(Path(sys.argv[1]).read_text()))

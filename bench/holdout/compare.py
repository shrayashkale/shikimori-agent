"""Recompute paired summaries from independently graded holdout results."""
import csv
import json
from pathlib import Path
import statistics
import sys

CFG = json.loads(Path(__file__).with_name("tasks.json").read_text())
TASKS = [task["id"] for task in CFG["tasks"]]
BUILDS = ("base", "latest")


def read(path):
    data = {}
    hashes = {b: set() for b in BUILDS}
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            v, build = row["run"].split("-")
            task = row["task"]
            key = (v, task, build)
            template = CFG["tasks"][TASKS.index(task)]["prompt"]
            if (key in data or row["model"] != CFG["model"] or row["run"] not in CFG["order"]
                    or row["prompt"] != template.format(**CFG["variants"][v])
                    or row["verified"] not in ("yes", "no")
                    or len(row["apk_sha256"]) != 64
                    or (row["verified"] == "yes" and
                        (row["stopped"] or int(row["model_turns"]) < 1 or int(row["response_ms"]) <= 0))):
                raise ValueError(key)
            hashes[build].add(row["apk_sha256"])
            data[key] = row
    if any(len(s) != 1 for s in hashes.values()) or hashes["base"] == hashes["latest"]:
        raise ValueError("Unexpected APKs")
    if len(data) != len(CFG["order"]) * len(TASKS):
        raise ValueError("Incomplete paired runs")
    return [[data[v, t, b] for b in BUILDS] for v in CFG["variants"] for t in TASKS]


def report(label, pairs):
    if not pairs:
        print(label, "no pairs")
        return
    print(label, len(pairs), "pairs")
    for build, rows in zip(BUILDS, zip(*pairs)):
        print(build, "passed", sum(r["verified"] == "yes" for r in rows),
              "turns", sum(int(r["model_turns"]) for r in rows),
              "restarts", sum(int(r["restarts"]) for r in rows))
    for field in ("response_ms", "wall_s", "penalty_s"):
        def value(r):
            if field == "penalty_s":
                return CFG["cap_seconds"] if r["verified"] != "yes" else float(r["response_ms"])/1000
            return float(r[field]) if r[field] else None
        values = [[value(r) for r in pair] for pair in pairs]
        if any(None in p or min(p) <= 0 for p in values):
            print(field, "missing or nonpositive observations")
            continue
        a, b = map(sum, zip(*values))
        print(field, round(a, 3), round(b, 3), f"{100*(1-b/a):.2f}%", "faster", sum(x>y for x,y in values),
              "median paired reduction", f"{statistics.median(100*(1-y/x) for x,y in values):.2f}%")


if __name__ == "__main__":
    pairs = read(Path(sys.argv[1]))
    report("all (includes failures)", pairs)
    matched = [p for p in pairs if all(r["verified"] == "yes" for r in p)]
    report("both verified", matched)
    web = {task["id"] for task in CFG["tasks"] if task["category"] == "web"}
    report("both verified / native", [p for p in matched if p[0]["task"] not in web])
    report("both verified / Chrome", [p for p in matched if p[0]["task"] in web])
    report("both verified / omit first Chrome notice pair",
           [p for p in matched if (p[0]["run"], p[0]["task"]) != ("A-base", "lookup")])
    for v in CFG["variants"]:
        report("both verified "+v, [p for p in matched if p[0]["run"].startswith(v+"-")])
    for task in TASKS:
        report("both verified "+task, [p for p in matched if p[0]["task"] == task])

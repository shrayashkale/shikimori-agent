"""Validate variant pairing and summarize an exploration benchmark CSV. Run as a module from the repository root."""
import csv
import re
from pathlib import Path
import sys
from bench.branches.suite import tasks
from bench.explore.suite import tasks as fresh
from bench.holdout.compare import CFG, report


def pairs(path):
    with path.open(encoding="utf-8") as src:
        rows = list(csv.DictReader(src))
    index = {(r["run"], r["task"]): r for r in rows}
    builds = ("base", "latest")
    if len(rows) != len(index):
        raise ValueError("Duplicate measurement")
    if any(not re.fullmatch(r"[0-9a-f]{64}", r["apk_sha256"]) for r in rows):
        raise ValueError("Missing APK identity")
    hashes = [{r["apk_sha256"] for r in rows if r["run"].endswith("-" + build)} for build in builds]
    if any(len(h) != 1 for h in hashes) or hashes[0] == hashes[1]:
        raise ValueError("Different versions of the same build, or identical builds")
    result = {"holdout": [], "new": [], "fresh": []}
    for variant, values in CFG["variants"].items():
        for suite, definitions in [("holdout", CFG["tasks"]), ("new", tasks(variant)), ("fresh", fresh(variant))]:
            for spec in definitions:
                task = spec["id"]
                pair = [index.pop((variant + "-" + build, task)) for build in builds]
                for row in pair:
                    if (row["model"] != CFG["model"] or row["prompt"] != spec["prompt"].format(**values)
                            or row["verified"] not in ("yes", "no") or row["suite"] != suite):
                        raise ValueError((variant, task))
                    if row["verified"] == "yes" and (row["stopped"] or int(row["model_turns"]) < 1
                                                     or int(row["response_ms"]) < 1):
                        raise ValueError("A successful trial requires a model response")
                result[suite].append(pair)
    if index:
        raise ValueError("Unexpected measurements")
    return result


if __name__ == "__main__":
    groups = pairs(Path(sys.argv[1]))
    combined = sum(groups.values(), [])
    general = [p for p in combined if p[0]["task"] not in ("entry", "fork")]
    previous = groups["holdout"] + groups["new"]
    for name, group in [
        ("previous", previous), ("previous general", [p for p in previous if p in general]),
        ("fresh", groups["fresh"]), ("combined", combined), ("general", general),
        ("general without hall", [p for p in general if p[0]["task"] != "hall"]),
        ("fixture", [p for p in combined if p not in general]),
    ]:
        report(name + " / all", group)
        matched = [pair for pair in group if all(row["verified"] == "yes" for row in pair)]
        report(name + " / both verified", matched)
        for v in CFG["variants"]:
            report(name + " / both verified / " + v, [p for p in matched if p[0]["run"].startswith(v + "-")])

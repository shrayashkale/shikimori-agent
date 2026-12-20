"""Validate variant pairing and summarize a branching benchmark CSV. Run as a module from the repository root."""
import csv
from pathlib import Path
import sys
from bench.branches.suite import tasks
from bench.holdout.compare import CFG, report


def pairs(path):
    with path.open(encoding="utf-8") as src:
        rows = list(csv.DictReader(src))
    index = {(r["run"], r["task"]): r for r in rows}
    builds = ("base", "latest")
    if len(rows) != len(index):
        raise ValueError("Duplicate measurement")
    hashes = [{r["apk_sha256"] for r in rows if r["run"].endswith("-" + build)} for build in builds]
    if any(len(h) != 1 for h in hashes) or hashes[0] == hashes[1]:
        raise ValueError("Different versions of the same build, or identical builds")
    result = {"holdout": [], "new": []}
    for variant, values in CFG["variants"].items():
        for suite, definitions in [("holdout", CFG["tasks"]), ("new", tasks(variant))]:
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
    for name, group in [*groups.items(), ("combined", groups["holdout"] + groups["new"])]:
        report(name + " / all", group)
        matched = [pair for pair in group if all(row["verified"] == "yes" for row in pair)]
        report(name + " / both verified", matched)
        for v in CFG["variants"]:
            report(name + " / both verified / " + v, [p for p in matched if p[0]["run"].startswith(v + "-")])

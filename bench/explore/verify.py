"""Cross-check CSV, timing logs, app state and browser interactions. Review stopwatch images separately."""
import json
from pathlib import Path
import sys

from bench.explore.compare import pairs
from bench.explore.suite import ROOMS, VARIANTS
from bench.holdout.compare import CFG


def require(condition, tag, task):
    if not condition:
        raise ValueError(f"Inconsistent evidence for {tag}/{task}")


def verify(csv):
    index = {(r["run"], r["task"]): r for group in pairs(csv).values() for p in group for r in p}
    folder = csv.with_suffix("")
    for tag in CFG["order"]:
        v = tag.split("-")[0]
        case = CFG["variants"][v]
        for record in json.loads((folder / (tag + ".json")).read_text()):
            task = record["task"]
            row = index.pop((tag, task))
            ev = record["evidence"]
            reply = record["reply"] or ""
            passed = row["verified"] == "yes"

            def check(condition):
                require(condition, tag, task)

            check(all(str(record[k] if record[k] is not None else "") == val for k, val in row.items()))
            for field in ("model_ms", "tool_ms", "settle_ms", "restarts", "launch_overlap_ms"):
                total = sum(step.get(field) or 0 for step in record["timings"])
                check(total == record["overlap_ms" if field == "launch_overlap_ms" else field])
            if "checks" in ev:
                check(passed == (all(c["ok"] for c in ev["checks"]) and not record["stopped"]))
            if task == "files":
                check(len(ev["after"]) == 3 and all(line.startswith(ev["before_sha256"]) for line in ev["after"]))
                if passed:
                    check(case["code"] in reply and "com.google.android.documentsui" in ev["observed_apps"])
                    check(any(case["code"] in line for line in ev["seen"]))
            if task == "watch":
                check(len(ev["captures"]) == 2)
                for i, name in enumerate(ev["captures"]):
                    check(name == f"{tag}-watch{i}.png" and (folder / name).read_bytes().startswith(b"\x89PNG"))
            if task == "patch" and passed:
                check("15" in reply and "2024" in reply and "com.android.settings" in ev["observed_apps"])
            if task not in ("lookup", "cart", "hall", "view") or not passed:
                continue
            events = ev["events"]
            actual = [e for e in events if e["row"] is not None]
            check(actual and actual[-1]["result"] in ev["dom"][1])
            if task == "lookup":
                check(case["platform"] in reply and all(case["platform"] in e["result"] for e in actual))
            elif task == "cart":
                idx = 1 if v == "A" else 0
                check(str(case["total"]) in reply.replace(",", ""))
                check(events[0]["counts"] == [1, 1, 1] and actual[-1]["counts"][idx] == 3)
                check(all(n == 1 for e in events for i, n in enumerate(e["counts"]) if i != idx))
            else:
                idx, name, mode = VARIANTS[v]
                if task == "hall":
                    check(ROOMS[idx] in reply and all(e["row"] == idx and e["result"] == "강의실 " + ROOMS[idx] for e in actual))
                else:
                    check(len(actual) == 2 and all(e["row"] == (3 if v == "A" else 2) for e in actual))
                    check(actual[-1]["result"] == f"{name} 모음 · {mode}")
    if index:
        raise ValueError("Missing evidence")


if __name__ == "__main__":
    verify(Path(sys.argv[1]))
    print("CSV and evidence agree")

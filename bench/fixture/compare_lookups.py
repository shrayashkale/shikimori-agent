"""Compare complete paired runs. Include misses and handoffs in the primary time totals."""
import argparse
import csv
import json
from pathlib import Path

from .lookups import CASES
from .measure_lookups import verify


def read_run(root):
    rows = []
    for i, (name, prompt, *_) in enumerate(CASES):
        for phase in ("first", "repeat"):
            task = f"{i}-{phase}"
            data = json.loads((root / (task + ".json")).read_text())
            result = json.loads((root / task / "result.json").read_text())
            if data["name"] != name or result["prompt"] != prompt or result["id"] != task:
                raise ValueError(f"Different task or prompt in {root}/{task}")
            tips, routes = map(int, data["history"])
            if phase == "first" and (tips or routes):
                raise ValueError(f"First visit has stored history in {root}/{task}")
            value, = result["facts"].values()
            value = value.strip()
            ok, reports = verify(value, result["reply"], result["cards"])
            if ok != data["correct"] or result["response_ms"] != data["ms"] or value != data["value"]:
                raise ValueError(f"Evidence mismatch in {root}/{task}")
            if phase == "repeat" and ok and value == rows[-1]["observed"]:
                raise ValueError(f"Repeated answer cannot exclude a stale result in {root}/{task}")
            timings = result["timings"]
            rows.append(dict(
                build=root.name, task=task, app=name, phase=phase, tips=tips, routes=routes,
                navigation=data.get("navigation_before"), correct=int(ok), observed=value if value.isdigit() else "",
                reported=" ".join(reports), app_ms=result["response_ms"], host_s=result["wall_s"],
                turns=result["model_turns"], first_transport=timings[0]["transport"] if timings else None,
                tools=" ".join(data["tools"]),
                **{key: sum(t[key] or 0 for t in timings) for key in ("model_ms", "tool_ms", "settle_ms")},
            ))
    return rows


def summarize(rows):
    return {phase: {key: sum(r[key] for r in rows if phase == "all" or r["phase"] == phase)
                    for key in ("app_ms", "host_s", "turns", "correct", "model_ms", "tool_ms", "settle_ms")}
            for phase in ("first", "repeat", "all")}


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("baseline", type=Path)
    cli.add_argument("candidates", type=Path, nargs="+")
    cli.add_argument("--csv", type=Path)
    args = cli.parse_args()
    rows = read_run(args.baseline)
    reference = summarize(rows)
    for root in args.candidates:
        trial = read_run(root)
        rows.extend(trial)
        for phase, stats in summarize(trial).items():
            before = reference[phase]
            reduction = 100 * (1 - stats["app_ms"] / before["app_ms"])
            target = reduction >= 50 and stats["correct"] >= before["correct"]
            print(root.name, phase, f"{reduction:.2f}% reduction", f"target={target}", stats)
    if args.csv:
        with args.csv.open("w", encoding="utf-8", newline="") as out:
            writer = csv.DictWriter(out, fieldnames=rows[0].keys(), lineterminator="\n")
            writer.writeheader()
            writer.writerows(rows)


if __name__ == "__main__":
    main()

"""Paired first-use and repeat measurements, disposable emulator only."""
from pathlib import Path
import json
import os
import re
import shlex
import sys
from bench import run
from .lookups import CASES, package


def sql(query):
    return run.adb("shell", "run-as com.phoneuse sqlite3 databases/chat.db " + shlex.quote(query), check=True).strip()


def verify(number, reply, cards):
    reported = re.findall(r"(?<!\d)\d{6}(?!\d)", re.sub(r"[,\s]", "", reply or ""))
    return number.isdigit() and reported == [number] and not cards, reported


def measure(directory, dest):
    if not os.environ.get("ANDROID_SERIAL", "").startswith("emulator-") or run.shell("getprop ro.kernel.qemu") != "1":
        raise RuntimeError("Use a disposable test emulator")
    dest.mkdir(parents=True, exist_ok=False)
    if sql("select count(*) from app_routes") != "0":
        raise RuntimeError("Use an isolated profile with no existing routes")
    for i, (name, prompt, *_) in enumerate(CASES):
        pkg = package(i)
        if run.shell("pm path "+pkg) or sql(f"select count(*) from app_tips where package='{pkg}'") != "0":
            raise RuntimeError("Use a clean fixture")
        run.adb("install", str(directory/(pkg+".apk")), check=True)
        cmd = "run-as "+pkg+" cat files/seen"
        try:
            for phase in ("first", "repeat"):
                counts = sql(f"select count(*) from app_tips where package='{pkg}';select count(*) from app_routes;"
                             f"select count(*) from app_tips where package='{pkg}' and task like '@navigation/%'").splitlines()
                tid = f"{i}-{phase}"
                task = dict(id=tid, category="fixture", difficulty=2, prompt=prompt, confirm="decline",
                            setup=["pm clear "+pkg], facts=[cmd])
                result = run.run_task(task, str(dest), False, model="gpt-6.1-terra", skip_chrome_reset=True)
                number = result["facts"][cmd].strip()
                ok, reported = verify(number, result["reply"], result["cards"])
                data = dict(task=tid, name=name, phase=phase, correct=ok, value=number, reports=reported,
                            history=counts[:2], navigation_before=int(counts[2]), ms=result["response_ms"], host=result["wall_s"],
                            tools=[t["tool"] for t in result["timings"]])
                print(data, flush=True)
                (dest/(tid+".json")).write_text(json.dumps(data))
        finally:
            run.adb("uninstall", pkg)
            sql(f"delete from app_tips where package='{pkg}';delete from app_routes where outline like '%{pkg}%' or outline like '%{name}%';")


if __name__ == "__main__":
    measure(Path(sys.argv[1]), Path(sys.argv[2]))

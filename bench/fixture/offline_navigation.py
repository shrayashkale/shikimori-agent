"""Run on an isolated disposable emulator with both debug APKs and lookups A/B installed.

Only the two generated fixture packages are launched. Rebind the test service after
instrumentation restarts the process. Never log the generated answer or menu data.
"""
import json
import os
from pathlib import Path
import subprocess
import sys
import time


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=30).strip()


def services(value):
    adb("shell", "settings", "put", "secure", "enabled_accessibility_services", value)


def trial(fixture, memory, prefetch, gap, seed=False):
    package = "org.example.verifiedlookup" + fixture
    adb("shell", "am", "force-stop", package)
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(.25)
    services("null")
    command = ["adb", "shell", "am", "instrument", "-w", "-e", "fixture", fixture,
               "-e", "memory", str(memory), "-e", "prefetch", str(prefetch),
               "-e", "gap", str(gap), "-e", "seed", str(int(seed)),
               "com.phoneuse.test/com.phoneuse.bench.OfflineNavigationBench"]
    with subprocess.Popen(command, stdout=subprocess.PIPE, text=True) as task:
        time.sleep(.7)
        services("com.phoneuse/.service.PhoneUseAccessibilityService")
        adb("shell", "settings", "put", "secure", "accessibility_enabled", "1")
        result, _ = task.communicate(timeout=25)
    report = result.split("report=", 1)[1].splitlines()[0]
    row = json.loads(report)
    oracle = adb("shell", "run-as", package, "cat", "files/seen")
    path = json.loads(row.pop("path"))
    row["ok"] = (oracle.isdigit() and len(oracle) == 6 and row.pop("answer") == oracle
                 and path["pkg"] == package and len(path["targets"]) == 3 and row["turns"] == 1)
    row.pop("answer", None)
    return dict(row, fixture=fixture, gap=gap, memory=memory, prefetch=prefetch)


def main(dest, gaps):
    if not os.getenv("ANDROID_SERIAL", "").startswith("emulator-") or adb("shell", "getprop", "ro.kernel.qemu") != "1":
        raise RuntimeError("Requires an isolated emulator")
    if adb("shell", "settings", "get", "secure", "enabled_accessibility_services") not in ("", "null"):
        raise RuntimeError("Use a disposable emulator without other services")
    try:
        with Path(dest).open("x") as out:
            for fixture in "ab":
                if not trial(fixture, 0, 0, 800, seed=True)["ok"]:
                    raise RuntimeError("Failed to learn fixture path")
            for i, gap in enumerate(gaps):
                for fixture in "ab":
                    order = [(0, 0), (1, 0), (1, 1), (0, 1)]
                    if (i + (fixture == "b")) % 2:
                        order.reverse()
                    for m, p in order:
                        row = trial(fixture, m, p, gap)
                        print(json.dumps(dict(row, round=i)), file=out, flush=True)
    finally:
        services("null")
        adb("shell", "settings", "put", "secure", "accessibility_enabled", "0")


if __name__ == "__main__":
    main(sys.argv[1], list(map(int, sys.argv[2:])) or [800, 550, 1000, 800])

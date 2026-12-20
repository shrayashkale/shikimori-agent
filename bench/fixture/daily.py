"""Offline Android smoke test. Use a disposable DailyCheck AVD, with Chrome onboarding
complete and both debug APKs installed. Run python -m bench.fixture.daily <output.json>.
This script does not invoke any model, open the login flow, or grant confirmations.
"""
import json
import os
from pathlib import Path
import random
import subprocess
import sys
import tempfile
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
import time

from .build import HERE, MANIFEST, PACKAGE, build_apk

DRAFT = "org.example.dailyfixture"
RUNNER = "com.phoneuse.test/com.phoneuse.bench.DailyBench"
SERVICE = "com.phoneuse/.service.PhoneUseAccessibilityService"


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=40).strip()


def service(enabled):
    adb("shell", "settings", "put", "secure", "enabled_accessibility_services", SERVICE if enabled else "null")
    adb("shell", "settings", "put", "secure", "accessibility_enabled", str(int(enabled)))


def run(mode, topic=None):
    command = ["shell", "am", "instrument", "-w", "-e", "mode", mode]
    if topic is not None:
        command += ["-e", "topic", str(topic)]
    service(False)
    with subprocess.Popen(["adb", *command, RUNNER], stdout=subprocess.PIPE, text=True) as task:
        if mode not in ("context", "restart"):
            time.sleep(.7)
            service(True)
        try:
            for line in task.stdout:
                if "checkpoint=" in line:
                    row = json.loads(line.split("checkpoint=", 1)[1])
                    adb("shell", "am", "force-stop", "com.phoneuse")
                    return row
                if "report=" in line:
                    row = json.loads(line.split("report=", 1)[1])
                    if "error" in row:
                        raise RuntimeError((mode, row))
                    return row
            raise RuntimeError("No report for " + mode)
        finally:
            task.wait(timeout=10)


def transfer(site, port):
    adb("shell", "am", "force-stop", DRAFT)
    adb("shell", "run-as", DRAFT, "rm", "-f", "files/events")
    code = str(random.randrange(100000, 1000000))
    page = site / (code + ".html")
    page.write_text('<meta name="viewport" content="width=device-width"><h1>Shuttle pickup</h1>'
                    f'<p>Platform {code}</p>')
    adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d",
        f"http://127.0.0.1:{port}/{page.name}", "com.android.chrome")
    time.sleep(1.5)
    row = run("transfer")

    def saved_once():
        return adb("shell", "run-as", DRAFT, "cat", "files/events") == "draft " + code

    row["once"] = saved_once()
    for phase in ("restart", "again"):
        row[phase] = run("restart", row["id"])
        row[phase]["once"] = saved_once()
    return row


def main(dest):
    if not os.environ.get("ANDROID_SERIAL", "").startswith("emulator-") or adb("emu", "avd", "name").splitlines()[0] != "DailyCheck":
        raise RuntimeError("Requires a disposable DailyCheck emulator")
    if adb("shell", "settings", "get", "secure", "enabled_accessibility_services") not in ("", "null"):
        raise RuntimeError("Use a clean test profile")
    with tempfile.TemporaryDirectory() as root:
        site = Path(root) / "site"
        site.mkdir()
        if not adb("shell", "pm", "path", DRAFT):
            manifest = MANIFEST.replace(PACKAGE, DRAFT).replace("Atlas Lab", "Daily Draft").replace(".Atlas", ".Draft")
            apk = Path(root) / "draft.apk"
            build_apk(apk, DRAFT, manifest, HERE / "Draft.java", [])
            adb("install", "--no-incremental", str(apk))
        with ThreadingHTTPServer(("127.0.0.1", 0), partial(SimpleHTTPRequestHandler, directory=str(site))) as http:
            Thread(target=http.serve_forever, daemon=True).start()
            port = http.server_port
            adb("reverse", "--no-rebind", f"tcp:{port}", f"tcp:{port}")
            try:
                out = {"context": run("context"), "steer": run("steer")}
                out["attempts"] = [transfer(site, port) for _ in range(3)]
                out["stock"] = []
                for i in range(4):
                    if i % 2 == 0:
                        adb("shell", "am", "start", "-a", "android.intent.action.SHOW_ALARMS", "com.google.android.deskclock")
                        time.sleep(.6)
                    adb("shell", "input", "keyevent", "HOME")
                    out["stock"].append(run("stock"))
                dest.write_text(json.dumps(out, indent=2) + "\n")
                steering = out["steer"]
                ok = (out["context"]["historyIntact"] and steering["finished"] and steering["received"]
                      and not steering["originalLaunched"]
                      and all(x["display"] and x["stopwatch"] and not x["alreadyRunning"] for x in out["stock"])
                      and all(x["once"] and x["stale"] == "TargetMissing" and x["refused"] == "DELETE"
                              and all(x[p]["marked"] and x[p]["once"] and x[p]["thirdParty"] and x[p]["rows"] == 2
                                      for p in ("restart", "again")) for x in out["attempts"]))
                if not ok:
                    raise SystemExit("Daily checks failed. Inspect the report.")
            finally:
                service(False)
                adb("reverse", "--remove", f"tcp:{port}")
                http.shutdown()


if __name__ == "__main__":
    main(Path(sys.argv[1]))

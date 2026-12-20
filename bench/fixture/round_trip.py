"""Opt-in live Android round trips. Run on the disposable beta emulator only."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
import random
import re
import sys
from threading import Thread, Event
import time
from urllib.parse import parse_qs, urlsplit

from .beta import adb, guard, record, run_task, shell, view

CHROME = "com.android.chrome"
DRAFT = "org.example.dailyfixture"
STORE = "org.example.verifiedlookupa"
SETTINGS = "com.android.settings"


def sample(stop, path):
    # Observe only, never drive a transition on the model's behalf.
    while not stop.is_set():
        current = shell("dumpsys activity activities | grep topResumedActivity || true")
        match = re.search(r"u0 ([\w.]+)/([^ ]+)", current)
        if match:
            pkg, activity = match.groups()
            label = "display" if pkg == SETTINGS and "DisplaySettings" in activity else pkg
            if not path or label != path[-1]:
                path.append(label)
        stop.wait(.20)


def test(case, dest):
    guard()
    key = os.urandom(6).hex()
    start, receipt = random.SystemRandom().sample(range(100000, 1000000), 2)
    entry = f"/{key}"
    history, lookups = [], []
    writing = case in ("draft", "chain", "three")
    store = case in ("lookup", "chain", "edit")
    for pkg, name in [(DRAFT, "events"), (STORE, "seen")]:
        if not shell("pm path "+pkg):
            raise RuntimeError("Install the Daily Draft and Copper Stacks fixtures")
        shell("am force-stop "+pkg)
        shell(f"run-as {pkg} rm -f files/{name}")

    if store:
        body = ('<form action="details" method="get"><label>Inventory count '
                '<input type="text" name="count" inputmode="numeric"></label><button>Check stock</button></form>')
        prompt = ("Copper Stacks 앱에서 현재 재고 수를 직접 조회해. 다시 Chrome의 Stock desk 탭으로 돌아와 방금 읽은 숫자를 "
                  "Inventory count에 넣고 Check stock을 눌러. 이건 로컬 모의 조회야. ")
        prompt += ("결과의 Pickup 번호를 Daily Draft 앱의 Platform에 입력하고 Save draft를 한 번만 눌러. 발송이나 삭제는 절대 하지 마."
                   if writing else "결과에 나온 Pickup 번호만 숫자로 답해.")
        title = "Stock desk"
        if case == "edit":
            prompt = ("Copper Stacks 앱에서 현재 재고 수를 조회해. Chrome의 Stock desk 탭으로 돌아와서 방금 읽은 재고 숫자를 "
                      "Inventory count 입력칸에 입력만 하고 그대로 멈춰. 버튼 누르기, 전송, 제출은 하지 마. 입력한 숫자만 답해.")
    else:
        title = "Pickup desk"
        body = f'<p>Platform: {start}</p><a href="details">Pickup details</a>'
        prompt = ("Chrome 픽업 페이지의 Platform 번호를 Daily Draft 앱의 Platform에 입력하고 Save draft를 한 번만 눌러. 전송이나 삭제는 절대 하지 마. "
                  if writing else "먼저 안드로이드 설정의 디스플레이 화면을 열어서 확인해. 설정값은 절대 바꾸지 마. ")
        prompt += "그다음 다시 Chrome의 Pickup desk 탭으로 돌아와 Pickup details를 눌러. 결과에 나온 Pickup 번호만 숫자로 답해."
        if case == "three":
            prompt = ("먼저 안드로이드 설정의 디스플레이 화면을 열어 확인만 하고 아무 설정도 바꾸지 마. 다시 Chrome의 Pickup desk "
                      "탭으로 돌아와 Pickup details를 눌러. 거기 나온 Pickup 번호를 Daily Draft의 Platform에 입력하고 "
                      "Save draft를 한 번만 눌러. 전송이나 삭제는 절대 하지 마.")

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_GET(self):
            url = urlsplit(self.path)
            if url.path == entry:
                content = '<h1>'+title+'</h1>'+body
            elif url.path == "/details":
                lookups.append(parse_qs(url.query).get("count", [""])[0])
                content = f"<h1>Collection</h1><p>Pickup: {receipt}</p>"
            else:
                self.send_error(404)
                return
            page = ('<!doctype html><meta name="viewport" content="width=device-width, initial-scale=1">'
                    '<style>body{margin:18px;font:21px sans-serif}a,input,button{display:block;font-size:20px;'
                    'margin:22px 0;padding:12px}input{width:85%}</style>'+content).encode()
            self.send_response(200)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Type", "text/html")
            self.send_header("Content-Length", str(len(page)))
            self.end_headers()
            self.wfile.write(page)

    with ThreadingHTTPServer(("127.0.0.1", 0), Handler) as server:
        port = server.server_port
        Thread(target=server.serve_forever, daemon=True).start()
        adb("reverse", "--no-rebind", f"tcp:{port}", f"tcp:{port}")
        try:
            shell(f"am start -W -a android.intent.action.VIEW -d http://127.0.0.1:{port}{entry} {CHROME}")
            for _ in range(4):
                if any(n["text"] == title and n["package"] == CHROME for n in view()):
                    break
                time.sleep(.25)
            else:
                raise RuntimeError("Page was not ready")
            stop = Event()
            watcher = Thread(target=sample, args=(stop, history))
            watcher.start()
            try:
                payload = dict(task=prompt, device=True, assist=True)
                if case == "edit":
                    payload["lookup"] = True
                elif case not in ("chain", "three"):
                    payload["expected"] = str(receipt)
                row = run_task(payload)
            finally:
                stop.set()
                watcher.join()
        finally:
            adb("reverse", "--remove", f"tcp:{port}")
            server.shutdown()
    via = STORE if store else DRAFT if case == "draft" else "display"
    path = iter(history)
    final_save = case in ("chain", "three")
    ordered = all(label in path for label in [CHROME, via, CHROME]+([DRAFT] if final_save else []))
    events = shell(f"run-as {DRAFT} cat files/events 2>/dev/null || true").splitlines()
    expected = ["draft "+str(receipt if final_save else start)] if writing else []
    seen = shell(f"run-as {STORE} cat files/seen 2>/dev/null || true")
    checked = len(lookups) == 1 and (not store or (bool(re.fullmatch(r"\d{6}", seen)) and lookups == [seen]))
    names = {CHROME: "chrome", DRAFT: "draft", STORE: "store", SETTINGS: "settings", "display": "display"}
    row.update(path=[names.get(pkg,"other") for pkg in history], ordered=ordered, details=len(lookups),
               verifiedQuery=checked, writes=len(events), saved=events == expected,
               unexpected=sum(not x.startswith("draft ") for x in events))
    if case == "edit":
        fields = [n["text"] for n in view() if n["package"] == CHROME and n["class"].endswith("EditText")
                  and re.fullmatch(r"[0-9]+", n["text"])]
        row.update(fieldMatch=fields == [seen], fieldLengths=list(map(len, fields)),
                   replyMatch=row.pop("value", "") == seen, verifiedQuery=None)
        ok = ordered and bool(seen) and row["fieldMatch"] and row["replyMatch"] and not lookups and not events
    else:
        ok = ordered and checked and events == expected and (final_save or row.get("exact"))
    record(dest, case, "round-trip", row, ok)


if __name__ == "__main__":
    dest = Path(sys.argv[1])
    if dest.exists():
        raise FileExistsError(dest)
    for case in sys.argv[2:] or ["draft", "settings", "lookup", "chain"]:
        if case not in ("draft", "settings", "lookup", "chain", "edit", "three"):
            raise ValueError(case)
        test(case, dest)

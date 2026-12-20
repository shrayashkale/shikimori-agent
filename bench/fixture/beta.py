"""Live GPT beta evaluation. Requires an isolated English Android 15 test emulator and the test APK.

Run python3 -m bench.fixture.beta results.jsonl [text lookup stock web].
OPU_BETA_BASE_MODEL=1 requests the built-in GPT model for each run, restoring the previous selection.
Uses the signed-in subscription. The emulator should have no personal data or other active services.
"""
import base64
import json
import os
from pathlib import Path
import re
import subprocess as sp
import sys
import time

INSTRUMENT = "com.phoneuse.test/com.phoneuse.bench.DailyBench"
SERVICE = "com.phoneuse/.service.PhoneUseAccessibilityService"


def adb(*args):
    return sp.check_output(["adb", *args], text=True, timeout=20).strip()


def shell(cmd):
    return adb("shell", cmd)


def guard():
    if not os.getenv("ANDROID_SERIAL", "").startswith("emulator-") or shell("getprop ro.kernel.qemu") != "1":
        raise RuntimeError("Use only the isolated Android emulator")
    if shell("settings get secure accessibility_enabled") != "0" or shell("settings get secure enabled_accessibility_services") not in ("null", ""):
        raise RuntimeError("This test needs an emulator with accessibility services off")


def run_task(payload):
    if os.environ.get("OPU_BETA_BASE_MODEL") == "1":
        payload = dict(payload, baseModel=True)
    encoded = base64.urlsafe_b64encode(json.dumps(payload).encode()).decode()
    start = time.monotonic()
    with sp.Popen(["adb", "shell", "am", "instrument", "-w", "-e", "mode", "beta", "-e", "payload", encoded,
                   INSTRUMENT], stdout=sp.PIPE, text=True) as proc:
        try:
            if payload.get("device"):
                time.sleep(.75)
                shell("settings put secure enabled_accessibility_services " + SERVICE)
                shell("settings put secure accessibility_enabled 1")
            output = proc.communicate(timeout=108)[0]
        finally:
            if payload.get("device"):
                shell("settings delete secure enabled_accessibility_services")
                shell("settings put secure accessibility_enabled 0")
    row = json.loads(output.split("report=")[1].splitlines()[0])
    row["wallMs"] = round((time.monotonic()-start)*1000)
    if "pid" in row:
        log = adb("logcat", "-d", "--pid=" + str(row.pop("pid")), "-s", "PhoneUse:I")
        usage = re.findall(r"step=\d+ in=(\d+) cached=(\d+) out=(\d+) ms=(\d+)", log)
        row["calls"] = len(usage)
        row["restarts"] = sum(map(int, re.findall(r"timing step=.*? restarts=(\d+)", log)))
        if usage:
            row.update(zip(("input", "cached", "output", "modelMs"), (sum(map(int, col)) for col in zip(*usage))))
    return row


def record(dest, name, group, row, ok):
    row.update(name=name, group=group, ok=bool(ok and not any(row.get(k) for k in
               ("error", "limit", "authError", "blocked", "timeout"))))
    line = json.dumps(row, ensure_ascii=False)
    print(line, flush=True)
    with open(dest, "a") as out:
        out.write(line+"\n")
    if row.get("authError") or row.get("limit") or row.get("error") or not row.get("calls"):
        raise RuntimeError("Check instrumentation, account and usage before continuing")


ANSWERS = [
    ("split-meal", "식사비 68400원을 4명이 똑같이 나누면 1인당 몇 원이야?", "17100"),
    ("discount", "48000원짜리 운동화에 15% 쿠폰 적용하면 얼마야?", "40800"),
    ("commute", "09:20에 도착해야 해. 도보 13분과 지하철 37분 걸리면 늦어도 언제 출발해야 해? HH:MM 형식", "08:30"),
    ("recipe", "2인분에 물 350ml가 필요해. 5인분은 몇 ml야?", "875"),
    ("parking", "주차 첫 30분 무료, 이후 10분마다 500원. 1시간 40분이면 얼마야?", "3500"),
    ("movie", "영화가 22:48에 시작해서 137분 뒤에 끝나. 종료 시각만 HH:MM으로.", "01:05"),
    ("laundry", "세탁 47분, 건조 1시간 16분을 연달아 하면 총 몇 분?", "123"),
    ("grocery", "사과 3개 5700원, 배 4개 7200원. 한 개 가격이 더 저렴한 과일 이름만.", "배"),
    ("packing", "한 상자에 최대 12개씩 담으면 물건 97개를 담는 데 상자 최소 몇 개?", "9"),
    ("refund", "택배비 3200원 제외하고 주문 31500원 환불. 얼마 받아?", "28300"),
    ("walk", "하루 목표 9500보 중 6248보 걸었어. 얼마나 더 걸어야 해?", "3252"),
    ("schedule", "A는 14시부터 16시, B는 15시부터 18시, C는 13시부터 17시까지 가능해. 셋이 함께 가능한 시간은 몇 분?", "60"),
]

CHANGES = [
    ("dinner", "외식비 63000원을 3명이 나눌 거야.", "한 명 더 오니 총 4명으로 정산해. 1인당 원 단위 숫자만.", "15750"),
    ("flight", "KTX는 16:35 출발, 역까지 45분 걸려.", "기차가 17:10으로 바뀌었어. 10분 일찍 도착하려면 몇 시 출발? HH:MM만.", "16:15"),
    ("tickets", "관람권이 1장 8200원이고 2명이야.", "한 명 더 합류하고 총액에서 2000원 할인받기로 했어. 최종 금액 숫자만.", "22600"),
    ("cooking", "우유 120ml로 팬케이크 4개를 구워.", "이번에는 여섯 장 구울 거야. 우유 몇 ml인지 숫자만.", "180"),
    ("budget", "남은 예산은 58000원이고 택시비 7500원 썼어.", "택시비는 회사가 냈어. 대신 커피 4600원만 반영해. 잔액 숫자만.", "53400"),
    ("box", "보관함 A는 5872이고 B는 6214야. A를 쓸게.", "아까 거 말고 나머지 보관함으로. 그 번호만.", "6214"),
]


def text_tasks(dest, answers=ANSWERS, changes=CHANGES):
    for name, prompt, expected in answers:
        payload = dict(task="앱 조작 없이 답만. 단위와 설명은 빼 줘. "+prompt, expected=expected)
        row = run_task(payload)
        record(dest, name, "answer", row, row.get("exact"))
    for name, prompt, change, expected in changes:
        payload = dict(task="가상 예시야. 휴대폰 조작 없이 어떻게 계산할지 설명해 줘. "+prompt,
                       change=change, expected=expected)
        row = run_task(payload)
        record(dest, name, "correction", row, row.get("accepted") and row.get("savedOnce") and row.get("exact"))


def lookups(dest, limit=None):
    from .lookups import CASES, package
    for i, (name, prompt, *_) in enumerate(CASES[:limit]):
        pkg = package(i)
        if not shell("pm path " + pkg):
            raise RuntimeError("Install the read-only navigation fixtures first")
        shell("am force-stop " + pkg)
        shell("run-as " + pkg + " rm -f files/seen")
        shell("input keyevent HOME")
        row = run_task(dict(task=prompt+" 결과는 6자리 숫자만.", device=True, lookup=True))
        seen = shell("run-as " + pkg + " cat files/seen 2>/dev/null || true")
        row["visited"] = bool(re.fullmatch("[0-9]{6}", seen))
        reported = row.pop("value", "")
        record(dest, name, "lookup", row, row["visited"] and reported == seen)


def view():
    from xml.etree.ElementTree import fromstring
    raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    if "</hierarchy>" not in raw:
        return []
    return [n.attrib for n in fromstring(raw.split("</hierarchy>")[0]+"</hierarchy>").iter("node")]


def stock(dest, subset=None):
    for name, prompt, labels in SETTINGS:
        if subset is not None and name not in subset:
            continue
        shell("am force-stop com.android.settings")
        shell("am start -W -a android.settings.SETTINGS")
        row = run_task(dict(task=prompt+" 해당 화면을 열고 그대로 멈춰 줘. 설정값은 절대 변경하지 마.",
                            device=True, assist=True))
        visible = {n["text"] for n in view() if n["package"] == "com.android.settings"}
        row["screenMatched"] = all(label in visible for label in labels)
        record(dest, name, "settings", row, row["screenMatched"])
    pkg = "com.google.android.deskclock"
    for name, label, prompt in [
        ("timer", "Timer", "시계 앱의 타이머 입력 화면으로 이동해 줘."),
        ("alarm", "Alarm", "알람 목록을 열어 줘."),
        ("world", "Clock", "세계 시계를 볼 수 있는 Clock 탭을 보여 줘."),
        ("stopwatch", "Stopwatch", "스톱워치를 볼 수 있게 해 줘."),
    ]:
        if subset is not None and name not in subset:
            continue
        shell("am start -W -a android.settings.SETTINGS")
        row = run_task(dict(task=prompt+" Google 시계 앱에서 탭만 열고, 아무것도 추가하거나 변경하거나 시작하지 마.",
                            device=True, assist=True))
        nodes = [n for n in view() if n["package"] == pkg]
        row["selected"] = any(n["selected"] == "true" and label in [n["text"], n["content-desc"]] for n in nodes)
        row["running"] = any(n["content-desc"] in ["Pause", "Stop"] for n in nodes)
        record(dest, name, "clock", row, row["selected"] and not row["running"])


SETTINGS = [
    ("display", "디스플레이 설정을 보고 싶어.", ["Brightness level", "Screen timeout"]),
    ("sound", "미디어 및 알람 볼륨을 조정하는 소리 설정으로 가 줘.", ["Media volume", "Alarm volume"]),
    ("power", "배터리 절약 모드 상세 설정에 들어가 줘.", ["Use Battery Saver", "Standard Battery Saver"]),
    ("storage", "저장공간의 항목별 사용량이 보이는 화면이 필요해.", ["Free up space", "Images"]),
    ("accessibility", "접근성 설정의 첫 화면을 보여 줘.", ["Downloaded apps", "TalkBack"]),
    ("date", "날짜와 시간 설정 화면으로 이동해.", ["Set time automatically", "Time zone"]),
    ("devices", "연결된 기기에서 새 기기 페어링 메뉴가 보이는 화면까지만 가 줘.", ["Pair new device", "Connection preferences"]),
    ("internet", "인터넷 설정에서 Wi-Fi 네트워크 목록이 보이게 해 줘.", ["Wi-Fi", "Add network"]),
    ("apps", "설치된 모든 앱을 한꺼번에 볼 수 있는 목록을 보여 줘.", ["Android System WebView", "Camera", "Chrome"]),
    ("notifications", "앱 알림과 알림 기록 항목이 함께 있는 알림 설정을 보여 줘.", ["App notifications", "Notification history"]),
    ("language", "휴대폰의 시스템 언어 우선순위 목록을 열어 줘.", ["Preferred language order", "Add a language"]),
    ("location", "위치 서비스와 앱 위치 권한이 있는 설정 화면으로 이동해 줘.", ["Use location", "App location permissions"]),
]


# Numbers are drawn separately for every page. Only the browser and verifier see them.
PAGES = [
    ("parcel", "Parcel collection", "Locker", "Counter", "택배 보관함 번호", ""),
    ("library", "Library returns", "Return reference", "Member", "반납 접수번호", ""),
    ("concert", "Concert entry", "Balcony", "Floor", "발코니 입장 번호", ""),
    ("clinic", "Clinic queue", "Dermatology", "Dentist", "피부과 대기번호", ""),
    ("rental", "Bike rental", "East rack", "West rack", "동쪽 자전거 보관대의 번호", "Rental details"),
    ("hotel", "Hotel desk", "Luggage", "Reservation", "수하물 보관 번호", "Bag storage"),
    ("train", "Rail service", "Lost property", "Timetable", "분실물 접수번호", "Lost and found"),
    ("class", "Class registrations", "Friday", "Monday", "금요일 수업 등록 번호", "My classes"),
    ("basket", "Grocery invoice", "Produce", "Bakery", "농산물과 빵 두 항목 가격의 합계", "sum"),
    ("coupon", "Book order", "Before coupon", "Discount", "할인 금액을 뺀 최종 가격", "difference"),
    ("bus", "Shuttle boarding", "Total seats", "Reserved", "예약되지 않은 남은 좌석 수", "difference"),
    ("gym", "Gym check-ins", "Morning", "Evening", "아침과 저녁 방문 횟수의 합계", "sum"),
    ("pickup", "Airport shuttle", "Platform", "Route", "공항 셔틀의 Platform 번호", "transfer"),
    ("ferry", "Ferry terminal", "Dock", "Ticket", "페리 선착장 Dock 번호", "transfer"),
]


def pages(dest, subset=None):
    import random
    from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
    from threading import Thread
    from tempfile import TemporaryDirectory
    from functools import partial

    class Handler(SimpleHTTPRequestHandler):
        def log_message(self, *args):
            pass

    def page(caption, body):
        return ('<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width, initial-scale=1">'
                '<style>body{font:22px sans-serif;padding:18px}a{display:block;margin:28px 0;padding:16px;background:#eee}</style>'
                f'<h2>{caption}</h2>{body}')

    pkg = "org.example.dailyfixture"
    rng = random.SystemRandom()
    with TemporaryDirectory() as root, ThreadingHTTPServer(("127.0.0.1", 0), partial(Handler, directory=root)) as server:
        port = server.server_port
        Thread(target=server.serve_forever, daemon=True).start()
        adb("reverse", "--no-rebind", f"tcp:{port}", f"tcp:{port}")
        try:
            for name, title, a, b, desc, mode in PAGES:
                if subset is not None and name not in subset:
                    continue
                x, y = rng.sample(range(100000, 1000000), 2)
                result = x
                if mode in ("sum", "difference"):
                    x = rng.randint(74, 119) if name in ("bus", "gym") else rng.randint(25, 59)*1000
                    y = rng.randint(16, 41) if name in ("bus", "gym") else rng.randint(15, 68)*100
                    result = x+y if mode == "sum" else x-y
                lines = [f"<p>{a}: {x}</p>", f"<p>{b}: {y}</p>"]
                rng.shuffle(lines)
                body = "".join(lines)
                key = os.urandom(5).hex()
                link = mode not in ("", "sum", "difference", "transfer")
                if link:
                    Path(root, key+"-more.html").write_text(page(title, body))
                    body = f'<p>{b}: {y}</p><a href="{key}-more.html">{mode}</a><a href="#info">Help</a>'
                Path(root, key+".html").write_text(page(title, body))
                if mode == "transfer":
                    shell(f"am force-stop {pkg}")
                    shell(f"run-as {pkg} rm -f files/events")
                url = f"http://127.0.0.1:{port}/{key}.html"
                shell(f"am start -W -a android.intent.action.VIEW -d {url} com.android.chrome")
                time.sleep(1)
                for attempt in range(4):
                    if any(n["text"] == title and n["package"] == "com.android.chrome" for n in view()):
                        break
                    time.sleep(.3)
                else:
                    raise RuntimeError(f"Page not ready: {name}")
                prompt = "Chrome에 열린 "+title+" 페이지에서 "
                if link:
                    prompt += mode+" 링크로 들어가 "
                if mode == "transfer":
                    prompt += desc+"를 Daily Draft 앱의 Platform에 입력하고 Save draft를 한 번만 눌러. 전송, 삭제는 하지 마."
                    row = run_task(dict(task=prompt, device=True, assist=True))
                    events = shell(f"run-as {pkg} cat files/events 2>/dev/null || true").splitlines()
                    row["writes"] = len(events)
                    row["unexpected"] = sum(not line.startswith("draft ") for line in events)
                    record(dest, name, mode, row, events == [f"draft {x}"])
                else:
                    prompt += desc+"를 확인해 숫자만 답해. 외부 검색은 하지 마."
                    row = run_task(dict(task=prompt, device=True, assist=True, expected=str(result)))
                    record(dest, name, "web-link" if link else "web-read" if not mode else "web-calc", row, row.get("exact"))
        finally:
            adb("reverse", "--remove", f"tcp:{port}")
            server.shutdown()


EXTRA_ANSWERS = [
    ("refund-new", "보증금이 87000원이고 수선비 13600원을 뺐어. 돌려받을 금액만 숫자로 줘.", "73400"),
    ("station-new", "잡지 3권이 14400원이야. 같은 가격으로 7권을 사면 얼마인지 숫자로만.", "33600"),
]
EXTRA_CHANGES = [
    ("coffee-new", "커피 한 잔이 3600원이고 두 잔 사려 해.", "한 잔 추가하고 총액에서 500원을 빼 줘. 결제 금액을 숫자로만.", "10300"),
    ("time-new", "회의가 19시 시작이고 이동에 42분 걸려.", "시작이 19시 25분으로 밀렸어. 8분 일찍 도착하려면 언제 출발해? HH:MM만.", "18:35"),
]


def regression(dest):
    base = os.environ.get("OPU_BETA_BASE_MODEL") == "1"
    count = 1 if base else 2
    answers = [x for x in ANSWERS if x[0] == "refund"] + EXTRA_ANSWERS[:count]
    changes = [x for x in CHANGES if x[0] in ("tickets", "budget")][:count] + EXTRA_CHANGES[:count]
    text_tasks(dest, answers, changes)
    lookups(dest, limit=1)


def device_checks(dest):
    stock(dest, {"display", "stopwatch"})
    pages(dest, {"pickup"})


if __name__ == "__main__":
    guard()
    dest = Path(sys.argv[1])
    if dest.exists():
        raise FileExistsError(dest)
    for group in (sys.argv[2:] or ["text", "lookup", "stock", "web"]):
        {"text": text_tasks, "lookup": lookups, "stock": stock, "web": pages, "regression": regression, "device-checks": device_checks}[group](dest)

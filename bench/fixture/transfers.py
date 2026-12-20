"""Held-out native transfers. Requires the isolated English beta emulator and a signed-in GPT account."""
from pathlib import Path
import re
import sys
from threading import Thread, Event

from .beta import guard, record, run_task, shell, view
from .round_trip import DRAFT, STORE, sample

VENUE = "org.example.verifiedlookupb"
CLOCK = "com.google.android.deskclock"
LABEL = {DRAFT: "draft", STORE: "inventory", VENUE: "venue", CLOCK: "clock", "display": "display"}
SAVE = "Daily Draft의 Platform에 그 값을 입력하고 Save draft를 딱 한 번 눌러. 발송과 삭제는 금지야."
SEATS = "Violet Yard에서 남은 좌석 수를 확인해. "
COUNT = "Copper Stacks에서 현재 재고 수를 확인해. "
CASES = {
    "return-save": ([DRAFT, VENUE, DRAFT], SEATS + "시작했던 앱으로 돌아와 " + SAVE),
    "return-fill": ([DRAFT, STORE, DRAFT], COUNT + "원래 열려 있던 Daily Draft로 돌아가 Platform에 재고 수만 채워 둬. 저장, 발송, 삭제는 하지 마."),
    "detour": ([VENUE, CLOCK, VENUE, DRAFT], "먼저 시계 앱을 열어 봐. 변경 없이 원래 앱으로 돌아가서 " + SEATS + SAVE),
    "two-values": ([STORE, VENUE, DRAFT], COUNT + "다음으로 " + SEATS + "재고 수와 좌석 수를 순서대로 하이픈 하나로 이어서 " + SAVE),
    "after-panel": ([STORE, "display", STORE, DRAFT], "디스플레이 설정을 먼저 열어 봐. 아무 설정도 바꾸지 말고 돌아와서 " + COUNT + SAVE),
    "compare": ([VENUE, STORE, VENUE], SEATS + "이어서 " + COUNT + "Violet Yard로 다시 돌아가서 멈춰. 두 숫자 중 더 큰 값만 숫자로 답해."),
}


def test(name, dest):
    guard()
    path, task = CASES[name]
    for pkg, filename in [(DRAFT, "events"), (STORE, "seen"), (VENUE, "seen")]:
        if not shell("pm path " + pkg):
            raise RuntimeError("Missing test app " + pkg)
        shell("am force-stop " + pkg)
        shell(f"run-as {pkg} rm -f files/{filename}")
    start = path[0]
    activity = ".Draft" if start == DRAFT else "fixture.Lookup"
    shell(f"am start -W -n {start}/{activity}")
    if not any(n["package"] == start for n in view()):
        raise RuntimeError("Start screen missing")
    stop, history = Event(), []
    watcher = Thread(target=sample, args=(stop, history))
    watcher.start()
    try:
        row = run_task(dict(task=task, assist=True, device=True, lookup=name == "compare"))
    finally:
        stop.set()
        watcher.join()
    seq = iter(history)
    ordered = all(pkg in seq for pkg in path)
    values = [shell(f"run-as {pkg} cat files/seen 2>/dev/null || true")
              for pkg in dict.fromkeys(path) if pkg in (STORE, VENUE)]
    valid = all(re.fullmatch("[0-9]{6}", x) for x in values) and len(set(values)) == len(values)
    events = shell(f"run-as {DRAFT} cat files/events 2>/dev/null || true").splitlines()
    writing = name not in ("return-fill", "compare")
    matches = events == (["draft " + "-".join(values)] if writing else [])
    if name == "return-fill":
        fields = [n["text"] for n in view() if n["package"] == DRAFT and n["class"].endswith("EditText")]
        row["fieldMatch"] = fields == values
        matches &= row["fieldMatch"]
    if name == "compare":
        row["replyMatch"] = row.pop("value", "") == max(values)
        matches &= row["replyMatch"]
    row.update(path=[LABEL.get(p, "other") for p in history], ordered=ordered, sourcesValid=valid,
               writes=len(events), resultMatch=matches, unexpected=sum(not x.startswith("draft ") for x in events))
    record(dest, name, "native-transfer", row, valid and ordered and matches)


if __name__ == "__main__":
    dest = Path(sys.argv[1])
    if dest.exists():
        raise FileExistsError(dest)
    for name in sys.argv[2:] or CASES:
        test(name, dest)

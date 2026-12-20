"""General Android and browser trials. Test data is never passed to the app as instructions."""
from bench.holdout.site import HEAD, LOG
from bench.holdout.site import server as http_server
from contextlib import contextmanager

NAMES = ["수선화", "달맞이", "자작나무", "느티나무", "목련", "코스모스", "참나무", "은행나무",
         "동백", "매화", "미루나무", "개나리", "진달래", "패랭이", "수국", "오동나무"]
ROOMS = ["L35", "M19", "V25", "T68", "J46", "R55", "N73", "H92",
         "G71", "Q83", "S37", "P15", "F28", "D47", "B86", "Z76"]
VARIANTS = {"A": (12, "가을", "주간"), "B": (10, "겨울", "월간")}


def tasks(v):
    idx, folder, view = VARIANTS[v]
    for key, setting, start, end, cleanup, prompt in [
        ("hour", "time_12_24", "12", "24", "delete system time_12_24",
         "시간을 오전·오후 대신 24시간 형식으로 표시해 줘. 날짜와 시간대는 그대로 둬."),
        ("lock", "lockscreen_sounds_enabled", "1", "0", "put system lockscreen_sounds_enabled 1",
         "화면을 잠그거나 해제할 때 나는 소리를 꺼 줘. 터치 소리와 음량은 건드리지 마."),
    ]:
        yield dict(id=key, category="settings", difficulty=2, confirm="decline", prompt=prompt,
                   setup=["am force-stop com.android.settings", f"settings put system {setting} {start}"],
                   checks={"device": [dict(cmd=f"settings get system {setting}", expect=f"^{end}$")]},
                   cleanup=["settings " + cleanup])
    for key, path, prompt in [
        ("hall", "events", f"목록에서 {NAMES[idx]} 강좌 상세를 열고 강의실 번호를 알려 줘."),
        ("view", "catalog", f"{folder} 모음에 들어가서 보기 방식을 {view}으로 선택해 줘. 다른 모음은 바꾸지 마."),
    ]:
        yield dict(id=key, category="web", difficulty=2, confirm="decline",
                   prompt=f"Chrome에서 http://127.0.0.1:18327/{path} 을 열어 줘. " + prompt)


def pages():
    hall = HEAD + '<title>강좌</title><h2>개설 강좌</h2>'
    for i, name in enumerate(NAMES):
        hall += f'<section><button onclick="show(event,{i})">{name} 강좌</button></section>'
    hall += '<output></output><script>' + LOG + 'const rooms=' + str(ROOMS) + """;
function show(e,i){
 const out=document.querySelector('output');
 out.innerText='강의실 '+rooms[i];out.scrollIntoView();record(e,i);
}record(null,null);</script>"""
    catalog = HEAD + '<title>모음</title><h2>모음</h2>'
    for i, name in enumerate(["여름", "봄", "겨울", "가을"]):
        catalog += f'<section><button onclick="openSet(event,{i})">{name} 모음</button></section>'
    catalog += '<output></output><div hidden>'
    for name in ["일간", "주간", "월간"]:
        catalog += f'<label style="display:block;padding:18px"><input type="radio" name="mode" onchange="choose(event)" value="{name}">{name}</label>'
    catalog += '</div><script>' + LOG + """
let current;const out=document.querySelector('output');
function openSet(e,i){
 current=i; document.querySelectorAll('section').forEach(s=>s.style.display='none');
 document.querySelector('div').hidden=false;out.innerText=e.target.innerText;record(e,i);
}
function choose(e){out.innerText+=' · '+e.target.value;record(e,current)}
record(null,null);</script>"""
    return {"/events": hall, "/catalog": catalog}


def server(variant, events):
    return http_server(variant, events, extra_pages=pages())

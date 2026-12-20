#!/usr/bin/env python3
"""Draws the README illustrations in 4 languages, light and dark. The hero is animated.

    python3 docs/media/readme/build.py            # all images
    python3 docs/media/readme/build.py hero-en    # names starting with hero-en

Needs Google Chrome (set CHROME to its path if it is elsewhere), the Pretendard font, cwebp and img2webp.
The hero also gets a still, hero-still-*, for readers who turned motion off.
These are illustrations, not screenshots. Real captures of the app sit next to them as app-*, made by captures.py.
Colours and fonts live in THEMES and FONTS, the words in TEXT. The character matches ui/theme/Buddy.kt.
"""
import html, math, os, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

OUT = Path(__file__).resolve().parent
CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")

# Colours follow the app's theme (ui/theme/Theme.kt). Blue is only for the agent and what it did.
THEMES = {
    "light": dict(bg="linear-gradient(155deg,#CFE0FF 0%,#EEF1FA 52%,#FFE9DC 100%)", ink="#0F1216", card="#FFFFFF", line="transparent",
                  shadow="0 14px 34px rgba(38,58,120,.13)", blue="#3D5CFF", bubble="#3555F5", sub="#616875", button="#111419", on_button="#FFFFFF",
                  sky="linear-gradient(150deg,#BFE3FF,#E4F3FF 60%,#FFEBD9)", road="rgba(255,255,255,.85)"),
    "dark": dict(bg="radial-gradient(120% 120% at 12% 0%,#26305C 0%,#17191E 58%,#2A211F 100%)", ink="#F4F5F7", card="#2A2E37", line="#3D4350",
                 shadow="0 0 0 transparent", blue="#6E88FF", bubble="#4159F0", sub="#9AA2AF", button="#F4F5F7", on_button="#0B0C0F",
                 sky="linear-gradient(150deg,#0E2B4A,#14202F 60%,#2A2320)", road="rgba(255,255,255,.07)"),
}
FONTS = {
    "en": "'Pretendard'", "ko": "'Pretendard'",
    "ja": "'Pretendard JP','Hiragino Sans'", "zh": "'Hiragino Sans GB','PingFang SC'",
}

TEXT = {
    "en": dict(
        hero=["Say it.", "Your phone", "does it."], say="Set me up for bed", done="All set",
        rows=["Dark mode", "Do Not Disturb", "Brightness", "6:40 AM"],
        prices=("Compare\nAirPods Pro 3 prices", "A price table with links"),
        bigger=("Make it all bigger\nfor my dad", "Largest text and display"), glyph="Aa",
        sunset=("Set an alarm\n30 minutes before sunset", "Sunset checked, alarm set"),
        routines=["When I get to work,", "go silent"], skydive="Zoom in over there", download="Download for Android"),
    "ko": dict(
        hero=["말만 하세요.", "폰이 움직여요."], say="자기 전 세팅해 줘", done="다 됐어요",
        rows=["다크 모드", "방해 금지", "밝기", "오전 6:40"],
        prices=("에어팟 프로 3\n가격 비교해 줘", "링크가 달린 가격표"),
        bigger=("아버지 폰이야.\n다 크게 해 줘", "글자도 화면도 최대로"), glyph="가",
        sunset=("해 지기 30분 전에\n알람 맞춰 줘", "일몰 확인, 알람 설정"),
        routines=["회사에 도착하면", "무음으로"], skydive="저기 좀 확대해 줘", download="안드로이드용 내려받기"),
    "ja": dict(
        hero=["話すだけで、", "スマホが動く。"], say="寝る準備をして", done="できました",
        rows=["ダークモード", "サイレント", "明るさ", "午前 6:40"],
        prices=("AirPods Pro 3 の\n価格を比べて", "リンク付きの価格表"),
        bigger=("父のスマホだから\n全部大きくして", "文字も画面も最大に"), glyph="あ",
        sunset=("日没の30分前に\nアラームをかけて", "日没を調べて設定"),
        routines=["会社に着いたら", "消音にして"], skydive="そこを拡大して", download="Android 版をダウンロード"),
    "zh": dict(
        hero=["说一声，", "手机就动起来。"], say="帮我准备睡觉", done="都好了",
        rows=["深色模式", "勿扰模式", "亮度", "早上 6:40"],
        prices=("比一比\nAirPods Pro 3 的价格", "带链接的价格表"),
        bigger=("这是给爸爸用的，\n全部调大", "字体和显示都最大"), glyph="字",
        sunset=("日落前 30 分钟\n设个闹钟", "查好日落，设好闹钟"),
        routines=["一到公司", "就调成静音"], skydive="把那边放大", download="下载 Android 版"),
}

# 24x24 line icons, drawn for this file.
ICONS = {
    "moon": '<path d="M20 14.2A8.3 8.3 0 1 1 9.8 4a6.6 6.6 0 0 0 10.2 10.2Z"/>',
    "quiet": '<circle cx="12" cy="12" r="8.4"/><path d="M8 12h8"/>',
    "sun": '<circle cx="12" cy="12" r="3.8"/><path d="M12 3v1.8M12 19.2V21M3 12h1.8M19.2 12H21M5.6 5.6l1.3 1.3M17.1 17.1l1.3 1.3M18.4 5.6l-1.3 1.3M6.9 17.1l-1.3 1.3"/>',
    "alarm": '<circle cx="12" cy="13" r="7.2"/><path d="M12 9.2V13l2.6 1.8M4.2 6.6 7 4.2M19.8 6.6 17 4.2"/>',
    "pin": '<path d="M12 21s6.8-6 6.8-11.2A6.8 6.8 0 0 0 5.2 9.8C5.2 15 12 21 12 21Z"/><circle cx="12" cy="9.8" r="2.3"/>',
    "bell": '<path d="M6 16.6V11a6 6 0 0 1 12 0v5.6l1.4 1.2H4.6ZM10.2 20.4h3.6"/>',
    "down": '<path d="M12 4v11.4M7 10.8l5 5 5-5M5 20h14"/>',
    "store": '<path d="M4.4 9.4 5.8 4.6h12.4l1.4 4.8M5.6 12v7.6h12.8V12M4.4 9.4a2.5 2.5 0 0 0 5 0 2.6 2.6 0 0 0 5.2 0 2.5 2.5 0 0 0 5 0"/>',
    "clock": '<circle cx="12" cy="12" r="8.4"/><path d="M12 7.4V12l3 2"/>',
    "calendar": '<path d="M4.4 6.4h15.2v13H4.4ZM4.4 10.6h15.2M8.4 4v3.6M15.6 4v3.6"/>',
    "headphones": '<path d="M4.6 17v-4.4a7.4 7.4 0 0 1 14.8 0V17M4.6 14h3v5.2h-3ZM16.4 14h3v5.2h-3Z"/>',
    "mute": '<path d="M6 16.6V11a6 6 0 0 1 9.6-4.8M18 10.6v6l1.4 1.2H8.4M10.2 20.4h3.6M4.6 4.6l14.8 14.8"/>',
    "mic": '<rect x="9" y="3.6" width="6" height="10.8" rx="3"/><path d="M5.6 11.6a6.4 6.4 0 0 0 12.8 0M12 18v2.6"/>',
    "check": '<path d="m5.4 12.6 4.2 4.2 9-9.4"/>',
}


def icon(name, size, color="#fff", width=1.9):
    return (f'<svg viewBox="0 0 24 24" width="{size}" height="{size}" fill="none" stroke="{color}" '
            f'stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round">{ICONS[name]}</svg>')


TONES = {  # light, mid, deep, warm, side button, face top, face bottom
    "blue": ("#9CC4FF", "#4F74FF", "#2B3FE0", "#FFB38A", "#2436BE", "#0E1230", "#1B2358"),
    "sky": ("#F2FAFF", "#9BD8FF", "#3F9DFF", "#FFE0C2", "#2E86E6", "#0B2440", "#15406B"),
}


def buddy(mood, x, y, s, look=(0, 0), tilt=0, tone="blue"):
    """The app's character, with the proportions of drawBuddy in ui/theme/Buddy.kt."""
    c1, c2, c3, warm, nub, f1, f2 = TONES[tone]
    w, h = s * .80, s * .94
    left, top, r = (s - w) / 2, (s - h) / 2, w * .40
    fx, fy, fw, fh = left + w * .125, top + h * .17, w * .75, h * .56
    cx, cy = fx + fw / 2 + look[0] * fw * .085, fy + fh / 2 + look[1] * fh * .13
    gap, ew, eh = fw * .215, fw * .165, fh * .46
    body = f'x="{left}" y="{top}" width="{w}" height="{h}" rx="{r}"'
    eyes = ""
    for side in (-1, 1):
        ex = cx + side * gap
        if mood == "happy":
            eyes += (f'<path d="M{ex - ew * .85} {cy + eh * .2}Q{ex} {cy - eh * .62} {ex + ew * .85} {cy + eh * .2}" fill="none" '
                     f'stroke="#fff" stroke-width="{ew * .62}" stroke-linecap="round"/>')
        else:
            pw, ph = (ew * 1.08, eh * 1.12) if mood == "asking" else (ew * .96, eh * 1.3) if mood == "listening" else (ew, eh * (.82 if mood == "working" else 1))
            eyes += f'<rect x="{ex - pw / 2}" y="{cy - ph / 2}" width="{pw}" height="{ph}" rx="{pw / 2}" fill="#fff"/>'
    return (f'<svg class="buddy" style="left:{x}px;top:{y}px" width="{s}" height="{s}" viewBox="0 0 {s} {s}"><defs>'
            f'<linearGradient id="b" gradientUnits="userSpaceOnUse" x1="{left}" y1="{top}" x2="{left + w * .85}" y2="{top + h}">'
            f'<stop offset="0" stop-color="{c1}"/><stop offset=".5" stop-color="{c2}"/><stop offset="1" stop-color="{c3}"/></linearGradient>'
            f'<radialGradient id="w"><stop offset="0" stop-color="{warm}" stop-opacity=".9"/><stop offset="1" stop-color="{warm}" stop-opacity="0"/></radialGradient>'
            f'<radialGradient id="l"><stop offset="0" stop-color="#fff" stop-opacity=".75"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>'
            f'<linearGradient id="f" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{f1}"/><stop offset="1" stop-color="{f2}"/></linearGradient>'
            f'<clipPath id="bodyclip"><rect {body}/></clipPath></defs><g transform="rotate({tilt} {s / 2} {s * .62})">'
            f'<rect x="{left + w - s * .02}" y="{top + h * .34}" width="{s * .055}" height="{h * .19}" rx="{s * .0275}" fill="{nub}"/>'
            f'<rect {body} fill="url(#b)"/><g clip-path="url(#bodyclip)">'
            f'<circle cx="{left + w * .86}" cy="{top + h * 1.02}" r="{w * .62}" fill="url(#w)"/>'
            f'<circle cx="{left + w * .24}" cy="{top + h * .07}" r="{w * .44}" fill="url(#l)"/></g>'
            f'<rect x="{fx}" y="{fy}" width="{fw}" height="{fh}" rx="{w * .27}" fill="url(#f)"/>{eyes}</g></svg>')


def tile(name, x, y, size, done=False):
    badge = ""
    if done:
        b = size * .34
        badge = f'<i class="badge" style="width:{b}px;height:{b}px">{icon("check", b * .66, "#fff", 3)}</i>'
    return (f'<div class="tile" style="left:{x}px;top:{y}px;width:{size}px;height:{size}px;border-radius:{size * .29}px">'
            f'{icon(name, size * .5, "var(--ink)")}{badge}</div>')


def lines(rows, size, cls="h"):
    return f'<div class="{cls}" style="font-size:{size}px">' + "<br>".join(html.escape(r) for r in rows) + "</div>"


def ease(t, start, length):
    """0 before start, 1 after start + length, smooth in between."""
    p = min(1, max(0, (t - start) / length))
    return p * p * (3 - 2 * p)


def mix(a, b, p):
    """Two #RRGGBB colours mixed."""
    pair = [(int(a[i:i + 2], 16), int(b[i:i + 2], 16)) for i in (1, 3, 5)]
    return "#" + "".join(f"{round(u + (v - u) * p):02X}" for u, v in pair)


def cursor(x, y, press=0, size=74):
    """Where the agent is touching: a blue dot, with a ring that spreads on a tap."""
    ring = f'<i class="ring" style="left:{x}px;top:{y}px;width:{size * (1 + press * 1.3)}px;height:{size * (1 + press * 1.3)}px;opacity:{(1 - press) * .8}"></i>' if 0 < press < 1 else ""
    k = size * (1 - .16 * math.sin(math.pi * press))
    return ring + f'<i class="cursor" style="left:{x}px;top:{y}px;width:{k}px;height:{k}px"></i>'


# The hero: one request, then the phone changes by itself. Times are in seconds.
TAPS = [(1.35, 1409, 261), (2.45, 1409, 431), (3.5, 1440, 601), (5.0, 1409, 771)]
DONE, END = 5.5, 8.6


def hero(t, lang, at=END):
    size = {"en": 132, "ko": 136, "ja": 130, "zh": 124}[lang]
    px, pw = 930, 600
    dark = ease(at, 1.5, .4)
    level = 1 - .86 * ease(at, 3.6, .8)
    on = [dark, ease(at, 2.6, .2), 0, ease(at, 5.15, .2)]
    paper, card, ink = mix("#FFFFFF", "#101216", dark), mix("#F1F3F7", "#22252C", dark), mix("#0F1216", "#F4F5F7", dark)
    rows = ""
    for i, (name, label) in enumerate(zip(["moon", "quiet", "sun", "alarm"], t["rows"])):
        y = 110 + i * 170
        if i == 2:
            rows += (f'<div class="row" style="top:{y}px;background:{card}">{icon(name, 52, ink, 2)}<div class="bar" style="background:{mix("#D5DAE3", "#3A404B", dark)}">'
                     f'<u style="width:{level * 100}%"></u><b style="left:{level * 100}%"></b></div></div>')
        else:
            p = on[i]
            rows += (f'<div class="row" style="top:{y}px;background:{card}">{icon(name, 52, ink, 2)}<span style="color:{ink}">{html.escape(label)}</span>'
                     f'<div class="switch" style="background:{mix(mix("#C9CFDA", "#454B57", dark), "#3D5CFF", p)}"><b style="left:{6 + 48 * p}px"></b></div></div>')
    phone = (f'<div class="phone" style="left:{px}px;top:64px;width:{pw}px;background:{paper}"><i class="lens" style="background:{mix("#0F1216", "#000000", dark)}"></i>{rows}</div>')
    # the cursor leaves the character, visits each control and drags the brightness down
    x, y, press = 900.0, 800.0, 0
    for k, (when, tx, ty) in enumerate(TAPS):
        p = ease(at, when - .55, .5)
        if k == 3:
            x = 1440 - 325 * ease(at, 3.6, .8)
        x, y = x + (tx - x) * p, y + (ty - y) * p
        if k != 2 and when <= at <= when + .36:
            press = (at - when) / .36
    show = ease(at, .75, .15) * (1 - ease(at, DONE - .05, .2))
    done = ease(at, DONE, .3)
    mood = "happy" if at >= DONE else "working" if at > .8 else "listening"
    look = (0, 0) if at >= DONE or at <= .8 else (.95, [-.9, -.5, 0, .5][sum(at > when + .4 for when, _, _ in TAPS[:3])])
    hop = 22 * math.sin(math.pi * min(1, max(0, (at - DONE) / .42)))
    return (1600, 900, lines(t["hero"], size, "h top") + f'<div class="say" style="right:{1600 - 884}px;top:{530 if lang == "en" else 420}px"><span>{html.escape(t["say"])}</span></div>'
            + buddy(mood, 50, 590 - hop, 290, look, -3 if at >= DONE else 2)
            + f'<div class="reply" style="left:348px;top:{716 + 24 * (1 - done)}px;opacity:{done}"><i>{icon("check", 40, "#fff", 3.2)}</i>{html.escape(t["done"])}</div>'
            + phone + f'<div style="opacity:{show}">{cursor(x, y, press)}</div>')


def story(say, result, scene, mood="happy"):
    """One request from top to bottom: what you say, what it does, what you get."""
    return (800, 1000, f'<div class="say" style="right:44px;top:44px"><span class="small">{html.escape(say).replace(chr(10), "<br>")}</span></div>' + scene
            + buddy(mood, 22, 800, 180, tilt=-3) + f'<div class="reply small" style="left:204px;top:846px">{html.escape(result)}</div>')


def trail(d):
    return (f'<svg class="trail" width="800" height="1000" viewBox="0 0 800 1000"><path d="{d}" fill="none" stroke="var(--blue)" stroke-width="9" '
            f'stroke-linecap="round" stroke-dasharray="1 25"/></svg>')


def prices(t, lang):
    cards = ""
    for i, (x, y, r, w) in enumerate([(44, 330, -4, 118), (292, 396, 2, 148), (540, 330, 5, 92)]):
        tag = f'<i class="badge" style="width:74px;height:74px;right:-20px;top:-20px">{icon("check", 48, "#fff", 3)}</i>' if i == 2 else ""
        cards += (f'<div class="shop" style="left:{x}px;top:{y}px;transform:rotate({r}deg)">{icon("store", 104, "var(--ink)")}'
                  f'<u style="width:150px"></u><b style="width:{w}px;background:{"var(--blue)" if i == 2 else "var(--sub)"}"></b>{tag}</div>')
    return story(*t["prices"], trail("M150 690C230 790 340 780 400 742S560 800 640 690") + cards + cursor(640, 700, 0, 66))


def bigger(t, lang):
    g = html.escape(t["glyph"])
    return story(*t["bigger"], f'<div class="glyph" style="left:60px;top:520px;font-size:96px;opacity:.45">{g}</div>'
                 f'<div class="glyph" style="right:50px;top:292px;font-size:{330 if lang == "en" else 340}px">{g}</div>'
                 '<div class="track"><u></u></div>' + cursor(728, 744, 0, 78))


def sunset(t, lang):
    sky = ('<svg class="trail" width="800" height="1000" viewBox="0 0 800 1000"><path d="M70 640A250 250 0 0 1 540 560" fill="none" stroke="var(--sub)" stroke-width="7" '
           'stroke-linecap="round" stroke-dasharray="1 22"/><path d="M50 700H420" stroke="var(--ink)" stroke-width="8" stroke-linecap="round"/>'
           '<path d="M150 697a92 92 0 0 1 184 0Z" fill="#FF9A4D"/><path d="M242 560v-34M136 602l-24-24M348 602l24-24" stroke="#FF9A4D" stroke-width="12" stroke-linecap="round"/></svg>')
    return story(*t["sunset"], sky + trail("M440 660C470 640 480 620 500 600") + tile("alarm", 500, 440, 250, True) + cursor(716, 690, 0, 70))


def models(t, lang):
    names = ["ChatGPT", "Claude", "Gemini", "Grok", "OpenRouter", "Ollama"]
    pills = "".join(f'<div class="pill{" on" if i == 0 else ""}" style="left:{620 + i % 2 * 462}px;top:{70 + i // 2 * 162}px">{n}'
                    + (f'<i>{icon("check", 40, "#fff", 3.2)}</i>' if i == 0 else "") + '</div>' for i, n in enumerate(names))
    return 1600, 600, buddy("thinking", 110, 84, 430, (.9, -.35), 4) + pills


def routines(t, lang):
    size = {"en": 106, "ko": 124, "ja": 112, "zh": 124}[lang]
    marks = "".join(f'<div class="tile{" on" if n == "pin" else ""}" style="left:{70 + i * 172}px;top:392px;width:142px;height:142px;border-radius:42px">'
                    f'{icon(n, 74, "#fff" if n == "pin" else "var(--ink)")}</div>' for i, n in enumerate(["clock", "pin", "bell", "headphones", "calendar"]))
    return (1600, 600, f'<div class="h" style="left:70px;top:62px;font-size:{size}px"><span style="color:var(--sub)">{html.escape(t["routines"][0])}</span><br>{html.escape(t["routines"][1])}</div>'
            + marks + buddy("working", 1100, 120, 400, (.1, .6), 4) + tile("mute", 1372, 64, 160, True))


def skydive(t, lang):
    roads = ('<svg class="trail" width="1600" height="600" viewBox="0 0 1600 600"><g fill="none" stroke="var(--road)" stroke-linecap="round"><path d="M-20 130 620 40 1000 220 1640 90" stroke-width="30"/>'
             '<path d="M240-20 340 300 220 640M900-20 980 640M-20 470 560 400 1180 500 1640 400M1330-20 1270 640" stroke-width="22"/></g>'
             '<circle cx="1010" cy="366" r="140" fill="none" stroke="#FFD84D" stroke-width="15" stroke-dasharray="820 60" stroke-linecap="round" transform="rotate(-70 1010 366)"/></svg>')
    return (1600, 600, f'<div class="sky"></div>{roads}<div class="place">{icon("pin", 128, "var(--ink)", 1.9)}</div>' + buddy("listening", 90, 120, 390, (.9, -.1), tone="sky")
            + f'<div class="say" style="right:70px;top:56px"><span class="voice">{icon("mic", 64, "#fff", 2.1)}{html.escape(t["skydive"])}</span></div>')


def download(t, lang):
    w = {"en": 560, "ko": 560, "ja": 640, "zh": 470}[lang]
    return w, 112, f'<div class="btn">{icon("down", 46, "var(--on_button)", 2.4)}<span>{html.escape(t["download"])}</span></div>'


CSS = """
*{margin:0;box-sizing:border-box}html,body{background:transparent;overflow:hidden}
.c{position:relative;overflow:hidden;background:var(--bg);color:var(--ink)}
.h{position:absolute;font-weight:700;letter-spacing:-.035em;line-height:1.14;white-space:nowrap}
.ja,.zh{font-feature-settings:"palt"}.ja .h,.zh .h{letter-spacing:-.01em}
.top{left:64px;top:62px}.left{left:54px;top:46px}
.say{position:absolute;left:auto}
.say span{display:flex;align-items:center;gap:20px;background:var(--bubble);color:#fff;font-size:60px;font-weight:600;padding:28px 46px 32px;border-radius:56px 56px 18px 56px;letter-spacing:-.025em;line-height:1.2;white-space:nowrap}
.say .small{font-size:54px;line-height:1.24;border-radius:48px 48px 16px 48px;display:block}.ja .say .small,.zh .say .small{font-size:52px}
.say .voice{border-radius:60px 60px 18px 60px}
.reply{position:absolute;display:flex;align-items:center;gap:20px;background:var(--card);font-size:58px;font-weight:700;letter-spacing:-.03em;padding:24px 44px 28px 30px;border-radius:52px 52px 52px 16px;box-shadow:var(--shadow);white-space:nowrap}
.reply i,.pill i{display:flex;align-items:center;justify-content:center;width:64px;height:64px;border-radius:50%;background:var(--blue)}
.reply.small{font-size:44px;padding:24px 34px 28px;letter-spacing:-.035em}
.buddy,.trail{position:absolute;overflow:visible}.trail{left:0;top:0}
.tile,.badge{position:absolute;display:flex;align-items:center;justify-content:center}
.tile,.pill,.shop{background:var(--card);box-shadow:var(--shadow),inset 0 0 0 2px var(--line)}
.tile.on{background:var(--blue)}
.badge{right:-14px;top:-14px;background:var(--blue);border-radius:50%}
.phone{position:absolute;height:960px;border:14px solid #0B0C0F;outline:3px solid rgba(140,150,175,.45);border-radius:88px;overflow:hidden;box-shadow:0 30px 70px rgba(20,30,70,.28)}
.lens{position:absolute;left:50%;top:34px;width:30px;height:30px;margin-left:-15px;border-radius:50%}
.row{position:absolute;left:26px;right:26px;height:146px;border-radius:44px;display:flex;align-items:center;gap:16px;padding:0 24px}
.row span{flex:1;font-size:38px;font-weight:600;letter-spacing:-.035em;white-space:nowrap}.row svg{flex:none}
.switch{position:relative;flex:none;width:114px;height:66px;border-radius:33px}.switch b{position:absolute;top:6px;width:54px;height:54px;border-radius:50%;background:#fff}
.bar{position:relative;flex:1;height:22px;border-radius:11px;margin-right:26px}.bar u{position:absolute;left:0;top:0;bottom:0;border-radius:11px;background:#3D5CFF}
.bar b{position:absolute;top:-17px;width:56px;height:56px;margin-left:-28px;border-radius:50%;background:#fff;box-shadow:0 4px 14px rgba(0,0,0,.3)}
.cursor,.ring{position:absolute;transform:translate(-50%,-50%);border-radius:50%}
.cursor{background:rgba(61,92,255,.86);border:7px solid #fff;box-shadow:0 8px 26px rgba(30,50,160,.5)}.ring{border:8px solid #6E88FF}
.shop{position:absolute;width:216px;height:316px;border-radius:44px;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:24px}
.shop u{height:18px;border-radius:9px;background:var(--ink);opacity:.16;margin-top:8px}.shop b{height:34px;border-radius:17px}
.glyph{position:absolute;font-weight:800;letter-spacing:-.05em;line-height:1.1}
.track{position:absolute;left:72px;right:72px;top:732px;height:24px;border-radius:12px;background:var(--blue)}
.pill{position:absolute;font-family:'Pretendard';width:432px;height:136px;display:flex;align-items:center;justify-content:space-between;font-size:60px;font-weight:600;letter-spacing:-.03em;padding:0 36px 4px 46px;border-radius:68px}.pill.on{box-shadow:var(--shadow),inset 0 0 0 7px var(--blue)}
.sky{position:absolute;inset:0;background:var(--sky)}.place{position:absolute;left:946px;top:298px}
.btn{width:100%;height:112px;background:var(--button);color:var(--on_button);border-radius:56px;display:flex;align-items:center;justify-content:center;gap:18px;font-size:42px;font-weight:600;letter-spacing:-.02em;white-space:nowrap}
"""
DRAW = dict(hero=hero, prices=prices, bigger=bigger, sunset=sunset,
            models=models, routines=routines, skydive=skydive, download=download)
RADIUS = dict(hero=64, download=56, models=64, routines=64, skydive=64)


def frames():
    """(time in seconds, milliseconds shown) for the hero: many frames while something moves, few while it rests."""
    moving = [(.7, 1.95), (2.0, 2.95), (3.0, 4.5), (4.5, 6.0)]
    out, t = [], 0.0
    while t < END:
        step = .08 if any(a <= t < b for a, b in moving) else .2
        out.append((t, round(step * 1000)))
        t = round(t + step, 3)
    rest = sum(ms for t, ms in out if t >= 6.0)
    return [(0.0, 900)] + [f for f in out if .7 <= f[0] < 6.0] + [(END, rest)]


def shoot(tmp, name, lang, theme, w, h, body):
    css_vars = ";".join(f"--{k}:{v}" for k, v in THEMES[theme].items())
    page = (f'<!doctype html><html lang="{"zh-CN" if lang == "zh" else lang}"><meta charset="utf-8"><style>{CSS}</style>'
            f'<body class="{lang}" style="{css_vars};font-family:{FONTS[lang]},sans-serif">{body}</body></html>')
    src, png = Path(tmp) / f"{name}.html", Path(tmp) / f"{name}.png"
    src.write_text(page, encoding="utf-8")
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tmp}/profile",
                    "--default-background-color=00000000", f"--window-size={w},{h}", f"--screenshot={png}", src.as_uri()],
                   check=True, capture_output=True, timeout=120)
    return png


def canvas(kind, size):
    w, h, body = size
    return f'<div class="c" style="width:{w}px;height:{h}px;border-radius:{RADIUS.get(kind, 44)}px">{body}</div>'


def render(job):
    kind, lang, theme = job
    with tempfile.TemporaryDirectory() as tmp:
        size = DRAW[kind](TEXT[lang], lang)
        w, h = size[:2]
        out = OUT / f"{kind}{'-still' if kind == 'hero' else ''}-{lang}-{theme}.webp"
        png = shoot(tmp, "page", lang, theme, w, h, canvas(kind, size))
        subprocess.run(["cwebp", "-quiet", "-q", "90", "-sharp_yuv", str(png), "-o", str(out)], check=True)
        if kind == "hero":
            animate(tmp, lang, theme, w, h)
    return f"{kind}-{lang}-{theme}"


def animate(tmp, lang, theme, w, h):
    """Draws the hero frame by frame and joins the frames into an animated WebP that plays three times.

    Every frame is its own screenshot: cut from one tall page, the gradient would round differently in each
    frame, and the file would be twice as large.
    """
    args = []
    for i, (t, ms) in enumerate(frames()):
        png = shoot(tmp, "frame", lang, theme, w, h, canvas("hero", hero(TEXT[lang], lang, t)))
        cut = f"{tmp}/f{i:03}.webp"
        subprocess.run(["cwebp", "-quiet", "-lossless", "-z", "1", str(png), "-o", cut], check=True)
        args += ["-d", str(ms), cut]
    subprocess.run(["img2webp", "-loop", "3", "-lossy", "-q", "84", "-m", "6", "-kmin", "3", "-kmax", "12", *args, "-o", str(OUT / f"hero-{lang}-{theme}.webp")],
                   check=True, capture_output=True)


if __name__ == "__main__":
    jobs = [(k, l, m) for k in DRAW for l in TEXT for m in THEMES]
    if len(sys.argv) > 1:
        jobs = [j for j in jobs if any("-".join(j).startswith(a) for a in sys.argv[1:])]
    with ThreadPoolExecutor(4) as pool:
        for name in pool.map(render, jobs):
            print(name)

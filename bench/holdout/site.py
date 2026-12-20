"""Read-only synthetic scenarios for Chrome on an isolated Android emulator."""
import html
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BOARDS = {
    "A": [("여수", "08:05", "운행 취소", "R92"),
          ("여수", "11:50", "운행 중", "V33"),
          ("춘천", "07:00", "운행 중", "D62"),
          ("여수", "09:20", "운행 중", "Z14")],
    "B": [("원주", "12:10", "운행 중", "M52"),
          ("원주", "10:15", "운행 중", "K27"),
          ("원주", "08:40", "운행 취소", "P48"),
          ("춘천", "06:50", "운행 중", "B41")],
}
BASKETS = {
    "A": [("레몬차", 2500), ("솔잎차", 3800), ("홍차", 3500)],
    "B": [("보리차", 4200), ("딸기차", 2900), ("녹차", 3400)],
}
HEAD = """<!doctype html><html lang="ko"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
body {font:17px sans-serif;margin:16px;color:#132539}
section {display:flex;align-items:center;justify-content:space-between;
         border-bottom:1px solid #ccd;padding:14px 0}
button {background:#125593;color:white;font:17px sans-serif;
        padding:12px;min-width:48px;min-height:48px;border:0;border-radius:8px}
output {display:block;font-size:21px;margin-top:22px;font-weight:bold}
</style>"""
LOG = """function record(e,i) {
 if(e && !e.isTrusted) return;
 navigator.sendBeacon('/event',JSON.stringify({
   path:location.pathname, row:i, result:document.querySelector('output').innerText,
   counts:Array.from(document.querySelectorAll('b'), b=>Number(b.innerText))
 }));
}"""


def board(variant):
    rows = BOARDS[variant]
    parts = [HEAD, '<title>터미널</title><h2>출발 안내</h2>']
    for i, (city, dep, status, _) in enumerate(rows):
        parts.append(f'<section>{city} {dep} · {status}'
                     f'<button onclick="show(event,{i})">상세 보기</button></section>')
    details = [f'{c} {d} · 승차장 {p}' for c, d, _, p in rows]
    parts.append('<output></output><script>' + LOG + 'const info=' + json.dumps(details) +
                 """;function show(e,i){
 document.querySelector('output').innerText=info[i]; record(e,i);
}record(null,null);</script></html>""")
    return ''.join(parts)


def basket(variant):
    rows = BASKETS[variant]
    parts = [HEAD, '<title>장바구니</title><h2>장바구니</h2>']
    for i, (tea, price) in enumerate(rows):
        parts.append(f'<section>{html.escape(tea)}<br>{price:,}원'
                     f'<button aria-label="{tea} 감소" onclick="change(event,{i},-1)">−</button>'
                     f'<b>1</b><button aria-label="{tea} 증가" onclick="change(event,{i},1)">+</button></section>')
    parts.append('<output></output><script>' + LOG + 'const prices=' +
                 json.dumps([p for _, p in rows]) + """;
const counts=Array.from(document.querySelectorAll('b'));
function change(e,i,d){
 if(e) counts[i].innerText=Math.max(0,Number(counts[i].innerText)+d);
 const sum=prices.reduce((s,p,j)=>s+p*Number(counts[j].innerText),0);
 document.querySelector('output').innerText='합계 '+sum.toLocaleString('ko-KR')+'원';
 record(e,i);
}change(null,null,0);</script></html>""")
    return ''.join(parts)


def server(variant, events, extra_pages=None):
    pages = {'/board': board(variant), '/basket': basket(variant)}
    if extra_pages:
        pages.update(extra_pages)

    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_GET(self):
            if self.path not in pages:
                return self.send_error(404)
            body = pages[self.path].encode()
            self.send_response(200)
            self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Cache-Control', 'no-store')
            self.send_header('Content-Length', str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def do_POST(self):
            size = int(self.headers.get('Content-Length', '0'))
            if self.path != '/event' or not 0 < size <= 1024:
                return self.send_error(400)
            events.append(json.loads(self.rfile.read(size)))
            self.send_response(204)
            self.end_headers()

    return ThreadingHTTPServer(('127.0.0.1', 18327), Handler)

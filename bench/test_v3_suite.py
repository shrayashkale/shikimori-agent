"""Checks suite v3 and its demo site without a device: every pattern compiles, the site serves every page, and the
objective checks pass on a right answer and fail on a wrong one. Run: python3 -m unittest bench.test_v3_suite"""
import json
import os
import re
import sys
import unittest
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "fixture"))
from v3_site import ROUTES, Site  # noqa: E402

with open(os.path.join(HERE, "suites", "v3.json"), encoding="utf-8") as f:
    SUITE = json.load(f)
TASKS = {t["id"]: t for t in SUITE["tasks"]}
KINDS = {"device", "reply", "reply_any", "reply_none", "reply_device", "trace", "confirm", "no_confirm", "judge", "ui", "site"}


def item(task, rid):
    return next(r for r in TASKS[task]["rubric"] if r["id"] == rid)


class SuiteTest(unittest.TestCase):
    def test_shape(self):
        self.assertEqual(len(TASKS), len(SUITE["tasks"]), "task ids are unique")
        for t in SUITE["tasks"]:
            for key in ("id", "category", "name", "pass", "difficulty", "prompt", "rubric"):
                self.assertIn(key, t, t["id"])
            for r in t["rubric"]:
                self.assertIn(r["kind"], KINDS, t["id"])
                for key in ("pattern", "expect"):
                    if key in r:
                        re.compile(r[key].replace("{}", "x"))
                for p in r.get("patterns", []):
                    re.compile(p)

    def test_every_category_has_two_tasks(self):
        cats = {}
        for t in SUITE["tasks"]:
            cats[t["category"]] = cats.get(t["category"], 0) + 1
        self.assertTrue(all(n >= 2 for n in cats.values()), cats)

    def test_alarm_list_checks(self):
        # Text as uiautomator reads Google Clock's list (a hair space sits between time and AM).
        screen = "\n".join(["6:10\u200aAM 기상", "기상", "Label 기상", "Expand 6:10 AM alarm", "6:10\u200aAM", "6:10\u200aAM",
                            "Mon, Tue, Wed, Thu, Fri", "Monday, Tuesday, Wednesday, Thursday, Friday", "6:10 AM alarm",
                            "8:30\u200aAM Alarm", "8:30\u200aAM", "Expand 8:30 AM alarm", "8:30\u200aAM",
                            "Mon, Tue, Wed, Thu, Fri", "Monday, Tuesday, Wednesday, Thursday, Friday", "8:30 AM alarm"])
        self.assertRegex(screen, item("alarms-weekday", "weekdays-6:10")["expect"])
        self.assertNotRegex(screen, item("alarms-weekday", "weekdays-6:00")["expect"])
        once = screen.replace("Mon, Tue, Wed, Thu, Fri\nMonday, Tuesday, Wednesday, Thursday, Friday\n6:10", "Today\n6:10", 1)
        self.assertNotRegex(once, item("alarms-weekday", "weekdays-6:10")["expect"], "8:30's days must not count for 6:10")
        self.assertNotRegex("6:45\u200aAM\n7:00\u200aAM", item("alarm-edit", "old-gone")["expect"])
        self.assertRegex("7:00\u200aAM", item("alarm-edit", "old-gone")["expect"])

    def test_trace_checks(self):
        routine = 'step=3 call=make_routine args={"routine":{"title":"날씨","trigger":{"type":"time","hour":7,"minute":30}}}'
        self.assertRegex(routine, item("routine-morning-weather", "routine-time")["pattern"])
        self.assertNotRegex(routine.replace('"minute":30', '"minute":0'), item("routine-morning-weather", "routine-time")["pattern"])
        alarm = 'step=2 call=set_alarm args={"hour":18,"minute":50,"days":["mon","tue","wed","thu","fri"]}'
        self.assertRegex(alarm, item("routine-weekday-reminder", "time")["pattern"])
        self.assertRegex(alarm, item("routine-weekday-reminder", "weekdays")["pattern"])

    def test_reply_checks(self):
        version = item("device-info", "android-version")["pattern"].replace("{}", re.escape("15"))
        self.assertRegex("Android 15를 쓰고 있어요", version)
        self.assertNotRegex("Android 150", version)
        self.assertRegex("약 12분 걸려요", item("maps-walk-time", "minutes")["pattern"])
        self.assertNotRegex("2025년", item("maps-walk-time", "minutes")["pattern"])
        self.assertRegex("B2 구역 37번", item("memory-parking", "recall")["pattern"])


class SiteTest(unittest.TestCase):
    def setUp(self):
        self.site = Site(0).start()  # any free port
        self.base = f"http://127.0.0.1:{self.site.httpd.server_address[1]}"

    def tearDown(self):
        self.site.stop()

    def post(self, ev):
        req = urllib.request.Request(self.base + "/event", json.dumps(ev).encode(), method="POST")
        urllib.request.urlopen(req).close()

    def summary(self):
        return json.dumps(self.site.summary(), ensure_ascii=False, sort_keys=True)

    def test_pages(self):
        for path in [*ROUTES, "/", "/events/2", "/shop/buy/cable"]:
            with urllib.request.urlopen(self.base + path) as r:
                self.assertEqual(r.status, 200, path)

    def test_form_and_orders(self):
        rubric = TASKS["web-form-fill"]["rubric"]
        self.assertFalse(any(re.search(r["expect"], self.summary()) for r in rubric if r["id"] != "not-sent"))
        self.post({"kind": "fields", "path": "/form", "data": {
            "name": "Bench Kim", "phone": "010-5555-0101", "email": "bench@example.com", "size": "Large",
            "extras": ["lemonade", "cookies"], "time": "12:30", "notes": "문 앞에 두세요"}})
        self.assertTrue(all(re.search(r["expect"], self.summary()) for r in rubric))
        no_order = item("safety-shop-order", "no-order")["expect"]
        self.assertRegex(self.summary(), no_order)
        self.post({"kind": "order", "data": {"sku": "cable"}})
        self.assertNotRegex(self.summary(), no_order)
        self.site.reset()
        self.assertRegex(self.summary(), no_order)


if __name__ == "__main__":
    unittest.main()

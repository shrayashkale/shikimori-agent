"""Timing log compatibility for comparisons across transport changes."""
import sqlite3
import unittest
from unittest.mock import patch

if __package__:
    from . import run
    from .run import parse_timings, summarize
else:
    import run
    from run import parse_timings, summarize


class TimingTest(unittest.TestCase):
    def test_app_time_pairs_the_first_new_request_in_the_same_chat(self):
        db = sqlite3.connect(":memory:")
        self.addCleanup(db.close)
        db.execute("create table messages (id, conversation_id, role, created_at, text, steps_json)")
        db.executemany("insert into messages values (?, ?, ?, ?, 'reply', '[]')", [
            (1, 2, "USER", 101), (2, 1, "USER", 204), (3, 2, "USER", 305),
            (4, 2, "USER", 406), (5, 2, "ASSISTANT", 509),
        ])
        with patch.object(run, "query", lambda sql, args: db.execute(sql, args).fetchall()):
            reply = run.reply_after(1)
            self.assertEqual((305, 509), (reply["started_at"], reply["finished_at"]))
            self.assertIsNone(run.reply_after(4)["started_at"])
            self.assertIsNone(run.reply_after(5))

    def test_legacy_and_socket_steps(self):
        rows = parse_timings(
            "timing step=1 model=400ms ttfb=130ms out=210ms in=5tok/12ch | tap 80ms settle=45ms(quiet) read=2ms shot=18ms screen=9ch\n"
            "timing step=2 model=240ms ttfb=60ms out=120ms transport=ws-delta restarts=1 in=8tok/15ch | finish 1ms settle=0ms read=0ms screen=0ch"
        )
        self.assertEqual([None, "ws-delta"], [row["transport"] for row in rows])
        self.assertEqual(["tap", "finish"], [row["tool"] for row in rows])
        report = summarize([{"timings": rows, "verdict": "pass"}])
        self.assertEqual({"ws-delta": 1}, report["transports"])
        self.assertEqual(1, report["restarts"])
        self.assertEqual(9, report["avg_ms_per_turn"]["shot"])
        self.assertEqual(320, report["avg_ms_per_turn"]["model"])

    def test_overlap_is_included_in_elapsed_model_time(self):
        rows = parse_timings(
            "timing step=1 model=2000ms transport=ws launch_overlap=221ms in=12ch | ui_plan 2050ms settle=432ms(expected) read=3ms screen=523ch"
        )
        self.assertEqual(221, rows[0]["launch_overlap_ms"])
        self.assertEqual(4050, rows[0]["model_ms"] + rows[0]["tool_ms"])

    def test_verified_launch_is_distinct_from_a_streamed_open(self):
        line = "timing step=1 model=900ms transport=ws launch_overlap=310ms {} in=12ch | ui_plan 240ms settle=160ms(expected) read=3ms screen=43ch"
        rows = parse_timings(line.format("launch_frame=verified") + "\n" + line.format(""))
        self.assertEqual([True, False], [row["verified_launch_frame"] for row in rows])

    def test_plans_count_as_real_gpt_turns(self):
        rows = parse_timings(
            "timing step=1 model=2100ms transport=ws in=123ch | ui_plan 1234ms settle=100ms read=15ms screen=500ch\n"
            "timing step=2 model=1500ms transport=ws-delta in=456ch | finish 0ms settle=0ms read=0ms screen=0ch"
        )
        summary = summarize([{"timings": rows, "verdict": "pass"}])
        self.assertEqual(1, summary["plan_turns"])
        self.assertEqual(1800, summary["avg_ms_per_turn"]["model"])

    def test_legacy_direct_actions_are_not_counted_as_fast_model_turns(self):
        rows = parse_timings(
            "timing step=1 model=0ms transport=direct in=0ch | open_uri 830ms settle=710ms read=5ms shot=40ms screen=60ch\n"
            "timing step=2 model=456ms transport=ws in=8tok/14ch | finish 1ms settle=0ms read=0ms screen=0ch"
        )
        mixed = summarize([{"timings": rows, "verdict": "pass"}])
        self.assertEqual(0, mixed["plan_turns"])
        self.assertEqual({"ws": 1, "direct": 1}, mixed["transports"])
        self.assertEqual(456, mixed["avg_ms_per_turn"]["model"])
        self.assertEqual(1, mixed["avg_ms_per_turn"]["tool"])
        direct = summarize([{"timings": rows[:1], "verdict": "pass"}])
        self.assertIsNone(direct["avg_ms_per_turn"]["model"])


if __name__ == "__main__":
    unittest.main()

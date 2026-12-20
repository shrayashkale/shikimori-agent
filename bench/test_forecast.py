import json
from pathlib import Path
import re
import tempfile
import unittest
from unittest.mock import patch

from bench.forecast.compare import BUILDS, TASKS, validate
from bench.forecast.recovery import generate


class ForecastTest(unittest.TestCase):
    def test_choice_labels_stay_out_of_prompt_and_duplicate_writes_fail(self):
        with tempfile.TemporaryDirectory() as directory, patch("bench.forecast.recovery.build_apk") as build:
            dest = Path(directory)
            generate(dest)
            tasks = json.loads((dest / "recovery.json").read_text())
            graded = json.loads((dest / "recovery-graded.json").read_text())["tasks"]
            self.assertEqual(len(tasks), len(graded))
            self.assertEqual(len(tasks), build.call_count)
            for task, spec, call in zip(tasks, graded, build.call_args_list):
                choices = call.args[-1][1]
                expected = task["expected"]
                self.assertIn(expected.split("/")[-1], choices)
                self.assertFalse(any(c in spec["prompt"] for c in choices))
                pattern = spec["checks"]["device"][0]["expect"]
                self.assertRegex(expected, pattern)
                self.assertIsNone(re.search(pattern, expected + "\n" + expected))

    def setUp(self):
        self.rows = [
            dict(build=b, apk=b, id=t, prompt=t, expected=t, fixture=t, package=t, model="gpt",
                 changes=[t], stopped=None, model_turns=1, response_ms=100, passed=True)
            for b in BUILDS for t in TASKS
        ]

    def test_duplicate_write_does_not_count_as_success(self):
        self.rows[-1]["changes"] *= 2
        with self.assertRaises(ValueError):
            validate(self.rows)
        self.rows[-1]["passed"] = False
        validate(self.rows)

    def test_reject_unmatched_tasks(self):
        for field in ("fixture", "model", "prompt", "package", "expected", "apk"):
            with self.subTest(field=field), self.assertRaises(ValueError):
                validate(self.rows[:-1] + [dict(self.rows[-1], **{field: "other"})])

    def test_reject_missing_or_duplicate_runs(self):
        for rows in (self.rows[1:], self.rows + self.rows[:1], self.rows[1:] + self.rows[1:2]):
            with self.assertRaises(ValueError):
                validate(rows)

    def test_success_requires_model_and_completed_response(self):
        for delta in (dict(model_turns=0), dict(response_ms=None), dict(stopped="capped")):
            with self.assertRaises(ValueError):
                validate(self.rows[:-1] + [dict(self.rows[-1], **delta)])

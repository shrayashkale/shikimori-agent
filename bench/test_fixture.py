"""Check the seeded navigation tasks without a device or model."""
import itertools
import json
from pathlib import Path
import re
import unittest

if __package__:
    from .fixture.build import generate
    from .fixture.measure_lookups import verify
    from .fixture.compare_lookups import summarize
else:
    from fixture.build import generate
    from fixture.measure_lookups import verify
    from fixture.compare_lookups import summarize


class FixtureTest(unittest.TestCase):
    def test_committed_tasks_can_be_regenerated(self):
        for file in (Path(__file__).parent / "suites").glob("atlas-*.json"):
            suite = json.loads(file.read_text(encoding="utf-8"))
            self.assertEqual(suite, generate(suite["seed"], suite.get("depth", 4))[1])

    def test_every_task_checks_the_whole_route_and_one_final_choice(self):
        for depth in range(4, 9):
            pages, suite = generate(741, depth)
            levels = depth - 1
            self.assertEqual(levels + len(pages[0]), len(pages))
            self.assertTrue(all(len(set(page)) == 4 for page in pages))
            for index, task in enumerate(suite["tasks"]):
                choices = pages[levels + index]
                if task["id"] == "atlas-missing":
                    self.assertNotIn("Nimbus", choices)
                    self.assertEqual(1, sum(s.endswith("(free)") for s in choices))
                expected = re.compile(task["checks"]["device"][0]["expect"])
                paths = itertools.product(*pages[:levels], choices)
                matched = [p for p in paths if expected.fullmatch("/".join(p))]
                self.assertEqual(1, len(matched))
                self.assertEqual(pages[0][index], matched[0][0])
                for name in matched[0][:-1]:
                    self.assertIn(name, task["prompt"])
                if task["id"] == "atlas-missing":
                    self.assertTrue(matched[0][-1].endswith("(free)"))
                else:
                    self.assertIn(matched[0][-1], task["prompt"])

    def test_lookup_needs_a_fresh_leaf_and_one_matching_answer(self):
        self.assertTrue(verify("172899", "현재 172,899개입니다.", [])[0])
        for observed, reply, cards in (("", "172899", []), ("172899", "172898", []),
                                       ("172899", "172899 or 172898", []), ("172899", "172899", ["confirm"])):
            self.assertFalse(verify(observed, reply, cards)[0])

    def test_comparison_keeps_failures_and_separates_visits(self):
        example = dict(host_s=2, turns=3, model_ms=600, tool_ms=400, settle_ms=100)
        result = summarize([dict(example, phase="first", correct=1, app_ms=1000),
                            dict(example, phase="repeat", correct=0, app_ms=1300)])
        self.assertEqual(1000, result["first"]["app_ms"])
        self.assertEqual(1300, result["repeat"]["app_ms"])
        self.assertEqual(1, result["all"]["correct"])
        self.assertEqual(2300, result["all"]["app_ms"])

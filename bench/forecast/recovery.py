"""Native tasks where the final choice is described by meaning, with a nearby distractor."""
import json
from pathlib import Path
import random
import sys

from bench.fixture.build import build_apk, MANIFEST, PACKAGE
from bench.forecast.suite import write_graded


CASES = (
    ("Quill Garden", "Heron", "Cedar", "최근에 추가된 항목부터 정렬",
     ["Added most recently first", "Last edited first", "Earliest additions first", "Name order"]),
    ("Beacon Loft", "Sage", "Clay", "글자를 가장 크게 표시",
     ["Maximum type size", "Large print", "Default print", "Smallest type"]),
    ("Amber Lane", "Snow", "Spruce", "주 시작일을 월요일로 지정",
     ["Week begins on Mon", "Week begins on Sun", "Week begins on Sat", "Regional default"]),
    ("Quartz Studio", "Orchid", "River", "사진을 한 줄에 세 개씩 표시",
     ["Three across", "Two across", "Three rows per page", "One per row"]),
)


def generate(dest):
    src = Path(__file__).with_name("Atlas.java").read_text()
    tasks = []
    for i, (name, parent, child, goal, options) in enumerate(CASES):
        pkg = f"org.example.recovery{i}"
        folder = dest / pkg
        folder.mkdir()
        java = folder / "Atlas.java"
        java.write_text(src.replace(PACKAGE, pkg))
        rng = random.Random(3215 + i)
        choices = list(options)
        rng.shuffle(choices)
        roots = [parent, "Peach", "Wheat", "Mint"]
        children = [child, "Dune", "Lemon", "Olive"]
        rng.shuffle(roots)
        rng.shuffle(children)
        manifest = MANIFEST.replace(PACKAGE, pkg).replace("Atlas Lab", name)
        build_apk(folder / "app.apk", pkg, manifest, java, [roots + children, choices, ["delay"]])
        tasks.append(dict(id=f"meaning{i}", package=pkg, expected="/".join([parent, child, options[0]]),
                          prompt=f"{name}에서 {parent} 안의 {child}로 들어가 {goal}해 줘."))
    (dest / "recovery.json").write_text(json.dumps(tasks, ensure_ascii=False, indent=2) + "\n")
    write_graded(dest / "recovery-graded.json", tasks)


if __name__ == "__main__":
    generate(Path(sys.argv[1]))

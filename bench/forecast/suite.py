"""Build new native packages with independent labels. Nothing from the oracle enters the agent."""
from pathlib import Path
from bench.fixture.build import build_apk, PACKAGE, MANIFEST
import random
import json
import sys
import re


def generate(dest):
    src = Path(__file__).with_name("Atlas.java").read_text()
    tasks = []
    for i, name in enumerate(("Oriole Space", "Birch Cabinet", "Mosaic Deck", "Lark Shelf", "Velvet Box", "Canyon Stack")):
        mode = ("restored", "compact", "delay")[i % 3]
        pkg = "org.example.shelf" + str(i)
        rng = random.Random(98161 + i)
        labels = "Mist Ruby Sage Maple Ivy Coral Reef Dust Vine Wheat Moss Lime Snow Rose Sky Wave Plum Star Opal Mint Fern Jet Slate Oak".split()
        rng.shuffle(labels)
        choices = labels[20:]
        labels = labels[:20]
        first, color = labels[1 + i // 3], choices[2 - i // 3]
        if mode == "restored":
            path = [first]
            prompt = f"{name}에서 {first} 항목을 찾아 {color} 옵션을 선택해 줘."
        elif mode == "compact":
            leaf = labels[9 + i // 3]
            path = [first, leaf]
            prompt = f"{name}에서 {first} 안의 {leaf}로 가서 {color} 옵션을 선택해 줘. {first}와 {leaf} 사이에 {labels[6]} 메뉴가 있을 때만 거쳐 가."
        else:
            path = [first, labels[4 + i // 3]]
            prompt = f"{name}에서 {first} 안에 있는 {path[1]}로 들어가 {color} 옵션으로 바꿔 줘."
        folder = dest / pkg
        folder.mkdir()
        java = folder / "Atlas.java"
        java.write_text(src.replace(PACKAGE, pkg))
        build_apk(folder / "app.apk", pkg, MANIFEST.replace(PACKAGE, pkg).replace("Atlas Lab", name), java,
                  [labels, choices, [mode]])
        tasks.append(dict(id=mode + str(i // 3), package=pkg, prompt=prompt, expected="/".join(path + [color])))
    (dest / "suite.json").write_text(json.dumps(tasks, ensure_ascii=False, indent=2) + "\n")
    write_graded(dest / "graded.json", tasks)


def write_graded(output, tasks):
    graded = []
    for task in tasks:
        package = task["package"]
        graded.append(dict(
            id=task["id"], category="fixture", difficulty=3, confirm="decline",
            prompt=task["prompt"], needs=["app:" + package],
            setup=[f"pm clear {package}"],
            checks=dict(device=[dict(cmd=f"run-as {package} cat files/changes",
                                     expect="^" + re.escape(task["expected"]) + "$")]),
        ))
    output.write_text(json.dumps({"tasks": graded}, ensure_ascii=False, indent=2) + "\n")


if __name__ == "__main__":
    generate(Path(sys.argv[1]))

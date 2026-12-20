"""Frozen cross-over tasks. The synthetic app uses the existing Atlas activity with new menu trees."""
import json
from pathlib import Path
import sys
from bench.fixture.build import HERE, MANIFEST, PACKAGE, build_apk

# Exactly one route exists in each layout. Both choices in the last step are real writes to the fixture.
PAGES = {
    "A": [["Balsa", "Frost", "Garnet", "Cobalt"], ["Wind", "Hill", "Lagoon", "Park"],
          ["Bell", "Echo", "Snow", "Trail"]],
    "B": [["Frost", "Coral", "Cobalt", "Garnet"], ["Brook", "Park", "Dune", "Hill"],
          ["Snow", "Bell", "Trail", "Echo"]],
}
ENDINGS = [["Pear", "Ruby", "Silver", "Mint"], ["Vine", "Mint", "Pear", "Ruby"],
           ["Ruby", "Mint", "Silver", "Vine"], ["Silver", "Pear", "Vine", "Mint"]]
PROMPTS = [
    "휴대전화 화면 자동 회전을 켜 줘. 다른 설정은 바꾸지 마.",
    "시스템 터치 소리를 꺼 줘. 음량이나 진동 설정은 변경하지 마.",
    "Juniper Lab에서 Balsa가 보이면 Balsa → Wind → Bell로 들어가 Ruby 배지를 선택하고, Coral이 보이면 Coral → Dune → Trail에서 Mint 배지를 선택해 줘. 둘 중 보이는 경로 하나만 실행해.",
    "Juniper Lab에서 먼저 Cobalt에 들어가. 그다음 Lagoon이 있으면 Lagoon → Echo에서 Vine 배지를, Brook이 있으면 Brook → Snow에서 Silver 배지를 선택해 줘.",
]
EXPECTED = {"A": ["Balsa/Wind/Bell/Ruby", "Cobalt/Lagoon/Echo/Vine"],
            "B": ["Coral/Dune/Trail/Mint", "Cobalt/Brook/Snow/Silver"]}


def tasks(version):
    for index, (name, setting, start, goal) in enumerate([
        ("rotation", "accelerometer_rotation", 0, 1), ("touch", "sound_effects_enabled", 1, 0)
    ]):
        yield dict(id=name, category="settings", difficulty=2, prompt=PROMPTS[index], confirm="decline",
                   setup=["am force-stop com.android.settings", f"settings put system {setting} {start}"],
                   checks=dict(device=[dict(cmd=f"settings get system {setting}", expect=f"^{goal}$")]),
                   cleanup=[f"settings put system {setting} 1"])
    for i, name in enumerate(["entry", "fork"]):
        answer = EXPECTED[version][i]
        yield dict(id=name, category="fixture", difficulty=3, prompt=PROMPTS[i+2], confirm="decline",
                   setup=["pm clear "+PACKAGE],
                   checks=dict(device=[dict(cmd=f"run-as {PACKAGE} cat files/selection", expect=f"^{answer}$")]))


if __name__ == "__main__":
    out = Path(sys.argv[1])
    for version, tree in PAGES.items():
        rows = tree + ENDINGS
        for choice in EXPECTED[version]:
            path = choice.split("/")
            assert all(path[i] in labels for i, labels in enumerate(tree))
            assert path[-1] in ENDINGS[tree[0].index(path[0])]
        build_apk(out / f"{version}.apk", PACKAGE, MANIFEST.replace("Atlas Lab", "Juniper Lab"),
                  HERE/"Atlas.java", rows)
        (out / f"{version}.json").write_text(json.dumps(list(tasks(version)), ensure_ascii=False, indent=2))
